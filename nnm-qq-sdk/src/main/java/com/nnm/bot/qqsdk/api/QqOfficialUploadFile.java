package com.nnm.bot.qqsdk.api;

import java.io.IOException;
import java.io.InputStream;
import java.util.Objects;

/**
 * 可供分片线程独立打开的文件。
 *
 * @param fileName 发送给 QQ 的文件名
 * @param size 文件大小，单位为字节
 * @param streams 每次返回一个从开头读取的新流
 */
public record QqOfficialUploadFile(String fileName, long size, StreamSupplier streams) {
    public QqOfficialUploadFile {
        if (fileName == null || fileName.isBlank() || size < 1) {
            throw new IllegalArgumentException("QQ 上传文件名或大小无效");
        }
        Objects.requireNonNull(streams);
    }

    /**
     * 打开一个独立文件流，由上传器在当前工作线程关闭。
     *
     * @return 新文件流
     * @throws IOException 无法打开文件时
     */
    public InputStream openStream() throws IOException {
        return streams.open();
    }

    /** 能报告文件打开失败的流工厂。 */
    @FunctionalInterface
    public interface StreamSupplier {
        InputStream open() throws IOException;
    }
}
