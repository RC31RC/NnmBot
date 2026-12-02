package com.nnm.bot.core.jmcomic.model;

import com.nnm.bot.core.jmcomic.constant.JmComicFormat;

/**
 * 已规范化的下载目标。
 *
 * @param albumId 作品编号
 * @param chapterId 指定章节编号，整部下载时为空
 */
public record JmComicDownloadTarget(String albumId, String chapterId) {

    /**
     * 单章直接交付 PDF，作品压缩包保留章节边界。
     *
     * @return 交付格式
     */
    public JmComicFormat format() {
        return chapterId == null ? JmComicFormat.ZIP : JmComicFormat.PDF;
    }

    /**
     * 返回可用于文件名及成品索引的标识。
     *
     * @return 作品号，或包含作品号和章节号的标识
     */
    public String artifactId() {
        return chapterId == null ? albumId : albumId + "-chapter-" + chapterId;
    }
}
