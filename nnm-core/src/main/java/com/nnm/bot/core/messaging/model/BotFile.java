package com.nnm.bot.core.messaging.model;

import cn.hutool.core.text.CharSequenceUtil;

import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.ObjUtil;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/**
 * 渠道无关的文件消息。小文件可使用内存字节，大文件使用磁盘路径避免重复复制。
 */
public final class BotFile {

    /** 用户可见文件名。 */
    private final String fileName;
    /** 文件 MIME 类型。 */
    private final String contentType;
    /** 小文件的内存内容，与 path 二选一。 */
    private final byte[] content;
    /** 大文件的本地路径，与 content 二选一。 */
    private final Path path;

    /**
     * 初始化机器人文件持有的状态与依赖。
     *
     * @param fileName 文件名
     * @param contentType 内容类型
     * @param content 内容
     */
    public BotFile(String fileName, String contentType, byte[] content) {
        this(fileName, contentType, content, null);
    }

    /**
     * 初始化机器人文件持有的状态与依赖。
     *
     * @param fileName 文件名
     * @param contentType 内容类型
     * @param path 路径
     */
    public BotFile(String fileName, String contentType, Path path) {
        this(fileName, contentType, null, path);
    }

    /**
     * 初始化机器人文件持有的状态与依赖。
     *
     * @param fileName 文件名
     * @param contentType 内容类型
     * @param content 内容
     * @param path 路径
     */
    private BotFile(String fileName, String contentType, byte[] content, Path path) {
        if (CharSequenceUtil.isBlank(fileName)) {
            throw new IllegalArgumentException("fileName must not be blank");
        }
        if (CharSequenceUtil.isBlank(contentType)) {
            throw new IllegalArgumentException("contentType must not be blank");
        }
        boolean hasContent = ArrayUtil.isNotEmpty(content);
        boolean hasPath = ObjUtil.isNotNull(path);
        if (hasContent == hasPath) {
            throw new IllegalArgumentException("exactly one of content or path is required");
        }
        if (hasPath && (!Files.isRegularFile(path) || !Files.isReadable(path))) {
            throw new IllegalArgumentException("file path must be a readable regular file: " + path);
        }
        this.fileName = CharSequenceUtil.trim(fileName);
        this.contentType = CharSequenceUtil.trim(contentType).toLowerCase();
        this.content = hasContent ? Arrays.copyOf(content, content.length) : null;
        this.path = hasPath ? path.toAbsolutePath().normalize() : null;
    }

    /**
     * 返回文件名。
     *
     * @return 文件名文本
     */
    public String fileName() {
        return this.fileName;
    }

    /**
     * 返回内容类型。
     *
     * @return 内容类型文本
     */
    public String contentType() {
        return this.contentType;
    }

    /**
     * 提供可消费的正文。
     *
     * @return 可消费的正文
     */
    public byte[] content() {
        if (ObjUtil.isNull(this.content)) {
            throw new IllegalStateException("file content is path-backed");
        }
        return Arrays.copyOf(this.content, this.content.length);
    }

    /**
     * 返回路径。
     *
     * @return 路径
     */
    public Path path() {
        return this.path;
    }

    /**
     * 检查由文件支持是否满足条件。
     *
     * @return 检查通过时返回 true
     */
    public boolean pathBacked() {
        return ObjUtil.isNotNull(this.path);
    }

    /**
     * 计算或读取大小。
     *
     * @return 大小
     * @throws IOException 发生读取、写入或传输错误
     */
    public long size() throws IOException {
        return this.pathBacked() ? Files.size(this.path) : this.content.length;
    }

    /**
     * 打开流。
     *
     * @return 供调用方继续使用并关闭的流
     * @throws IOException 发生读取、写入或传输错误
     */
    public InputStream openStream() throws IOException {
        return this.pathBacked() ? Files.newInputStream(this.path) : new ByteArrayInputStream(this.content);
    }

    /**
     * 读取全部字节。
     *
     * @param maxBytes 允许的最大字节数
     * @return 读取全部字节
     * @throws IOException 发生读取、写入或传输错误
     */
    public byte[] readAllBytes(long maxBytes) throws IOException {
        if (maxBytes <= 0 || maxBytes >= Integer.MAX_VALUE) {
            throw new IllegalArgumentException("maxBytes must be between 1 and " + (Integer.MAX_VALUE - 1));
        }
        long fileSize = this.size();
        if (fileSize > maxBytes) {
            throw new FileSizeLimitExceededException(fileSize, maxBytes);
        }
        if (!this.pathBacked()) {
            return Arrays.copyOf(this.content, this.content.length);
        }
        try (InputStream inputStream = this.openStream()) {
            byte[] bytes = inputStream.readNBytes((int)maxBytes + 1);
            if (bytes.length > maxBytes) {
                throw new FileSizeLimitExceededException(bytes.length, maxBytes);
            }
            return bytes;
        }
    }

    /** 文件超过渠道允许的内存读取上限。 */
    public static final class FileSizeLimitExceededException extends IOException {

        private final long actualBytes;
        private final long maxBytes;

        /**
         * 构造文件大小上限超过异常，保留错误定位所需的信息。
         *
         * @param actualBytes 实际字节数
         * @param maxBytes 允许的最大字节数
         */
        public FileSizeLimitExceededException(long actualBytes, long maxBytes) {
            super("file size " + actualBytes + " exceeds limit " + maxBytes);
            this.actualBytes = actualBytes;
            this.maxBytes = maxBytes;
        }

        /**
         * 计算或读取实际字节数。
         *
         * @return 实际字节数
         */
        public long actualBytes() {
            return this.actualBytes;
        }

        /**
         * 计算或读取允许的最大字节数。
         *
         * @return 允许的最大字节数
         */
        public long maxBytes() {
            return this.maxBytes;
        }
    }
}
