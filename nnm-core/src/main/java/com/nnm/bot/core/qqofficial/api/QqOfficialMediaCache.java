package com.nnm.bot.core.qqofficial.api;

import com.nnm.bot.qqsdk.api.dto.QqOfficialApiResponseDTO.FileUploadDTO;
import com.nnm.bot.core.qqofficial.config.QqMediaUploadProperties;
import com.nnm.bot.qqsdk.constant.QqOfficialChatType;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.cache2k.Cache;
import org.cache2k.Cache2kBuilder;
import org.cache2k.expiry.ExpiryTimeValues;

/** 在当前 JVM 内复用同账号、同目标会话成功上传的素材引用。 */
public final class QqOfficialMediaCache implements AutoCloseable {
    private final Cache<Key, FileUploadDTO> uploads;

    /** @param properties 素材缓存的容量和最长保留时间 */
    public QqOfficialMediaCache(QqMediaUploadProperties properties) {
        long maxAgeMs = properties.maxCacheAge().toMillis();
        uploads = new Cache2kBuilder<Key, FileUploadDTO>() {}.entryCapacity(properties.cacheCapacity())
            .strictEviction(true).sharpExpiry(true)
            .expiryPolicy((key, value, started, previous) -> expiry(value, started, maxAgeMs)).build();
    }

    /**
     * 复用同一素材的上传结果，并将并发未命中合并为一次上传。
     *
     * @param key 接收账号、会话与实际文件身份
     * @param upload 尚未上传时执行的操作；异常直接传播
     * @return 当前会话可用的 QQ 素材引用
     */
    public String fileInfo(Key key, Supplier<FileUploadDTO> upload) {
        return uploads.computeIfAbsent(key, ignored -> upload.get()).fileInfo();
    }

    /**
     * 计算或读取过期时间。
     *
     * @param fileUpload 文件上传
     * @param started 开始时刻
     * @param maxAgeMs 最长有效期毫秒
     * @return 过期时间
     */
    private static long expiry(FileUploadDTO fileUpload, long started, long maxAgeMs) {
        Long ttl = fileUpload.ttl();
        if (ttl == null || ttl < 0)
            return ExpiryTimeValues.NOW;
        // 以上传开始时间计时，给平台侧生效时点和最终消息发送留出余量。
        long platformAge = ttl == 0 ? maxAgeMs : TimeUnit.SECONDS.toMillis(ttl - 1);
        return started + Math.min(maxAgeMs, platformAge);
    }

    /** 释放QQ 官方媒体缓存持有的资源。 */
    @Override
    public void close() {
        uploads.close();
    }

    /** QQ 素材不能跨机器人或会话复用，文件名也是平台文件卡片的一部分。 */
    public record Key(String apiBaseUrl, String appId, QqOfficialChatType chatType, String targetId, int fileType,
        String fileName, long bytes, String sha1) {
    }
}
