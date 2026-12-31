package com.nnm.bot.warframe.persistent.curated.pojo.query.reference;

import com.nnm.bot.warframe.constant.WarframeWikiSection;

/** 普通消息按候选序号定位，结构化工具按页读取公开链接。 */
public record WarframeWikiQuery(String keyword, int choice, WarframeWikiSection section) {
}
