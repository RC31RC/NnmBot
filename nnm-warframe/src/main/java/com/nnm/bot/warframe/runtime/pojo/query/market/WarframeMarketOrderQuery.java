package com.nnm.bot.warframe.runtime.pojo.query.market;

import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.OrderFilter;
import java.util.Locale;
import java.util.Objects;

/** 业务服务使用的订单查询条件；页码从 1 开始。 */
public record WarframeMarketOrderQuery(String itemInput, String marketSlug, String platform, OrderFilter filter,
    boolean maxLevel, int page, boolean includeSetDetails) {

    /**
     * 构造市场订单查询，并保存初始化参数。
     *
     * @param itemInput 物品输入。
     * @param marketSlug 市场地址标识。
     * @param platform 市场或官方接口使用的平台代码。
     * @param filter 筛选。
     * @param maxLevel 最大等级。
     * @param page 从一开始的页码。
     * @param includeSetDetails 需要展示套装部件时，额外获取部件资料。
     */
    public WarframeMarketOrderQuery {
        itemInput = CharSequenceUtil.trim(Objects.requireNonNullElse(itemInput, ""));
        marketSlug = CharSequenceUtil.trim(Objects.requireNonNullElse(marketSlug, "")).toLowerCase(Locale.ROOT);
        platform = CharSequenceUtil.trim(Objects.requireNonNullElse(platform, "")).toLowerCase(Locale.ROOT);
        filter = Objects.requireNonNullElse(filter, OrderFilter.ALL);
        page = Math.max(1, page);
    }

}
