package com.nnm.bot.core.jmcomic.storage;

import cn.hutool.core.util.StrUtil;
import com.nnm.bot.common.digest.Sha256;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.storage.ObjectStorage;
import com.nnm.bot.common.storage.ObjectStorageException;
import com.nnm.bot.core.jmcomic.config.JmComicProperties;
import com.nnm.bot.core.jmcomic.constant.JmComicErrorCode;
import com.nnm.bot.core.jmcomic.constant.JmComicFormat;
import com.nnm.bot.core.jmcomic.model.JmComicArtifactDTO;
import com.nnm.bot.core.jmcomic.model.JmComicDocument;
import com.nnm.bot.core.jmcomic.model.JmComicDownloadLinkVO;
import com.nnm.bot.core.jmcomic.model.JmComicDownloadTarget;
import io.github.rdt.exception.RdtErrorCode;
import io.github.rdt.exception.RdtLockException;
import io.github.rdt.exception.RdtRedisException;
import io.github.rdt.exception.RdtSerializationException;
import io.github.rdt.lock.DistributedLockManager;
import io.github.rdt.lock.LockKey;
import io.github.rdt.lock.LockOptions;
import io.github.rdt.lock.LockScope;
import io.github.rdt.state.SharedStateStore;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** 在集群内复用整部 ZIP 和单章 PDF 的成品，按交付方式提供下载地址或本地文件。 */
@Slf4j
@Component
public class JmComicArtifactCache {
    private static final String CLEANUP_PREFIX = "bot/jmcomic/";
    private static final String OBJECT_PREFIX = CLEANUP_PREFIX + "archive/";
    private static final String CACHE_PREFIX = "jmcomic-archive:v2:";
    /** 新版单章成品采用连续画布，旧版分离页面由原 TTL 自然回收。 */
    private static final String PDF_CACHE_PREFIX = "jmcomic-archive:v4:";
    private static final String GENERATE_LOCK = "generate-archive";
    /** 吸收对象写入、索引发布与签发之间的时间差。 */
    private static final Duration CLEANUP_GRACE = Duration.ofMinutes(5);
    /** 保存私有成品并签发下载地址。 */
    @Resource
    private ObjectStorage storage;
    /** 带 TTL 的成品索引。 */
    @Resource
    private SharedStateStore states;
    /** 同一目标的跨实例生成锁。 */
    @Resource
    private DistributedLockManager locks;
    /** 缓存保留期与成品大小约束。 */
    @Resource
    private JmComicProperties properties;

    private String configurationId;

    @PostConstruct
    void initialize() {
        // 账号和内容规则在各节点一致时才共享成品；对象键和日志不暴露上游账号。
        configurationId = Sha256.hex(StrUtil.format("{}|{}|{}|{}|{}|{}|{}|{}",
            StrUtil.trimToEmpty(properties.getUsername()), properties.getApiDomains(), properties.getMaxChapterPages(),
            properties.getMaxDownloadBytes(), properties.getMaxPdfBytes(), properties.getMaxImagePixels(),
            properties.getMaxImageWidth(), properties.getJpegQuality()));
    }

    /**
     * 复用对象存储中的整部 ZIP，每次请求重新签发限时链接。
     *
     * @param target 整部作品下载目标
     * @param traceId 命令关联标识
     * @param download 未命中时生成并上传 ZIP 的任务
     * @return 整部作品的限时地址
     * @throws BusinessException 下载失败、等待同一目标超时或对象无法交付
     */
    public JmComicDownloadLinkVO resolveAlbum(JmComicDownloadTarget target, String traceId,
        Supplier<JmComicArtifactDTO> download) {
        try {
            JmComicArtifactDTO artifact = resolve(target, traceId, cached -> storage.stat(cached.objectId())
                .filter(object -> object.size() == cached.size()).map(object -> cached), key -> {
                    JmComicArtifactDTO generated = download.get();
                    key.ifPresent(cacheKey -> index(cacheKey, generated, traceId));
                    return generated;
                });
            Duration validity = properties.getArtifactRetention();
            String fileName = "jm-" + target.albumId() + '-' + artifact.pageCount() + "p.zip";
            return new JmComicDownloadLinkVO(target.albumId(), artifact.pageCount(),
                storage.signDownload(artifact.objectId(), validity, fileName), validity);
        } catch (ObjectStorageException failure) {
            throw new BusinessException(JmComicErrorCode.ALBUM_LINK_UNAVAILABLE, failure);
        }
    }

    /**
     * 上传整部 ZIP。调用方可在上传完成后立即释放临时目录。
     *
     * @param document 已校验的整部 ZIP
     * @return 已上传的对象及成品元数据
     * @throws BusinessException 本地成品无法读取
     * @throws ObjectStorageException 对象上传失败
     */
    public JmComicArtifactDTO storeAlbum(JmComicDocument document) {
        try {
            return store(document);
        } catch (IOException failure) {
            throw new BusinessException(JmComicErrorCode.ALBUM_LINK_UNAVAILABLE, failure);
        }
    }

    /**
     * 复制缓存的单章 PDF 以直接发送，未命中时下载并尽力发布缓存。
     *
     * @param target 单章下载目标
     * @param workspace 当前调用拥有的临时目录
     * @param traceId 命令关联标识
     * @param download 未命中时生成 PDF 的任务
     * @return 可由本次命令独立清理的本地文件
     * @throws BusinessException 等待相同目标超时，或下载任务失败时传播
     */
    public JmComicDocument resolveChapter(JmComicDownloadTarget target, Path workspace, String traceId,
        Supplier<JmComicDocument> download) {
        return resolve(target, traceId, artifact -> restoreChapter(target, workspace, artifact, traceId), key -> {
            JmComicDocument document = download.get();
            key.ifPresent(cacheKey -> publishChapter(cacheKey, document, traceId));
            return document;
        });
    }

    private <T> T resolve(JmComicDownloadTarget target, String traceId,
        Function<JmComicArtifactDTO, Optional<T>> reader, Function<Optional<String>, T> generate) {
        if (!properties.isArtifactCacheEnabled())
            return generate.apply(Optional.empty());
        String prefix = target.format() == JmComicFormat.PDF ? PDF_CACHE_PREFIX : CACHE_PREFIX;
        String key = prefix + configurationId + ':' + target.artifactId() + ':' + target.format().extension();
        Optional<T> cached = read(key, target, traceId, reader);
        if (cached.isPresent())
            return cached.get();
        try (LockScope scope = locks.beginScope()) {
            LockOptions defaults = locks.defaultOptions();
            LockOptions options = new LockOptions(defaults.type(), properties.getDownloadWaitTimeout(), Duration.ZERO);
            try {
                scope.lock(LockKey.forOperation(JmComicArtifactCache.class, GENERATE_LOCK, key), options);
            } catch (RdtRedisException failure) {
                log.warn("JM 文件 集群缓存不可用，执行本节点下载 trace={}", traceId, failure);
                return generate.apply(Optional.empty());
            }
            return read(key, target, traceId, reader).orElseGet(() -> generate.apply(Optional.of(key)));
        } catch (RdtLockException failure) {
            if (failure.code() == RdtErrorCode.LOCK_TIMEOUT)
                throw new BusinessException(JmComicErrorCode.BUSY, failure);
            throw failure;
        }
    }

    /**
     * 回收无索引的已过期对象，供集群调度入口调用。
     *
     * @param now 当前绝对时刻
     */
    public void cleanup(Instant now) {
        // 缓存临近到期仍可签发新链接，对象至少覆盖最长索引寿命和最长链接寿命。
        Duration retention = JmComicProperties.MAX_ARTIFACT_RETENTION.multipliedBy(2).plus(CLEANUP_GRACE);
        storage.deleteExpired(CLEANUP_PREFIX, now.minus(retention));
    }

    private <T> Optional<T> read(String key, JmComicDownloadTarget target, String traceId,
        Function<JmComicArtifactDTO, Optional<T>> reader) {
        Optional<JmComicArtifactDTO> cached;
        try {
            cached = states.get(key, JmComicArtifactDTO.class);
        } catch (RdtRedisException | RdtSerializationException failure) {
            log.warn("JM 成品缓存索引读取失败 trace={}", traceId, failure);
            return Optional.empty();
        }
        return cached.filter(artifact -> isReusable(artifact, target.format())).flatMap(artifact -> {
            Optional<T> result = reader.apply(artifact);
            if (result.isPresent()) {
                log.info("JM 文件缓存命中 trace={} 页数={} 字节数={}", traceId, artifact.pageCount(), artifact.size());
            }
            return result;
        });
    }

    private boolean isReusable(JmComicArtifactDTO artifact, JmComicFormat format) {
        long maxBytes = format == JmComicFormat.PDF ? properties.getMaxPdfBytes() : properties.getMaxDownloadBytes();
        boolean chapterTooLong = format == JmComicFormat.PDF && artifact.pageCount() > properties.getMaxChapterPages();
        return artifact.size() > 0 && artifact.size() <= maxBytes && artifact.pageCount() > 0 && !chapterTooLong
            && StrUtil.startWith(artifact.objectId(), OBJECT_PREFIX);
    }

    private Optional<JmComicDocument> restoreChapter(JmComicDownloadTarget target, Path workspace,
        JmComicArtifactDTO artifact, String traceId) {
        if (StrUtil.isBlank(artifact.fileName())) {
            return Optional.empty();
        }
        try {
            Path directory = workspace.resolve("cached");
            Path path = directory.resolve(artifact.fileName()).normalize();
            if (!directory.equals(path.getParent()))
                return Optional.empty();
            Files.createDirectories(directory);
            try (InputStream input = storage.open(artifact.objectId());
                OutputStream output = Files.newOutputStream(path)) {
                copyArtifact(input, output, artifact.size());
            }
            return Optional.of(new JmComicDocument(target.albumId(), artifact.title(), artifact.pageCount(),
                target.format(), path, workspace));
        } catch (IOException | ObjectStorageException | InvalidPathException failure) {
            log.warn("JM 单章成品缓存读取失败，将重新生成 trace={}", traceId, failure);
            return Optional.empty();
        }
    }

    private void publishChapter(String key, JmComicDocument document, String traceId) {
        try {
            index(key, store(document), traceId);
        } catch (IOException | ObjectStorageException failure) {
            log.warn("JM 单章成品缓存写入失败，继续发送本地 PDF trace={}", traceId, failure);
        }
    }

    private JmComicArtifactDTO store(JmComicDocument document) throws IOException {
        Path file = document.path();
        String objectId = OBJECT_PREFIX + UUID.randomUUID() + "." + document.format().extension();
        long size = Files.size(file);
        try (InputStream input = Files.newInputStream(file)) {
            String storedId = storage.put(objectId, input, size, document.format().contentType());
            return new JmComicArtifactDTO(storedId, document.title(), file.getFileName().toString(),
                document.pageCount(), size);
        }
    }

    private void index(String key, JmComicArtifactDTO artifact, String traceId) {
        try {
            states.put(key, artifact, properties.getArtifactRetention());
        } catch (RdtRedisException | RdtSerializationException failure) {
            log.warn("JM 成品已上传，缓存索引写入失败 trace={}", traceId, failure);
        }
    }

    private void copyArtifact(InputStream input, OutputStream output, long size) throws IOException {
        byte[] buffer = new byte[32 * 1024];
        long remaining = size;
        while (remaining > 0) {
            int count = input.read(buffer, 0, (int)Math.min(remaining, buffer.length));
            if (count < 0)
                throw new IOException("JM 缓存文件 短于索引记录");
            output.write(buffer, 0, count);
            remaining -= count;
        }
        if (input.read() != -1)
            throw new IOException("JM 缓存文件 长于索引记录");
    }

}
