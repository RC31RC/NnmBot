package com.nnm.bot.warframe.runtime.pojo.dto.market;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.PresenceStatus;

/** 单条可展示订单，不将上游原始 JSON、内部用户字段混入命令输出。 */
public record WarframeMarketOrderEntryDTO(@JsonPropertyDescription("订单编号") String id,
    @JsonPropertyDescription("订单方向") String orderType, @JsonPropertyDescription("玩家") String userName,
    @JsonPropertyDescription("信誉") String reputation, @JsonPropertyDescription("白金单价") int platinum,
    @JsonPropertyDescription("数量") int quantity, @JsonPropertyDescription("每次交易数量") Integer perTrade,
    @JsonPropertyDescription("物品变体") String subtype, @JsonPropertyDescription("等级") Integer rank,
    @JsonPropertyDescription("剩余次数") Integer charges, @JsonPropertyDescription("琥珀星数量") Integer amberStars,
    @JsonPropertyDescription("青蓝星数量") Integer cyanStars, @JsonPropertyDescription("在线状态代码") String status,
    @JsonPropertyDescription("在线状态") String statusText, @JsonPropertyDescription("订单更新时间") String updatedAt) {

    /** 从订单和关联玩家提取展示字段，缺失的信誉值留空。 */
    public static WarframeMarketOrderEntryDTO from(WarframeMarketOrderDTO warframeMarketOrderDTO) {
        WarframeMarketUserDTO user = warframeMarketOrderDTO.user();
        String statusText = PresenceStatus.fromCode(user.status()).displayText(user.status());
        String reputation = user.reputation() == null ? "" : user.reputation().toString();
        return new WarframeMarketOrderEntryDTO(warframeMarketOrderDTO.id(), warframeMarketOrderDTO.orderType(),
            user.ingameName(), reputation, warframeMarketOrderDTO.platinum(), warframeMarketOrderDTO.quantity(),
            warframeMarketOrderDTO.perTrade(), warframeMarketOrderDTO.subtype(), warframeMarketOrderDTO.rank(),
            warframeMarketOrderDTO.charges(), warframeMarketOrderDTO.amberStars(), warframeMarketOrderDTO.cyanStars(),
            user.status(), statusText, warframeMarketOrderDTO.updatedAt());
    }
}
