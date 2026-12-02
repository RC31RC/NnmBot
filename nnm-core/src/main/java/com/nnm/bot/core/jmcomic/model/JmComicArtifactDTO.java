package com.nnm.bot.core.jmcomic.model;

/** Redis 中只保留已完成文件 的对象键和交付元数据。 */
public record JmComicArtifactDTO(String objectId, String title, String fileName, int pageCount, long size) {
}
