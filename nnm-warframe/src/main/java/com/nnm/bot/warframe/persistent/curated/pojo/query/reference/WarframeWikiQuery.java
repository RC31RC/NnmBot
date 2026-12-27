package com.nnm.bot.warframe.persistent.curated.pojo.query.reference;

import com.nnm.bot.warframe.constant.WarframeWikiSection;

/** 网页候选使用从 1 开始的序号，资料视图使用页码。等级与对比对象仅在对应视图生效。 */
public record WarframeWikiQuery(String keyword, int choice, WarframeWikiSection section, Integer rank, String other) {
}
