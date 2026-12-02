package com.nnm.bot.warframe.persistent.curated.pojo.query.reference;

/**
 * Wiki 聊天命令的查询词和候选序号。
 *
 * @param keyword 去除选择参数后的关键词
 * @param choice 从 1 开始的候选序号
 */
public record WarframeWikiQuery(String keyword, int choice) {
}
