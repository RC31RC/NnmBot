package com.nnm.bot.warframe.runtime.service.worldstate.impl;

import static com.nnm.bot.warframe.runtime.constant.WarframeWorldStateDisplayConstants.PLATINUM_CURRENCY_KEY;

import com.nnm.bot.warframe.runtime.constant.WarframeFlashSaleConstants;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldPriceVO;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 为官方商城、每日特惠和商人兑换组装共用的金额、货币和图标。 */
record WarframeWorldStatePriceProjection(String creditsIcon, String platinumIcon, Set<String> tennoGenItems,
    Map<String, BigDecimal> steamQuotes) {
    static final String CREDITS_OVERRIDE = "regularOverride";
    static final String PREMIUM_OVERRIDE = "premiumOverride";
    static final String ORIGINAL_PRICE = "originalPrice";
    static final String SALE_PRICE = "salePrice";
    private static final String DAILY_DEALS = "每日特惠";
    private static final Set<String> PRICE_SECTIONS =
        Set.of(WarframeFlashSaleConstants.SECTION_TITLE, DAILY_DEALS, "奸商", "宝库商人");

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
            addPrice(prices, display.remove(CREDITS_OVERRIDE), "credits", creditsIcon, "游戏现金");
            Object override = display.remove(PREMIUM_OVERRIDE);
            if (itemKey instanceof String key && tennoGenItems.contains(key)) {
                display.remove("platinumImageUrl");
                BigDecimal quote = steamQuotes.get(key);
                if (quote != null) {
                    prices.add(new WarframeWorldPriceVO(WarframeFlashSaleConstants.CNY_CURRENCY_KEY, quote, null,
                        "¥" + quote.toPlainString() + "（Steam 国区）"));
                }
            } else {
                addPrice(prices, override, PLATINUM_CURRENCY_KEY, platinumIcon,
                    WarframeFlashSaleConstants.PLATINUM_PRICE_LABEL);
            }
        } else if (DAILY_DEALS.equals(section)) {
            addPrice(prices, display.get(ORIGINAL_PRICE), PLATINUM_CURRENCY_KEY, platinumIcon, "白金（原价）");
            addPrice(prices, display.get(SALE_PRICE), PLATINUM_CURRENCY_KEY, platinumIcon, "白金（特惠价）");
        } else {
            addPrice(prices, display.get("credits"), "credits", creditsIcon, "游戏现金");
            addPrice(prices, display.get("platinum"), PLATINUM_CURRENCY_KEY, platinumIcon, "白金");
            addPrice(prices, display.get("ducats"), "ducats", display.get("ducatsImageUrl"), "杜卡特");
            addPrice(prices, display.get("ayaPrice"), "aya", display.get("ayaImageUrl"), "阿耶精华");
            addPrice(prices, display.get("regalAyaPrice"), "regal-aya", display.get("regalAyaImageUrl"), "御品阿耶精华");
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
     */
    private static void addPrice(List<WarframeWorldPriceVO> prices, Object value, String currencyKey, Object icon,
        String label) {
        if (value instanceof Number amount && amount.doubleValue() > 0)
            prices.add(WarframeWorldPriceVO.of(currencyKey, new BigDecimal(amount.toString()),
                icon instanceof String url ? url : null, label));
    }
}
