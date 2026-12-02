package com.nnm.bot.core.jmcomic.service.impl;

import cn.hutool.core.util.StrUtil;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.core.jmcomic.client.JmComicCatalogClient;
import com.nnm.bot.core.jmcomic.config.JmComicProperties;
import com.nnm.bot.core.jmcomic.model.JmComicAlbumDTO;
import com.nnm.bot.core.jmcomic.model.JmComicAlbumDTO.ChapterDTO;
import com.nnm.bot.core.jmcomic.model.JmComicChapterDTO;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.extern.slf4j.Slf4j;
import org.cache2k.Cache;
import org.cache2k.Cache2kBuilder;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

/** 为目录补齐缺失的章名，保留来自作品接口的章节身份和阅读顺序。 */
@Slf4j
@Component
class JmComicChapterDirectory {
    /** 章节详情只读查询。 */
    @Resource
    private JmComicCatalogClient catalog;
    /** 与章节下载共享上游并发预算及有界队列。 */
    @Resource(name = "jmDownloadExecutor")
    private ThreadPoolTaskExecutor executor;
    /** 补查和缓存的资源限制。 */
    @Resource
    private JmComicProperties properties;

    private Cache<String, JmComicChapterDTO> metadata;

    @PostConstruct
    void initialize() {
        metadata = Cache2kBuilder.of(String.class, JmComicChapterDTO.class)
            .name("nnm-jm-chapter-metadata-" + UUID.randomUUID()).entryCapacity(properties.getChapterMetadataCapacity())
            .expireAfterWrite(properties.getChapterMetadataRetention()).build();
    }

    @PreDestroy
    void close() {
        metadata.close();
    }

    JmComicAlbumDTO complete(JmComicAlbumDTO album) {
        List<String> missing = album.chapters().stream().filter(chapter -> StrUtil.isBlank(chapter.title()))
            .map(ChapterDTO::id).filter(id -> !metadata.containsKey(id)).toList();
        if (!missing.isEmpty()) {
            loadMissing(missing);
        }
        List<ChapterDTO> chapters = album.chapters().stream().map(chapter -> withTitle(album.id(), chapter)).toList();
        return new JmComicAlbumDTO(album.id(), album.title(), chapters);
    }

    private void loadMissing(List<String> missing) {
        long timeout = properties.getRequestTimeout().toNanos();
        long started = System.nanoTime();
        AtomicInteger next = new AtomicInteger();
        List<CompletableFuture<Void>> workers = new ArrayList<>();
        try {
            for (int slot = 0; slot < Math.min(missing.size(), properties.getDownloadThreads()); slot++) {
                workers.add(CompletableFuture.runAsync(() -> {
                    int index;
                    while (System.nanoTime() - started < timeout && (index = next.getAndIncrement()) < missing.size()) {
                        loadTitle(missing.get(index));
                    }
                }, executor));
            }
        } catch (RejectedExecutionException failure) {
            log.debug("JM 章节名称补查队列繁忙，使用已知的名称");
        }
        // 目录只等待一个元数据超时周期。已发出的查询仍可完成并填充缓存。
        CompletableFuture.allOf(workers.toArray(CompletableFuture[]::new))
            .completeOnTimeout(null, Math.max(0, timeout - (System.nanoTime() - started)), TimeUnit.NANOSECONDS).join();
    }

    private void loadTitle(String chapterId) {
        try {
            metadata.computeIfAbsent(chapterId, catalog::chapter);
        } catch (BusinessException failure) {
            log.debug("JM 章节名称补查失败 chapterId={} code={}", chapterId, failure.getCode());
        }
    }

    private ChapterDTO withTitle(String albumId, ChapterDTO chapter) {
        if (StrUtil.isNotBlank(chapter.title())) {
            return chapter;
        }
        JmComicChapterDTO detail = metadata.peek(chapter.id());
        return detail != null && albumId.equals(detail.albumId()) && StrUtil.isNotBlank(detail.title())
            ? new ChapterDTO(chapter.id(), detail.title(), chapter.order()) : chapter;
    }
}
