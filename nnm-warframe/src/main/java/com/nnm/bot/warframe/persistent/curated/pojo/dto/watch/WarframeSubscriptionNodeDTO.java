package com.nnm.bot.warframe.persistent.curated.pojo.dto.watch;

/** 已采纳星图的订阅选项，不代表节点当前有裂缝。 */
public record WarframeSubscriptionNodeDTO(String key, boolean railjack, String mission, String planet, String name) {
}
