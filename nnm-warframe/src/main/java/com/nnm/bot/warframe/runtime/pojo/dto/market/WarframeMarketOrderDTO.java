package com.nnm.bot.warframe.runtime.pojo.dto.market;

import cn.hutool.core.text.CharSequenceUtil;
import cn.hutool.core.collection.CollUtil;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Warframe Market 单条订单的结构化投影。
 */
public record WarframeMarketOrderDTO(String id, String orderType, int platinum, int quantity, Integer perTrade,
    String subtype, Integer rank, Integer charges, Integer amberStars, Integer cyanStars, boolean visible,
    String createdAt, String updatedAt, String itemId, String groupId, WarframeMarketUserDTO user,
    Map<String, Object> rawFields) {

    /**
     * 构造市场订单传输对象，并保存初始化参数。
     *
     * @param id 目标记录的本地主键或协议标识。
     * @param orderType 订单类型。
     * @param platinum 铂金。
     * @param quantity 数量。
     * @param perTrade 每次交易。
     * @param subtype 子类型。
     * @param rank 等级。
     * @param charges 充能。
     * @param amberStars 琥珀星槽。
     * @param cyanStars 青蓝星槽。
     * @param visible 公开状态。
     * @param createdAt 创建时间时刻。
     * @param updatedAt 更新时间时刻。
     * @param itemId 当前物品的本地主键或上游标识。
     * @param groupId 订阅所属群组的本地主键。
     * @param user 用户。
     * @param rawFields 原始字段。
     */
    public WarframeMarketOrderDTO {
        id = CharSequenceUtil.trimToEmpty(id);
        orderType = CharSequenceUtil.trimToEmpty(orderType);
        subtype = CharSequenceUtil.trimToEmpty(subtype);
        createdAt = CharSequenceUtil.trimToEmpty(createdAt);
        updatedAt = CharSequenceUtil.trimToEmpty(updatedAt);
        itemId = CharSequenceUtil.trimToEmpty(itemId);
        groupId = CharSequenceUtil.trimToEmpty(groupId);
        user = user == null ? WarframeMarketUserDTO.empty() : user;
        rawFields =
            CollUtil.isEmpty(rawFields) ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(rawFields));
    }
}
