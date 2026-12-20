package com.nnm.bot.core.qqofficial.api;

import java.util.concurrent.atomic.AtomicBoolean;
import com.nnm.bot.core.messaging.model.BotFile;
import com.nnm.bot.core.metrics.BotMetrics;
import com.nnm.bot.core.qqofficial.config.QqMediaUploadProperties;
import com.nnm.bot.qqsdk.api.QqOfficialMediaUploader.FileMetadata;
import com.nnm.bot.qqsdk.api.dto.QqOfficialApiResponseDTO.FileUploadDTO;
import com.nnm.bot.qqsdk.constant.QqOfficialChatType;
import com.nnm.bot.qqsdk.constant.QqOfficialErrorCode;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import org.cache2k.Cache2kBuilder;
import org.cache2k.Cache;
import org.cache2k.expiry.ExpiryTimeValues;
import org.springframework.beans.factory.annotation.Autowired;

/** 在当前 JVM 内复用同账号、同目标会话成功上传的素材引用。 */
public final class QqOfficialMediaCache implements AutoCloseable {
    /** 可选的节点缓存与实际加载指标。 */
    @Autowired(required = false)
    private MeterRegistry meterRegistry;
    private final Cache<Key, FileUploadDTO> uploads;
    /** 弱键按不可变内存文件实例复用摘要，不延长附件生命周期，路径文件始终重读。 */
    private final Map<BotFile, FileMetadata> metadata = Collections.synchronizedMap(new WeakHashMap<>());

    /** 即使复用摘要也必须核验当前连接。耗时的校验与读流均在映射锁外执行。 */
    FileMetadata metadata(BotFile file, BooleanSupplier ownership, Supplier<FileMetadata> inspect) {
        FileMetadata cached = file.pathBacked() ? null : metadata.get(file);
        if (cached != null) {
            if (!ownership.getAsBoolean())
                throw new QqOfficialBusinessException(QqOfficialErrorCode.CONNECTION_LEASE_EXPIRED);
            BotMetrics.event(meterRegistry, "qqMedia.digestHit");
            return cached;
        }
        long started = System.nanoTime();
        try {
            FileMetadata computed = inspect.get();
            if (!file.pathBacked())
                metadata.put(file, computed);
            return computed;
        } finally {
            BotMetrics.duration(meterRegistry, "qqMediaInspect", System.nanoTime() - started);
        }
    }

    /** @param qqMediaUploadProperties 素材缓存的容量和最长保留时间 */
    public QqOfficialMediaCache(QqMediaUploadProperties qqMediaUploadProperties) {
        long maxAgeMs = qqMediaUploadProperties.maxCacheAge().toMillis();
        uploads = new Cache2kBuilder<Key, FileUploadDTO>() {}.entryCapacity(qqMediaUploadProperties.cacheCapacity())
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
        BotMetrics.event(meterRegistry, "qqMedia.request");
        long requested = System.nanoTime();
        AtomicBoolean loading = new AtomicBoolean();
        FileUploadDTO resolved = uploads.computeIfAbsent(key, ignored -> {
            loading.set(true);
            BotMetrics.event(meterRegistry, "qqMedia.load");
            long start = System.nanoTime();
            try {
                FileUploadDTO uploaded = upload.get();
                if (uploaded.ttl() == null || uploaded.ttl() < 0 || uploaded.ttl() == 1L)
                    BotMetrics.event(meterRegistry, "qqMedia.nonReusable");
                return uploaded;
            } catch (RuntimeException failure) {
                BotMetrics.event(meterRegistry, "qqMedia.failed");
                throw failure;
            } finally {
                BotMetrics.duration(meterRegistry, "qqMediaLoad", System.nanoTime() - start);
            }
        });
        // 包含同键并发等待后的复用。独立计时可区分等待首次上传和实际上传耗时。
        if (!loading.get()) {
            BotMetrics.event(meterRegistry, "qqMedia.reused");
            BotMetrics.duration(meterRegistry, "qqMediaReuse", System.nanoTime() - requested);
        }
        return resolved.fileInfo();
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
        metadata.clear();
        uploads.close();
    }

    /** QQ 素材不能跨机器人或会话复用，文件名也是平台文件卡片的一部分。 */
    public record Key(String apiBaseUrl, String appId, QqOfficialChatType chatType, String targetId, int fileType,
        String fileName, long bytes, String sha1) {
    }
}
