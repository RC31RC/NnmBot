package com.nnm.bot.warframe.constant;

/** 同一 Wiki 页面索引的按钮和结构化链接两种输出。 */
public enum WarframeWikiSection {
    /** 普通消息按候选序号展示一组链接。 */
    PAGE_LINKS,
    /** 工具按页码返回精确匹配或模糊建议，另带分页前的歧义标记。 */
    PAGE_CANDIDATES
}
