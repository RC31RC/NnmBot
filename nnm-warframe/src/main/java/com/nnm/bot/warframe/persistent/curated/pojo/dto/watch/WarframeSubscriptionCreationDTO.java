package com.nnm.bot.warframe.persistent.curated.pojo.dto.watch;

/** 成员行锁内确认的结果。已有规则仍可展示，仅本次新增才允许结算。 */
public record WarframeSubscriptionCreationDTO(WarframeGroupWatchRuleDTO rule, boolean created) {
}
