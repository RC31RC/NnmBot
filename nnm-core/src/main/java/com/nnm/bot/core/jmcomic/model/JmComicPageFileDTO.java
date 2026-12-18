package com.nnm.bot.core.jmcomic.model;

import java.nio.file.Path;

/** 待写入 PDF 的本地页。整包图片已经按阅读顺序排列，分片数为零。 */
public record JmComicPageFileDTO(Path path, int segments) {
}
