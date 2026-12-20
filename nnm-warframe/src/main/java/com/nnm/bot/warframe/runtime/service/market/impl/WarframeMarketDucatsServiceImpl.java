package com.nnm.bot.warframe.runtime.service.market.impl;

import static com.nnm.bot.warframe.runtime.constant.WarframeWorldStateDisplayConstants.DUCATS_CURRENCY_KEY;
import static com.nnm.bot.warframe.runtime.constant.WarframeWorldStateDisplayConstants.PLATINUM_CURRENCY_KEY;

import cn.hutool.core.text.CharSequenceUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.common.http.HttpClient.HttpResult;
import com.nnm.bot.warframe.constant.WarframeCacheNames;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.mapper.market.WarframeMarketImages;
import com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialReferenceKeys;
import com.nnm.bot.warframe.persistent.official.pojo.dto.crafting.OfficialRecipeDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.market.OfficialMarketItemDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.market.WarframeMarketCatalogDTO.ProductDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.WarframeRelicDetailsDTO.RewardDTO;
import com.nnm.bot.warframe.persistent.official.service.market.WarframeMarketCatalogService;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialLookupService;
import com.nnm.bot.warframe.runtime.cache.WarframeCacheReader;
import com.nnm.bot.warframe.runtime.client.market.WarframeMarketApiClient;
import com.nnm.bot.warframe.runtime.config.market.WarframeMarketApiProperties;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.MarketErrorCode;
import com.nnm.bot.warframe.runtime.mapper.market.WarframeCurrencyIconMapper;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeRelicQuoteDTO;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeDucatRankingVO.ItemVO;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeDucatRankingVO.PeriodVO;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeDucatRankingVO;
import com.nnm.bot.warframe.runtime.rawdata.market.MarketResponseRawData.DucatRawData;
import com.nnm.bot.warframe.runtime.rawdata.market.MarketResponseRawData.PayloadRawData;
import com.nnm.bot.warframe.runtime.rawdata.market.MarketResponseRawData;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketDucatsService;
import jakarta.annotation.Resource;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** 仅成交统计来自市场动态 API，静态商品名称从审核成品关联；不为每条推荐联网查物品。 */
@Service
@Slf4j
public class WarframeMarketDucatsServiceImpl implements WarframeMarketDucatsService {
    @Resource
    private WarframeMarketApiClient warframeMarketApiClient;
    @Resource
    private WarframeCacheReader warframeCacheReader;
    @Resource
    private WarframeMarketApiProperties warframeMarketApiProperties;
    @Resource
    private WarframeMarketCatalogService warframeMarketCatalogService;
    @Resource
    private ObjectMapper objectMapper;
    /** 为杜卡德数量和成交价格补充对应的图标。 */
    @Resource
    private WarframeCurrencyIconMapper warframeCurrencyIconMapper;

    /**
     * 按业务规则生成成交统计排行。
     *
     * @param gold 金档。
     * @param keyword 筛选使用的关键词。
     * @param page 从一开始的页码。
     * @return 匹配的业务结果；没有有效数据时为空。
     */
    @Override
    public Optional<WarframeDucatRankingVO> ranking(boolean gold, String keyword, int page) {
        Optional<List<RawPeriod>> raw = periods();
        if (raw.isEmpty())
            return Optional.empty();
        Map<String, ProductDTO> catalog = warframeMarketCatalogService.current().byId();
        List<PeriodVO> periods = new ArrayList<>();
        String filter = keyword == null ? "" : CharSequenceUtil.trim(keyword).toLowerCase(Locale.ROOT);
        for (RawPeriod period : raw.get()) {
            List<ItemVO> items = period.rows().stream()
                .filter(row -> gold ? row.ducats() == 100 : row.ducats() >= 45 && row.ducats() < 100)
                .map(row -> localize(row, catalog))
                .filter(row -> CharSequenceUtil.isBlank(filter) || row.name().toLowerCase(Locale.ROOT).contains(filter)
                    || row.slug().toLowerCase(Locale.ROOT).contains(filter))
                .sorted(Comparator.comparing(ItemVO::ducatsPerPlatinum).reversed().thenComparing(ItemVO::itemId))
                .limit(warframeMarketApiProperties.getDucatsLimit()).skip((long)(Math.max(1, page) - 1) * 10).limit(10)
                .toList();
            periods.add(new PeriodVO(period.name(), items));
        }
        return Optional.of(new WarframeDucatRankingVO(completeRankingIcons(periods, catalog), page,
            "来源：Warframe Market 成交统计；按加权金币/铂金比值排序，成交均价不代表当前挂单价格。",
            warframeCurrencyIconMapper.resolve(DUCATS_CURRENCY_KEY),
            warframeCurrencyIconMapper.resolve(PLATINUM_CURRENCY_KEY)));
    }

    /** {@inheritDoc} */
    @Override
    public Map<String, ItemVO> dailyQuotes() {
        Map<String, ItemVO> byId = new LinkedHashMap<>();
        periods().ifPresent(snapshot -> snapshot.getLast().rows().forEach(row -> byId.putIfAbsent(row.itemId(), row)));
        return Map.copyOf(byId);
    }

    /** 两个统计周期先分页再合并缺图身份，只批量查一次配方，完整榜单不额外查库。 */
    private List<PeriodVO> completeRankingIcons(List<PeriodVO> periods, Map<String, ProductDTO> catalog) {
        Map<String, String> missing = new LinkedHashMap<>();
        for (PeriodVO period : periods) {
            for (ItemVO item : period.items()) {
                ProductDTO product = catalog.get(item.itemId());
                if (CharSequenceUtil.isBlank(item.iconUrl()) && product != null
                    && CharSequenceUtil.isNotBlank(product.gameItemUniqueName()))
                    missing.put(item.itemId(), product.gameItemUniqueName());
            }
        }
        if (missing.isEmpty())
            return periods;
        List<String> keys = missing.values().stream()
            .flatMap(key -> WarframeOfficialReferenceKeys.candidates(key).stream()).distinct().toList();
        Map<String, WarframeOfficialRecordReadDTO> recipes =
            warframeOfficialLookupService.records(WarframeOfficialDataDomain.RECIPE, keys);
        return periods.stream().map(period -> new PeriodVO(period.name(), period.items().stream().map(item -> {
            String key = missing.get(item.itemId());
            if (key == null)
                return item;
            return new ItemVO(item.itemId(), item.name(), item.slug(), recipeIcon(recipes, key, item.iconUrl()),
                item.ducats(), item.weightedPrice(), item.ducatsPerPlatinum(), item.volume(), item.statisticsAt());
        }).toList())).toList();
    }

    /** 仅接受已采纳配方指向的产物图，未命中时保留原图。 */
    private static String recipeIcon(Map<String, WarframeOfficialRecordReadDTO> recipes, String itemKey,
        String original) {
        for (String key : WarframeOfficialReferenceKeys.candidates(itemKey)) {
            WarframeOfficialRecordReadDTO recipe = recipes.get(key.toLowerCase(Locale.ROOT));
            if (recipe != null && recipe.data() instanceof OfficialRecipeDTO blueprint
                && CharSequenceUtil.isNotBlank(blueprint.getResultItemIconUrl()))
                return blueprint.getResultItemIconUrl();
        }
        return original;
    }

    /** 部分蓝图的市场图需要站点验证，优先展示官方配方所指向的产物。 */
    private static boolean needsRecipe(String icon) {
        return CharSequenceUtil.isBlank(icon) || icon.startsWith("https://warframe.market/");
    }

    /** 按官方身份批量读取可见奖励，避免反查遗物时加载全部奖励详情。 */
    @Resource
    private WarframeOfficialLookupService warframeOfficialLookupService;

    /** {@inheritDoc} */
    @Override
    public Map<RewardDTO, WarframeRelicQuoteDTO> relicQuotes(List<RewardDTO> rewards) {
        List<String> slugs =
            rewards.stream().map(RewardDTO::marketSlug).filter(CharSequenceUtil::isNotBlank).distinct().toList();
        List<String> recipes = rewards.stream().filter(row -> needsRecipe(row.iconUrl()))
            .flatMap(row -> WarframeOfficialReferenceKeys.candidates(row.itemKey()).stream()).distinct().toList();
        Map<String, WarframeOfficialRecordReadDTO> items = slugs.isEmpty() ? Map.of()
            : warframeOfficialLookupService.records(WarframeOfficialDataDomain.MARKET_ITEM, slugs);
        Map<String, WarframeOfficialRecordReadDTO> blueprints = recipes.isEmpty() ? Map.of()
            : warframeOfficialLookupService.records(WarframeOfficialDataDomain.RECIPE, recipes);
        Map<String, ItemVO> prices = Map.of();
        if (!items.isEmpty()) {
            try {
                prices = dailyQuotes();
            } catch (SystemException failure) {
                log.warn("遗物行情不可用，保留官方奖励与杜卡德", failure);
            }
        }
        Map<RewardDTO, WarframeRelicQuoteDTO> quotes = new LinkedHashMap<>();
        for (RewardDTO reward : rewards) {
            String slug = Objects.toString(reward.marketSlug(), "").toLowerCase(Locale.ROOT);
            WarframeOfficialRecordReadDTO record = items.get(slug);
            OfficialMarketItemDTO item =
                record != null && record.data() instanceof OfficialMarketItemDTO market ? market : null;
            ItemVO daily = item == null || item.getId() == null ? null : prices.get(item.getId());
            Integer ducats = item == null || item.getDucats() == null ? null : item.getDucats().intValue();
            if (daily != null && daily.ducats() > 0)
                ducats = daily.ducats();
            BigDecimal price = daily == null ? null : daily.weightedPrice();
            if (price != null && price.signum() <= 0)
                price = null;
            BigDecimal ratio = price == null || ducats == null || ducats <= 0 ? null
                : BigDecimal.valueOf(ducats).divide(price, 2, RoundingMode.HALF_UP).stripTrailingZeros();
            String icon = item == null ? null : WarframeMarketImages.adoptedIcon(item);
            if (CharSequenceUtil.isBlank(icon))
                icon = reward.iconUrl();
            if (needsRecipe(icon))
                icon = recipeIcon(blueprints, reward.itemKey(), icon);
            quotes.put(reward, new WarframeRelicQuoteDTO(icon, ducats, price, ratio));
        }
        return quotes;
    }

    /** 排行和批量查价共用一份缓存的市场响应。 */
    private Optional<List<RawPeriod>> periods() {
        return warframeCacheReader.get(WarframeCacheNames.MARKET_STATISTICS,
            "ducats:" + warframeMarketApiProperties.getPlatform(), this::download);
    }

    /**
     * 下载指定外部数据并执行协议边界检查。
     *
     * @return 匹配的业务结果；没有有效数据时为空。
     */
    private Optional<List<RawPeriod>> download() {
        HttpResult httpResult = warframeMarketApiClient.fetchDucatsResult();
        if (httpResult == null || !httpResult.isSuccess() || httpResult.body() == null)
            return Optional.empty();
        try {
            MarketResponseRawData<Void> root = objectMapper.readValue(httpResult.body(),
                objectMapper.getTypeFactory().constructParametricType(MarketResponseRawData.class, Void.class));
            PayloadRawData payloadRawData = root.getPayload();
            if (payloadRawData == null || payloadRawData.getPreviousHour() == null
                || payloadRawData.getPreviousDay() == null) {
                throw new SystemException(MarketErrorCode.RESPONSE_INVALID, "杜卡德统计缺少小时或日统计分区");
            }
            List<RawPeriod> result = List.of(period("上一小时", payloadRawData.getPreviousHour()),
                period("上一日", payloadRawData.getPreviousDay()));
            return Optional.of(List.copyOf(result));
        } catch (IOException exception) {
            throw new SystemException(MarketErrorCode.RESPONSE_INVALID, "杜卡德统计响应无法解析", exception);
        }
    }

    /**
     * 将一个统计分区转换为排序使用的精确数值。
     *
     * @param label 分区的中文名称
     * @param values Jackson 已绑定的成交统计
     * @return 排除缺少物品身份或无效比值记录的统计分区
     */
    private RawPeriod period(String label, List<DucatRawData> values) {
        List<ItemVO> rows = new ArrayList<>();
        for (DucatRawData ducatRawData : values) {
            if (ducatRawData == null || ducatRawData.getItem() == null || ducatRawData.getDucats() == null
                || ducatRawData.getRatio() == null || ducatRawData.getRatio().signum() <= 0)
                continue;
            rows.add(new ItemVO(ducatRawData.getItem(), "", "", null, ducatRawData.getDucats(),
                ducatRawData.getWeightedPrice(), ducatRawData.getRatio(),
                ducatRawData.getVolume() == null ? 0 : ducatRawData.getVolume(), ducatRawData.getDatetime()));
        }
        return new RawPeriod(label, List.copyOf(rows));
    }

    /**
     * 结合已采纳资料补全名称与地址标识。
     *
     * @param itemVO 当前物品或集合成员。
     * @param catalog 资料目录。
     * @return 单个物品的展示条目。
     */
    private static ItemVO localize(ItemVO itemVO, Map<String, ProductDTO> catalog) {
        ProductDTO catalogItem = itemVO.itemId() == null ? null : catalog.get(itemVO.itemId());
        return new ItemVO(itemVO.itemId(),
            catalogItem == null || catalogItem.name() == null ? "未收录物品" : catalogItem.name(),
            catalogItem == null ? "" : catalogItem.slug(), catalogItem == null ? null : catalogItem.iconUrl(),
            itemVO.ducats(), itemVO.weightedPrice(), itemVO.ducatsPerPlatinum(), itemVO.volume(),
            itemVO.statisticsAt());
    }

    private record RawPeriod(String name, List<ItemVO> rows) {
    }
}
