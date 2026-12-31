package com.nnm.bot.warframe.persistent.curated.pojo.vo.watch;

/** 管理端主题下拉项及其支持的筛选形式。 */
public record WarframeSubscriptionTopicVO(String type, String label, boolean filterable, boolean conditionRequired,
    boolean bounty, String defaultBonus) {
}
