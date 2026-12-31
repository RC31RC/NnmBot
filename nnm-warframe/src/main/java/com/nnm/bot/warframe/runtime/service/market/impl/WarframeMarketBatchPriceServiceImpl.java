package com.nnm.bot.warframe.runtime.service.market.impl;

import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketBatchResultDTO;
import static com.nnm.bot.warframe.runtime.constant.WarframeWorldStateDisplayConstants.DUCATS_CURRENCY_KEY;
import static com.nnm.bot.warframe.runtime.constant.WarframeWorldStateDisplayConstants.PLATINUM_CURRENCY_KEY;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.mapper.market.WarframeMarketImages;
import com.nnm.bot.warframe.persistent.official.pojo.dto.market.OfficialMarketItemDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameIndexDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialLookupService;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.MarketErrorCode;
import com.nnm.bot.warframe.runtime.mapper.market.WarframeCurrencyIconMapper;
import com.nnm.bot.warframe.runtime.pojo.dto.market.MarketStatisticDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketItemMatchDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketScreenshotDTO;
import com.nnm.bot.warframe.runtime.pojo.query.market.WarframeMarketBatchPriceQuery;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeDucatRankingVO.ItemVO;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeMarketBatchPriceVO.QuoteVO;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeMarketBatchPriceVO.TotalsVO;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeMarketBatchPriceVO;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketBatchPriceService;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketDucatsService;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketItemMatcher;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketService;
import jakarta.annotation.Resource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** 批量命中同一份杜卡德行情，对目录之外的统计使用有界逐件补查。 */
@Slf4j
@Service
public class WarframeMarketBatchPriceServiceImpl implements WarframeMarketBatchPriceService {
    /** 一次命令允许的独立成交统计补查数，主要截图场景通常无需补查。 */
    private static final int MAX_STATISTIC_LOOKUPS = 6;
    /** 截图物品格超过此数量时展示两种货币的合计。 */
    private static final int SCREENSHOT_TOTAL_THRESHOLD = 4;
    /** 检测布局换行或细字体造成的一般性标签脱字。 */
    private static final Pattern TRUNCATED_PRIME = Pattern.compile("(?i)(?<!p)rime(?=\\s*(?:头\\s*)?部?\\s*神经光元)");
    private static final Pattern TRUNCATED_NEUROPTICS = Pattern.compile("(?i)(prime\\s*)部\\s*神经光元");
    private static final WarframeOfficialDataDomain CATALOG = WarframeOfficialDataDomain.MARKET_ITEM;
    /** 批量补齐已确认商品的 Market ID、图标及金币值。 */
    @Resource
    private WarframeOfficialLookupService warframeOfficialLookupService;
    /** 保留文本输入的交易别名及错字处理规则。 */
    @Resource
    private WarframeMarketItemMatcher warframeMarketItemMatcher;
    /** 与杜卡德排行共享上一日成交统计。 */
    @Resource
    private WarframeMarketDucatsService warframeMarketDucatsService;
    /** 补查没有出现在杜卡德快照中的物品。 */
    @Resource
    private WarframeMarketService warframeMarketService;
    /** 读取已采纳的货币图标映射。 */
    @Resource
    private WarframeCurrencyIconMapper warframeCurrencyIconMapper;
    /** 识别游戏的物品网格并按需放大补读。 */
    @Resource
    private WarframeMarketScreenshotReader warframeMarketScreenshotReader;

    /** {@inheritDoc} */
    @Override
    public WarframeMarketScreenshotDTO readScreenshot(byte[] screenshot) {
        WarframeOfficialNameIndexDTO catalog = warframeOfficialLookupService.nameIndex(CATALOG);
        return warframeMarketScreenshotReader.read(screenshot,
            name -> WarframeMarketScreenshotNames.hasName(name) && !WarframeNameNormalizer.item(name).endsWith("prime")
                && (exact(catalog, name) != null || exact(catalog, completeLabel(name)) != null));
    }

    /** {@inheritDoc} */
    @Override
    public WarframeMarketBatchResultDTO quote(WarframeMarketBatchPriceQuery warframeMarketBatchPriceQuery) {
        WarframeOfficialNameIndexDTO catalog = warframeOfficialLookupService.nameIndex(CATALOG);
        Map<String, Lookup> distinctItems = new LinkedHashMap<>();
        for (String name : warframeMarketBatchPriceQuery.names()) {
            Lookup lookup = lookup(catalog, name);
            // 只有文本可从按钮完整重放。先停在第一处歧义，避免每点一次都重复请求已选商品的行情。
            if (!lookup.choices().isEmpty() && warframeMarketBatchPriceQuery.screenshot().names().isEmpty())
                return new WarframeMarketBatchResultDTO(null, name, lookup.choices());
            distinctItems.putIfAbsent(lookup.key(), lookup);
        }
        // 截图格数用于汇总。重复格或同一商品的不同标签共用一条报价。
        Map<String, Lookup> screenshotLookups = new HashMap<>();
        Map<String, Integer> screenshotQuantities = new HashMap<>();
        for (String screenshotName : warframeMarketBatchPriceQuery.screenshot().names()) {
            Lookup lookup = screenshotLookups.computeIfAbsent(screenshotName, name -> screenshotLookup(catalog, name));
            String key = lookup.key();
            distinctItems.putIfAbsent(key, lookup);
            screenshotQuantities.merge(key, 1, Integer::sum);
        }
        List<String> slugs = distinctItems.values().stream().map(Lookup::slug).filter(slug -> slug != null).toList();
        Map<String, WarframeOfficialRecordReadDTO> approved =
            slugs.isEmpty() ? Map.of() : warframeOfficialLookupService.records(CATALOG, slugs);
        Map<String, ItemVO> daily = slugs.isEmpty() ? Map.of() : dailyQuotes();
        List<QuoteVO> quotes = new ArrayList<>(distinctItems.size());
        int lookupsLeft = MAX_STATISTIC_LOOKUPS;
        for (Map.Entry<String, Lookup> entry : distinctItems.entrySet()) {
            Lookup lookup = entry.getValue();
            int screenshotQuantity = screenshotQuantities.getOrDefault(entry.getKey(), 0);
            if (lookup.slug() == null) {
                quotes.add(new QuoteVO(lookup.name(), null, null, null, null, lookup.notice(), screenshotQuantity));
                continue;
            }
            WarframeOfficialRecordReadDTO record = approved.get(lookup.slug());
            OfficialMarketItemDTO item =
                record != null && record.data() instanceof OfficialMarketItemDTO marketItem ? marketItem : null;
            ItemVO bulk = item == null || item.getId() == null ? null : daily.get(item.getId());
            Integer ducats = bulk != null ? Integer.valueOf(bulk.ducats())
                : item == null || item.getDucats() == null ? null : item.getDucats().intValue();
            BigDecimal price = bulk == null ? null : bulk.weightedPrice();
            String notice = null;
            if (price == null || price.signum() <= 0) {
                boolean canFetchStatistics = lookupsLeft > 0;
                if (canFetchStatistics)
                    lookupsLeft--;
                price = canFetchStatistics ? individualPrice(lookup.slug()) : null;
                notice = price != null ? "48 小时加权中位价估算" : canFetchStatistics ? "暂无近期成交统计" : "请单独查价";
            }
            BigDecimal ratio = ducats == null || ducats <= 0 || price == null ? null
                : BigDecimal.valueOf(ducats).divide(price, 1, RoundingMode.HALF_UP);
            quotes.add(new QuoteVO(lookup.name(), item == null ? null : WarframeMarketImages.adoptedIcon(item), ducats,
                ratio, price, notice, screenshotQuantity));
        }
        int screenshotCount = warframeMarketBatchPriceQuery.screenshot().names().size();
        TotalsVO totals = !warframeMarketBatchPriceQuery.screenshot().rewardSelection()
            && screenshotCount > SCREENSHOT_TOTAL_THRESHOLD ? screenshotTotals(quotes, screenshotCount) : null;
        WarframeMarketBatchPriceVO prices =
            new WarframeMarketBatchPriceVO(quotes, warframeCurrencyIconMapper.resolve(DUCATS_CURRENCY_KEY),
                warframeCurrencyIconMapper.resolve(PLATINUM_CURRENCY_KEY), totals, !slugs.isEmpty());
        return new WarframeMarketBatchResultDTO(prices, null, List.of());
    }

    /** 按截图出现次数折算，无法确认的格子保留在各币种的统计分母中。 */
    private static TotalsVO screenshotTotals(List<QuoteVO> quotes, int screenshotCount) {
        BigDecimal platinum = BigDecimal.ZERO;
        int ducats = 0;
        int pricedCount = 0;
        int ducatCount = 0;
        for (QuoteVO quote : quotes) {
            int quantity = quote.screenshotQuantity();
            if (quantity == 0)
                continue;
            if (quote.price() != null) {
                platinum = platinum.add(quote.price().multiply(BigDecimal.valueOf(quantity)));
                pricedCount += quantity;
            }
            if (quote.ducats() != null) {
                ducats += quote.ducats() * quantity;
                ducatCount += quantity;
            }
        }
        return new TotalsVO(screenshotCount, pricedCount == 0 ? null : platinum, ducatCount == 0 ? null : ducats,
            pricedCount, ducatCount);
    }

    /** 截图里缺少部件后缀的 Prime 名称可能只识别到了前半截，不能直接当作整套。 */
    private Lookup screenshotLookup(WarframeOfficialNameIndexDTO catalog, String name) {
        String compact = WarframeNameNormalizer.item(name);
        if (!WarframeMarketScreenshotNames.hasName(name) || compact.endsWith("prime") || compact.endsWith("prime枪"))
            return new Lookup(name, null, "图片标签不完整，请补全物品名称", List.of());
        Lookup lookup = lookup(catalog, catalogLabel(catalog, name));
        return lookup.slug() != null ? lookup : new Lookup(name, null, lookup.notice(), List.of());
    }

    /** 先核对完整商品，避免把已识别的“枪机”末字当成截断的“机体蓝图”。 */
    private static String catalogLabel(WarframeOfficialNameIndexDTO catalog, String name) {
        return exact(catalog, name) != null ? name : completeLabel(name);
    }

    /** 将识别到的常用部件后缀补齐，最终仍以市场目录匹配结果为准。 */
    static String completeLabel(String name) {
        name = TRUNCATED_PRIME.matcher(name).replaceFirst("Prime");
        name = TRUNCATED_NEUROPTICS.matcher(name).replaceFirst("$1头部神经光元");
        String compact = WarframeNameNormalizer.item(name);
        if (compact.endsWith("蓝"))
            return name + "图";
        if (compact.endsWith("机"))
            return name + "体蓝图";
        if (compact.endsWith("系"))
            return name + "统蓝图";
        if (compact.endsWith("系统") || compact.endsWith("机体") || compact.endsWith("头部神经光元"))
            return name + "蓝图";
        return name;
    }

    /** 为其他物品保留逐件成交统计，即使批量接口的响应格式暂不可用。 */
    private Map<String, ItemVO> dailyQuotes() {
        try {
            return warframeMarketDucatsService.dailyQuotes();
        } catch (SystemException failure) {
            log.warn("批量杜卡德成交统计不可用，使用逐件成交统计", failure);
            return Map.of();
        }
    }

    /** 聚合 48 小时成交桶的中位数，限于未升级或无等级的同一规格。 */
    private BigDecimal individualPrice(String slug) {
        try {
            List<MarketStatisticDTO> rows = warframeMarketService.fetchStatistics(slug).stream()
                .flatMap(snapshot -> snapshot.hours48().stream())
                .filter(row -> (row.modRank() == null || row.modRank() == 0)
                    && (CharSequenceUtil.isBlank(row.subtype()) || "intact".equalsIgnoreCase(row.subtype()))
                    && row.median() != null && row.median().signum() > 0 && row.volume() != null && row.volume() > 0)
                .toList();
            long volume = rows.stream().mapToLong(MarketStatisticDTO::volume).sum();
            return MarketPriceStatistics.weightedMedian(rows, volume);
        } catch (BusinessException failure) {
            if (failure.getCode() == MarketErrorCode.ITEM_NOT_FOUND.getCode())
                return null;
            throw failure;
        } catch (WarframeMarketDataException failure) {
            log.warn("批量查价中的商品成交统计不可用 商品={}", slug, failure);
            return null;
        }
    }

    /** 完整名称优先走本地索引，其他输入复用市场解析器。 */
    private Lookup lookup(WarframeOfficialNameIndexDTO catalog, String name) {
        WarframeOfficialNameDTO item = exact(catalog, name);
        if (item == null) {
            List<WarframeMarketItemMatchDTO> matches = warframeMarketItemMatcher.match(name);
            if (matches.size() != 1)
                return new Lookup(name, null, matches.isEmpty() ? "未识别商品" : "有多个候选，请补全名称", matches);
            item = matches.getFirst().item();
        }
        String slug = CharSequenceUtil.blankToDefault(item.marketSlug(), item.bkey());
        String title = CharSequenceUtil.blankToDefault(item.localizedName(),
            CharSequenceUtil.blankToDefault(item.officialName(), name));
        return new Lookup(title, slug.toLowerCase(Locale.ROOT), null, List.of());
    }

    /** 一些游戏界面的部件名带「蓝图」，市场目录的同名部件可省略此后缀。 */
    private static WarframeOfficialNameDTO exact(WarframeOfficialNameIndexDTO catalog, String name) {
        String key = WarframeNameNormalizer.item(name);
        List<String> matches = catalog.names().getOrDefault(key, List.of());
        if (matches.isEmpty() && key.endsWith("蓝图"))
            matches = catalog.names().getOrDefault(key.substring(0, key.length() - 2), List.of());
        return matches.size() == 1 ? catalog.items().get(matches.getFirst()) : null;
    }

    /** 保留已确认的市场 slug，或需要展示给用户的消歧状态。 */
    private record Lookup(String name, String slug, String notice, List<WarframeMarketItemMatchDTO> choices) {
        /** @return 已确认商品的市场键，或单独归组的未确认标签 */
        private String key() {
            return slug == null ? "unresolved:" + name : slug;
        }
    }
}
