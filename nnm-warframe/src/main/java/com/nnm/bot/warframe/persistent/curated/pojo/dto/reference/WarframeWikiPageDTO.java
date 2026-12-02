package com.nnm.bot.warframe.persistent.curated.pojo.dto.reference;

/**
 * 从受管名称或 Wiki 映射查出的页面候选。
 *
 * @param title 玩家看到的名称
 * @param pageName 用于生成 Wiki 链接的页名
 */
public record WarframeWikiPageDTO(String title, String pageName) {
}
