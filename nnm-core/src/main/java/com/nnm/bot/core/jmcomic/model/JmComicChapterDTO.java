package com.nnm.bot.core.jmcomic.model;

/**
 * 上游章节元数据，仅用于核对章节归属及完整性。
 *
 * @param id 章节编号
 * @param albumId 作品编号
 * @param title 上游章节名
 * @param pageCount 上游公布的页数，字段缺失时为空
 */
public record JmComicChapterDTO(String id, String albumId, String title, Integer pageCount) {
}
