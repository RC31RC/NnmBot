package com.nnm.bot.core.onebot.config;

import com.nnm.bot.core.onebot.constant.OneBotConstants.FileTransferMode;

import cn.hutool.core.util.ObjUtil;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.file.Path;
import java.time.Duration;

/**
 * OneBot 协议级配置。
 *
 * <p>
 * 实例的连接信息和启停状态由数据库管理，Properties 只保留协议级参数。
 * </p>
 */
@ConfigurationProperties(prefix = "nnm.bot.channels.onebot")
public class OneBotProperties {

    /** 登录探测超时。 */
    private Duration probeTimeout = Duration.ofSeconds(8);
    /** 单次 WebSocket 发送的超时预算。 */
    private Duration sendTimeLimit = Duration.ofSeconds(30);
    /** WebSocket 单帧允许的最大缓冲区，单位为字节。 */
    private int sendBufferSizeBytes = 16 * 1024 * 1024;
    /** 协议文件传输方式；AUTO 根据对端能力选择。 */
    private FileTransferMode fileTransferMode = FileTransferMode.AUTO;
    /** 临时文件暂存目录。 */
    private Path fileStagingDirectory = Path.of(System.getProperty("user.dir"), "data", "onebot-files");
    /** 分块文件传输的原始内容块大小，单位为字节。 */
    private int fileStreamChunkSizeBytes = 512 * 1024;
    /** 单次文件流允许的最大总字节数。 */
    private long fileStreamMaxBytes = 128L * 1024 * 1024;
    /** 暂存文件的保留时长。 */
    private Duration fileStreamRetention = Duration.ofMinutes(15);

    /**
     * 读取探测超时。
     *
     * @return 时长
     */
    public Duration getProbeTimeout() {
        return probeTimeout;
    }

    /**
     * 更新探测超时。
     *
     * @param probeTimeout 本次操作使用的探测超时
     */
    public void setProbeTimeout(Duration probeTimeout) {
        this.probeTimeout = probeTimeout;
    }

    /**
     * 读取发送时间上限。
     *
     * @return 时长
     */
    public Duration getSendTimeLimit() {
        return sendTimeLimit;
    }

    /**
     * 更新发送时间上限。
     *
     * @param sendTimeLimit 本次操作使用的发送时间上限
     */
    public void setSendTimeLimit(Duration sendTimeLimit) {
        this.sendTimeLimit = sendTimeLimit;
    }

    /**
     * 读取发送缓冲区大小字节。
     *
     * @return 发送缓冲区大小字节
     */
    public int getSendBufferSizeBytes() {
        return sendBufferSizeBytes;
    }

    /**
     * 设置 WebSocket 并发发送使用的缓冲区上限，单位为字节。
     *
     * @param sendBufferSizeBytes 发送缓冲区大小字节
     */
    public void setSendBufferSizeBytes(int sendBufferSizeBytes) {
        this.sendBufferSizeBytes = sendBufferSizeBytes;
    }

    /**
     * 读取文件传输模式。
     *
     * @return 文件传输模式
     */
    public FileTransferMode getFileTransferMode() {
        return fileTransferMode;
    }

    /**
     * 更新文件传输模式。
     *
     * @param fileTransferMode 文件传输模式
     */
    public void setFileTransferMode(FileTransferMode fileTransferMode) {
        this.fileTransferMode = fileTransferMode;
    }

    /**
     * 读取文件{@code Staging}目录。
     *
     * @return 路径
     */
    public Path getFileStagingDirectory() {
        return fileStagingDirectory;
    }

    /**
     * 更新文件{@code Staging}目录。
     *
     * @param fileStagingDirectory 文件{@code Staging}目录
     */
    public void setFileStagingDirectory(Path fileStagingDirectory) {
        this.fileStagingDirectory = fileStagingDirectory;
    }

    /**
     * 读取文件流分块大小字节。
     *
     * @return 文件流分块大小字节
     */
    public int getFileStreamChunkSizeBytes() {
        return fileStreamChunkSizeBytes;
    }

    /**
     * 更新文件流分块大小字节。
     *
     * @param fileStreamChunkSizeBytes 文件流分块大小字节
     */
    public void setFileStreamChunkSizeBytes(int fileStreamChunkSizeBytes) {
        this.fileStreamChunkSizeBytes = fileStreamChunkSizeBytes;
    }

    /**
     * 读取文件流允许的最大字节数。
     *
     * @return 文件流允许的最大字节数
     */
    public long getFileStreamMaxBytes() {
        return fileStreamMaxBytes;
    }

    /**
     * 更新文件流允许的最大字节数。
     *
     * @param fileStreamMaxBytes 文件流允许的最大字节数
     */
    public void setFileStreamMaxBytes(long fileStreamMaxBytes) {
        this.fileStreamMaxBytes = fileStreamMaxBytes;
    }

    /**
     * 读取文件流保留期。
     *
     * @return 时长
     */
    public Duration getFileStreamRetention() {
        return fileStreamRetention;
    }

    /**
     * 更新文件流保留期。
     *
     * @param fileStreamRetention 本次操作使用的文件流保留期
     */
    public void setFileStreamRetention(Duration fileStreamRetention) {
        this.fileStreamRetention = fileStreamRetention;
    }

    /**
     * 返回可传给协议客户端的发送超时毫秒数。
     *
     * @return 正整数毫秒
     * @throws IllegalArgumentException 超时为空、非正数或超出客户端范围
     */
    public int sendTimeLimitMillis() {
        if (ObjUtil.isNull(sendTimeLimit)) {
            throw new IllegalArgumentException("nnm.bot.channels.onebot.send-time-limit must not be null");
        }
        long millis = durationMillis(sendTimeLimit, "nnm.bot.channels.onebot.send-time-limit");
        if (millis <= 0L || millis > Integer.MAX_VALUE) {
            throw new IllegalArgumentException(
                "nnm.bot.channels.onebot.send-time-limit must be between 1ms and " + Integer.MAX_VALUE + "ms");
        }
        return (int)millis;
    }

    /**
     * 返回暂存文件保留时长的毫秒数。
     *
     * @return 正整数毫秒
     * @throws IllegalArgumentException 保留时长为空、非正数或溢出
     */
    public long fileStreamRetentionMillis() {
        if (ObjUtil.isNull(fileStreamRetention)) {
            throw new IllegalArgumentException("nnm.bot.channels.onebot.file-stream-retention must not be null");
        }
        long millis = durationMillis(fileStreamRetention, "nnm.bot.channels.onebot.file-stream-retention");
        if (millis <= 0L) {
            throw new IllegalArgumentException("nnm.bot.channels.onebot.file-stream-retention must be positive");
        }
        return millis;
    }

    /**
     * 在启动时校验协议限制及编码后帧大小。
     *
     * @throws IllegalArgumentException 参数非法或分块超出发送缓冲区预算
     */
    public void validateDefaults() {
        if (ObjUtil.isNull(probeTimeout) || probeTimeout.isZero() || probeTimeout.isNegative()) {
            throw new IllegalArgumentException("nnm.bot.channels.onebot.probe-timeout must be positive");
        }
        sendTimeLimitMillis();
        if (sendBufferSizeBytes <= 0) {
            throw new IllegalArgumentException("nnm.bot.channels.onebot.send-buffer-size-bytes must be positive");
        }
        if (ObjUtil.isNull(fileTransferMode)) {
            throw new IllegalArgumentException("nnm.bot.channels.onebot.file-transfer-mode must not be null");
        }
        if (ObjUtil.isNull(fileStagingDirectory)) {
            throw new IllegalArgumentException("nnm.bot.channels.onebot.file-staging-directory must not be null");
        }
        if (fileStreamChunkSizeBytes <= 0) {
            throw new IllegalArgumentException("nnm.bot.channels.onebot.file-stream-chunk-size-bytes must be positive");
        }
        long encodedChunkBytes = ((long)fileStreamChunkSizeBytes + 2L) / 3L * 4L;
        if (encodedChunkBytes + 64L * 1024L > sendBufferSizeBytes) {
            throw new IllegalArgumentException("nnm.bot.channels.onebot.file-stream-chunk-size-bytes exceeds "
                + "the configured WebSocket send buffer");
        }
        if (fileStreamMaxBytes <= 0L) {
            throw new IllegalArgumentException("nnm.bot.channels.onebot.file-stream-max-bytes must be positive");
        }
        fileStreamRetentionMillis();
    }

    /**
     * 计算或读取时长毫秒。
     *
     * @param duration 本次操作的持续时间
     * @param propertyName 属性名称
     * @return 时长毫秒
     */
    private static long durationMillis(Duration duration, String propertyName) {
        try {
            return duration.toMillis();
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException(propertyName + " is too large", exception);
        }
    }

}
