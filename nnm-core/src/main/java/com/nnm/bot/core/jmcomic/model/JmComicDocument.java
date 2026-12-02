package com.nnm.bot.core.jmcomic.model;

import com.nnm.bot.core.jmcomic.constant.JmComicFormat;
import java.nio.file.Path;

/** 已校验的交付文件及仅归当前命令所有的临时目录。 */
public record JmComicDocument(String albumId, String title, int pageCount, JmComicFormat format, Path path,
    Path workspace) {
}
