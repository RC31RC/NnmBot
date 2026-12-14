package com.nnm.bot.warframe.runtime.mapper.market;

import static com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.SET_SUFFIX;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.text.CharSequenceUtil;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nnm.bot.warframe.persistent.official.pojo.dto.market.OfficialMarketItemDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.OfficialArcaneDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.OfficialUpgradeDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketItemDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketItemDTO.WarframeMarketItemI18nDTO;
import com.nnm.bot.warframe.runtime.rawdata.market.MarketResponseRawData.ItemRawData;
import com.nnm.bot.warframe.runtime.rawdata.market.MarketResponseRawData.I18nRawData;
import jakarta.annotation.Resource;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;
import org.springframework.stereotype.Component;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;

/** 将类型化市场原始物品映射为服务间传输对象。 */
@Component
public class WarframeMarketItemMapper {
    private static final String MARKET_ASSETS = "https://warframe.market/static/assets/";
    private static final Pattern LEADING_ENGLISH_NAME = Pattern.compile("^（英文[：:][^）]+）\\s*");
    @Resource
    private ObjectMapper objectMapper;

    /**
     * 补齐目录中可缺省的说明字段，不通过字符串键查找业务属性。
     *
     * @param itemRawData Jackson 已绑定的市场物品；订单未内嵌详情时可为空
     * @return 非受管物品 DTO，空输入返回无详情的物品对象
     */
    public WarframeMarketItemDTO parse(ItemRawData itemRawData) {
        if (itemRawData == null)
            return new WarframeMarketItemDTO("", null);
        Map<String, WarframeMarketItemI18nDTO> i18n = new LinkedHashMap<>();
        if (CollUtil.isNotEmpty(itemRawData.getI18n()))
            itemRawData.getI18n().forEach((language, value) -> i18n.put(language, i18n(value)));
        if (itemRawData.getEnglish() != null && CharSequenceUtil.isNotBlank(itemRawData.getEnglish().getName())) {
            i18n.putIfAbsent("en", i18n(itemRawData.getEnglish()));
        }
        return new WarframeMarketItemDTO(itemRawData.getId(), itemRawData.getSlug(), itemRawData.getGameRef(),
            itemRawData.getTags(), itemRawData.getSetRoot(), itemRawData.getSetParts(), itemRawData.getQuantityInSet(),
            itemRawData.getRarity(), itemRawData.getBulkTradable(), itemRawData.getSubtypes(), itemRawData.getMaxRank(),
            itemRawData.getMaxCharges(), itemRawData.getMaxAmberStars(), itemRawData.getMaxCyanStars(),
            itemRawData.getBaseEndo(), itemRawData.getEndoMultiplier(), itemRawData.getDucats(),
            itemRawData.getVosfor(), itemRawData.getReqMasteryRank(), itemRawData.getVaulted(),
            itemRawData.getTradingTax(), itemRawData.getTradable(), i18n,
            objectMapper.convertValue(itemRawData, new TypeReference<>() {}));
    }

    /**
     * 将已采纳目录的静态属性投影为订单所需的商品详情。
     *
     * @param officialMarketItem 已采纳的商品
     * @param description 从同一商品的官方游戏身份读取的简介，可为空
     * @return 本地化名称、图标及等级；订单实时数据独立读取
     */
    public WarframeMarketItemDTO fromOfficial(OfficialMarketItemDTO officialMarketItem, String description) {
        String slug = CharSequenceUtil.blankToDefault(officialMarketItem.getSlug(), officialMarketItem.getRecordKey());
        String english = CharSequenceUtil.blankToDefault(officialMarketItem.getNameEn(), officialMarketItem.getName());
        String localized = CharSequenceUtil.blankToDefault(officialMarketItem.getZhName(), english);
        String icon = adoptedIcon(officialMarketItem);
        return new WarframeMarketItemDTO(officialMarketItem.getId(), slug, officialMarketItem.getGameRef(),
            officialMarketItem.getTags(), slug.endsWith(SET_SUFFIX), List.of(), null, null,
            officialMarketItem.getBulkTradable(), officialMarketItem.getSubtypes(),
            integer(officialMarketItem.getMaxRank()), null, integer(officialMarketItem.getMaxAmberStars()),
            integer(officialMarketItem.getMaxCyanStars()), integer(officialMarketItem.getBaseEndo()),
            officialMarketItem.getEndoMultiplier() == null ? null
                : officialMarketItem.getEndoMultiplier().doubleValue(),
            integer(officialMarketItem.getDucats()), null, null, officialMarketItem.getVaulted(), null, true,
            Map.of("en",
                new WarframeMarketItemI18nDTO(english, "", "", icon,
                    officialMarketItem.getThumbUrl(), officialMarketItem.getSubIcon()),
                "zh-hans", new WarframeMarketItemI18nDTO(localized, description, "", icon,
                    officialMarketItem.getThumbUrl(), officialMarketItem.getSubIcon())),
            Map.of());
    }

    /** 将标题需要的游戏简介转为单段纯文本，保留有意义的内容与标点。 */
    public static String cardDescription(String description) {
        if (CharSequenceUtil.isBlank(description))
            return null;
        String plain = Jsoup.parseBodyFragment(description).text();
        String cleaned = LEADING_ENGLISH_NAME.matcher(plain).replaceFirst("");
        return cleaned.startsWith("/Lotus/") ? null : CharSequenceUtil.blankToDefault(cleaned, null);
    }

    /** 读取已采纳的商品说明，中文优先，其次使用英文。 */
    public static String localizedDescription(WarframeMarketItemDTO item) {
        WarframeMarketItemI18nDTO zh = item.i18n().get("zh-hans");
        WarframeMarketItemI18nDTO en = item.i18n().get("en");
        return CharSequenceUtil.firstNonBlank(zh == null ? null : cardDescription(zh.description()),
            en == null ? null : cardDescription(en.description()));
    }

    /** 赋能和 MOD 使用已采纳的满级效果及实际等级，其余商品使用对应物品的游戏说明。 */
    public static String gameDescription(WarframeOfficialRecordReadDTO record) {
        if (record == null)
            return null;
        String effect = switch (record.data()) {
            case OfficialArcaneDTO arcane -> maxRankEffect(arcane.getRanks(), arcane.getFusionLimit(),
                OfficialArcaneDTO.RanksDTO::getRank,
                rank -> effectLines(rank.getStats(), OfficialArcaneDTO.RanksStatsDTO::getZhText,
                    OfficialArcaneDTO.RanksStatsDTO::getText));
            case OfficialUpgradeDTO mod -> maxRankEffect(mod.getRanks(), mod.getFusionLimit(),
                OfficialUpgradeDTO.RanksDTO::getRank,
                rank -> effectLines(rank.getStats(), OfficialUpgradeDTO.RanksStatsDTO::getZhText,
                    OfficialUpgradeDTO.RanksStatsDTO::getText));
            case null, default -> null;
        };
        return CharSequenceUtil.firstNonBlank(effect, cardDescription(record.description()),
            cardDescription(record.longDescription()));
    }

    /** 有强化上限时只接受该等级的效果，保留说明来源缺少满级数据的情况。 */
    private static <T> String maxRankEffect(List<T> ranks, BigDecimal fusionLimit, Function<T, BigDecimal> rankNumber,
        Function<T, String> rankText) {
        T chosen = CollUtil.emptyIfNull(ranks).stream().filter(rank -> {
            BigDecimal number = rankNumber.apply(rank);
            return number != null && (fusionLimit == null || fusionLimit.compareTo(number) == 0);
        }).max(Comparator.comparing(rankNumber)).orElse(null);
        if (chosen == null)
            return null;
        String text = rankText.apply(chosen);
        return text.isBlank() ? null : rankNumber.apply(chosen).stripTrailingZeros().toPlainString() + " 级效果 · " + text;
    }

    /** 逐条优先使用官方中文效果，单条缺译时使用同等级同一行的英文。 */
    private static <T> String effectLines(List<T> lines, Function<T, String> chinese, Function<T, String> english) {
        return String.join(" / ", CollUtil.emptyIfNull(lines).stream()
            .map(line -> CharSequenceUtil.firstNonBlank(cardDescription(chinese.apply(line)),
                cardDescription(english.apply(line))))
            .filter(CharSequenceUtil::isNotBlank).toList());
    }

    /** 优先使用已采纳的游戏物品配图，再使用同一市场商品在目录中保存的图标。 */
    public static String adoptedIcon(OfficialMarketItemDTO item) {
        return CharSequenceUtil.firstNonBlank(imageUrl(item.getGameItemIconUrl()), imageUrl(item.getIconUrl()),
            imageUrl(item.getIcon()), imageUrl(item.getThumbUrl()));
    }

    /** 市场 v2 可用相对资源路径表示图标，将其补为可渲染的地址。 */
    private static String imageUrl(String path) {
        if (CharSequenceUtil.isBlank(path))
            return null;
        if (path.startsWith("https://"))
            return path;
        return path.startsWith("items/") ? MARKET_ASSETS + path : null;
    }

    /**
     * 计算或读取整数。
     *
     * @param value 本次操作接收的值
     * @return 整数
     */
    private static Integer integer(BigDecimal value) {
        return value == null ? null : value.intValueExact();
    }

    /**
     * 构造单个语言的展示文本。
     *
     * @param i18nRawData 原始语言分区，可为空
     * @return 字段缺省时使用空文本的语言 DTO
     */
    private WarframeMarketItemI18nDTO i18n(I18nRawData i18nRawData) {
        return i18nRawData == null ? new WarframeMarketItemI18nDTO("", "", "", "", "", "")
            : new WarframeMarketItemI18nDTO(i18nRawData.getName(), i18nRawData.getDescription(),
                i18nRawData.getWikiLink(),
                CharSequenceUtil.firstNonBlank(imageUrl(i18nRawData.getIcon()), imageUrl(i18nRawData.getThumb())),
                imageUrl(i18nRawData.getThumb()), i18nRawData.getSubIcon());
    }
}
