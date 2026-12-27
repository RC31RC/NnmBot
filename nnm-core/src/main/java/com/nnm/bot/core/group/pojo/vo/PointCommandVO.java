package com.nnm.bot.core.group.pojo.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.nnm.bot.core.plugin.annotation.CommandTextHidden;
import com.nnm.bot.core.plugin.annotation.CommandTextInline;

/** 签到结算的展示对象，不暴露平台内部身份标识。 */
@CommandTextInline
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PointCommandVO(@JsonPropertyDescription("当前积分") long points,
    @JsonPropertyDescription("累计获得") Long totalEarned, @JsonPropertyDescription("累计消耗") Long totalSpent,
    String signInDate, String greeting, Long signInDays, Long rewardPoints, long coins, Long rewardCoins,
    @CommandTextHidden String artwork, String artist, Long pid) {
}
