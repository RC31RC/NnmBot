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
    /**
     * 初始化QQ 官方上传文件持有的状态与依赖。
     *
     * @param fileName 文件名
     * @param size 本次处理的数据规模
     * @param streams {@code streams}
     */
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
        /**
         * 打开输入流。
         *
         * @return 供调用方继续使用并关闭的流
         * @throws IOException 发生读取、写入或传输错误
         */
        InputStream open() throws IOException;
    }
}
