package com.nnm.bot.warframe.constant;

/** Wiki 的网页候选与已采纳资料视图。只有结构化调用可以选择后者。 */
public enum WarframeWikiSection {
    /** 普通消息按候选序号展示一组链接。 */
    PAGE_LINKS,
    /** 工具按页码返回精确匹配或模糊建议，另带分页前的歧义标记。 */
    PAGE_CANDIDATES, RESOLVE_ENTITY, SEARCH_ITEMS, GET_WEAPON, GET_WARFRAME, GET_MOD, GET_ARCANE, GET_DROP_SOURCES,
    GET_SOURCE_DROPS, GET_BLUEPRINT, COMPARE_WEAPONS
}
