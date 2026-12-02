package com.nnm.bot.core.jmcomic.constant;

/** 整本文件的可交付格式。 */
public enum JmComicFormat {
    PDF("pdf", "application/pdf"), ZIP("zip", "application/zip");

    private final String extension;
    private final String contentType;

    JmComicFormat(String extension, String contentType) {
        this.extension = extension;
        this.contentType = contentType;
    }

    public String extension() {
        return extension;
    }

    public String contentType() {
        return contentType;
    }
}
