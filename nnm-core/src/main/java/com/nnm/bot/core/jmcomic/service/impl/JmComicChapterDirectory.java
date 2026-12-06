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
    private JmComicCatalogClient jmComicCatalogClient;
    /** 与章节下载共享上游并发预算及有界队列。 */
    @Resource(name = "jmDownloadExecutor")
    private ThreadPoolTaskExecutor threadPoolTaskExecutor;
    /** 补查和缓存的资源限制。 */
    @Resource
    private JmComicProperties jmComicProperties;

    private Cache<String, JmComicChapterDTO> metadata;

    /** 初始化JM章节目录使用的本地缓存与失效策略。 */
    @PostConstruct
    void initialize() {
        metadata = Cache2kBuilder.of(String.class, JmComicChapterDTO.class)
            .name("nnm-jm-chapter-metadata-" + UUID.randomUUID())
            .entryCapacity(jmComicProperties.getChapterMetadataCapacity())
            .expireAfterWrite(jmComicProperties.getChapterMetadataRetention()).build();
    }

    /** 释放JM章节目录持有的资源。 */
    @PreDestroy
    void close() {
        metadata.close();
    }

    /**
     * 返回完成。
     *
     * @param album 作品
     * @return JM作品
     */
    JmComicAlbumDTO complete(JmComicAlbumDTO album) {
        List<String> missing = album.chapters().stream().filter(chapter -> StrUtil.isBlank(chapter.title()))
            .map(ChapterDTO::id).filter(id -> !metadata.containsKey(id)).toList();
        if (!missing.isEmpty()) {
            loadMissing(missing);
        }
        List<ChapterDTO> chapters = album.chapters().stream().map(chapter -> withTitle(album.id(), chapter)).toList();
        return new JmComicAlbumDTO(album.id(), album.title(), chapters);
    }

    /**
     * 加载{@code Missing}。
     *
     * @param missing {@code missing}
     */
    private void loadMissing(List<String> missing) {
        long timeout = jmComicProperties.getRequestTimeout().toNanos();
        long started = System.nanoTime();
        AtomicInteger next = new AtomicInteger();
        List<CompletableFuture<Void>> workers = new ArrayList<>();
        try {
            for (int slot = 0; slot < Math.min(missing.size(), jmComicProperties.getDownloadThreads()); slot++) {
                workers.add(CompletableFuture.runAsync(() -> {
                    int index;
                    while (System.nanoTime() - started < timeout && (index = next.getAndIncrement()) < missing.size()) {
                        loadTitle(missing.get(index));
                    }
                }, threadPoolTaskExecutor));
            }
        } catch (RejectedExecutionException failure) {
            log.debug("JM 章节名称补查队列繁忙，使用已知的名称");
        }
        // 目录只等待一个元数据超时周期。已发出的查询仍可完成并填充缓存。
        CompletableFuture.allOf(workers.toArray(CompletableFuture[]::new))
            .completeOnTimeout(null, Math.max(0, timeout - (System.nanoTime() - started)), TimeUnit.NANOSECONDS).join();
    }

    /**
     * 加载标题。
     *
     * @param chapterId 章节标识
     */
    private void loadTitle(String chapterId) {
        try {
            metadata.computeIfAbsent(chapterId, jmComicCatalogClient::chapter);
        } catch (BusinessException failure) {
            log.debug("JM 章节名称补查失败 chapterId={} code={}", chapterId, failure.getCode());
        }
    }

    /**
     * 返回包含指定标题的JM章节目录。
     *
     * @param albumId 作品标识
     * @param chapter 章节
     * @return 章节
     */
    private ChapterDTO withTitle(String albumId, ChapterDTO chapter) {
        if (StrUtil.isNotBlank(chapter.title())) {
            return chapter;
        }
        JmComicChapterDTO detail = metadata.peek(chapter.id());
        return detail != null && albumId.equals(detail.albumId()) && StrUtil.isNotBlank(detail.title())
            ? new ChapterDTO(chapter.id(), detail.title(), chapter.order()) : chapter;
    }
}
