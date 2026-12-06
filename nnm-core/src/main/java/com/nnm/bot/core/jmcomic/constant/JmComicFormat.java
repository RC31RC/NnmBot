package com.nnm.bot.core.jmcomic.constant;

/** 整本文件的可交付格式。 */
public enum JmComicFormat {
    PDF("pdf", "application/pdf"), ZIP("zip", "application/zip");

    private final String extension;
    private final String contentType;

    /**
     * 初始化JM格式持有的状态与依赖。
     *
     * @param extension {@code extension}
     * @param contentType 内容类型
     */
    JmComicFormat(String extension, String contentType) {
        this.extension = extension;
        this.contentType = contentType;
    }

    /**
     * 返回{@code extension}。
     *
     * @return {@code extension}文本
     */
    public String extension() {
        return extension;
    }

    /**
     * 返回内容类型。
     *
     * @return 内容类型文本
     */
    public String contentType() {
        return contentType;
    }
}
