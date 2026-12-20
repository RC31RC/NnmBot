package com.nnm.bot.warframe.runtime.service.worldstate.impl;

import static com.nnm.bot.warframe.runtime.constant.WarframeWorldStateDisplayConstants.CREDITS_CURRENCY_KEY;
import static com.nnm.bot.warframe.runtime.constant.WarframeWorldStateDisplayConstants.DUCATS_CURRENCY_KEY;
import static com.nnm.bot.warframe.runtime.constant.WarframeWorldStateDisplayConstants.PLATINUM_CURRENCY_KEY;
import static com.nnm.bot.warframe.runtime.service.worldstate.impl.WarframeWorldStateProjectionFields.normalize;

import com.nnm.bot.warframe.runtime.constant.WarframeFlashSaleConstants;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldPriceVO;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 为官方商城、每日特惠和商人兑换组装共用的金额、货币和图标。 */
record WarframeWorldStatePriceProjection(String creditsIcon, String platinumIcon, Map<String, BigDecimal> steamQuotes) {
    static final String CREDITS_OVERRIDE = "regularOverride";
    static final String PREMIUM_OVERRIDE = "premiumOverride";
    static final String ORIGINAL_PRICE = "originalPrice";
    static final String SALE_PRICE = "salePrice";
    private static final String DAILY_DEALS = "每日特惠";
    private static final String WORKSHOP_PATH_SEGMENT = "/steamworkshop/";
    private static final Set<String> PRICE_SECTIONS =
        Set.of(WarframeFlashSaleConstants.SECTION_TITLE, DAILY_DEALS, "奸商", "宝库商人");

    /**
     * @param itemKey 官方物品路径
     * @return 路径是否明确属于 Steam 工坊
     */
    static boolean isSteamWorkshopItem(String itemKey) {
        return normalize(itemKey).contains(WORKSHOP_PATH_SEGMENT);
    }

    /**
     * 在原始投影的展示副本内补充计价列表。
     *
     * @param display 可变的展示副本。
     * @param section 展示分区标题。
     * @param itemKey 名称翻译前的原始物品身份。
     */
    void decorate(Map<String, Object> display, String section, Object itemKey) {
        if (!PRICE_SECTIONS.contains(section) || !(display.get("item") instanceof String))
            return;
        List<WarframeWorldPriceVO> prices = new ArrayList<>();
        if (WarframeFlashSaleConstants.SECTION_TITLE.equals(section)) {
            addPrice(prices, display.remove(CREDITS_OVERRIDE), CREDITS_CURRENCY_KEY, creditsIcon, "游戏现金", null);
            Object override = display.remove(PREMIUM_OVERRIDE);
            BigDecimal steamQuote = itemKey instanceof String key ? steamQuotes.get(key) : null;
            // 描述里的署名只用于查价。只有实际报价或明确的工坊路径能覆盖商城白金字段。
            if (steamQuote != null) {
                display.remove("platinumImageUrl");
                prices.add(new WarframeWorldPriceVO(WarframeFlashSaleConstants.CNY_CURRENCY_KEY, steamQuote, null,
                    "¥" + steamQuote.toPlainString() + "（Steam 国区）", null));
            } else if (itemKey instanceof String key && isSteamWorkshopItem(key)) {
                display.remove("platinumImageUrl");
            } else {
                addPrice(prices, override, PLATINUM_CURRENCY_KEY, platinumIcon,
                    WarframeFlashSaleConstants.PLATINUM_PRICE_LABEL, "商城 · 适用平台");
            }
        } else if (DAILY_DEALS.equals(section)) {
            addPrice(prices, display.get(ORIGINAL_PRICE), PLATINUM_CURRENCY_KEY, platinumIcon, "白金（原价）", "原价");
            addPrice(prices, display.get(SALE_PRICE), PLATINUM_CURRENCY_KEY, platinumIcon, "白金（特惠价）", "特惠价");
        } else {
            addPrice(prices, display.get("credits"), CREDITS_CURRENCY_KEY, creditsIcon, "游戏现金", null);
            addPrice(prices, display.get("platinum"), PLATINUM_CURRENCY_KEY, platinumIcon, "白金", null);
            addPrice(prices, display.get("ducats"), DUCATS_CURRENCY_KEY, display.get("ducatsImageUrl"), "杜卡特", null);
            addPrice(prices, display.get("ayaPrice"), "aya", display.get("ayaImageUrl"), "阿耶精华", null);
            addPrice(prices, display.get("regalAyaPrice"), "regal-aya", display.get("regalAyaImageUrl"), "御品阿耶精华",
                null);
        }
        if (!prices.isEmpty())
            display.put("prices", List.copyOf(prices));
    }

    /**
     * 添加价格。
     *
     * @param prices 价格
     * @param value 本次操作接收的值
     * @param currencyKey 货币键
     * @param icon 图标
     * @param label 标签
     * @param qualifier 切换为图标后仍需显示的报价说明
     */
    private static void addPrice(List<WarframeWorldPriceVO> prices, Object value, String currencyKey, Object icon,
        String label, String qualifier) {
        if (value instanceof Number amount && amount.doubleValue() > 0)
            prices.add(WarframeWorldPriceVO.of(currencyKey, new BigDecimal(amount.toString()),
                icon instanceof String url ? url : null, label, qualifier));
    }
}
