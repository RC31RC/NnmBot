package com.nnm.bot.warframe.persistent.curated.pojo.vo.reference;

/** 受管文章候选。exact 描述检索方式，ambiguous 按分页前的候选总数判断。 */
public record WarframeWikiPageVO(String title, String href, boolean exact, boolean ambiguous) {
}
