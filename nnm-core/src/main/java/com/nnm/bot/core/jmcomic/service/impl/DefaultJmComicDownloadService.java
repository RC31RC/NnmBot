package com.nnm.bot.core.jmcomic.service.impl;

import cn.hutool.core.util.StrUtil;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.core.jmcomic.client.JmComicCatalogClient;
import com.nnm.bot.core.jmcomic.client.JmComicClient;
import com.nnm.bot.core.jmcomic.client.JmComicFileDownloader;
import com.nnm.bot.core.jmcomic.client.JmComicFileDownloader.Budget;
import com.nnm.bot.core.jmcomic.config.JmComicProperties;
import com.nnm.bot.core.jmcomic.constant.JmComicErrorCode;
import com.nnm.bot.core.jmcomic.model.JmComicAlbumDTO;
import com.nnm.bot.core.jmcomic.model.JmComicDocument;
import com.nnm.bot.core.jmcomic.model.JmComicDownloadLinkVO;
import com.nnm.bot.core.jmcomic.model.JmComicDownloadTarget;
import com.nnm.bot.core.jmcomic.model.JmComicPageDTO;
import com.nnm.bot.core.jmcomic.model.JmComicPageFileDTO;
import com.nnm.bot.core.jmcomic.service.JmComicDownloadService;
import com.nnm.bot.core.jmcomic.storage.JmComicArtifactCache;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import okhttp3.HttpUrl;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.util.FileSystemUtils;

/** 在命令准备阶段执行专辑查询、章节并发下载、校验和成品发布。 */
@Slf4j
@Service
public class DefaultJmComicDownloadService implements JmComicDownloadService {
    private static final Pattern ID = Pattern.compile("[0-9]{1,12}");

    /** 允许切到单章阅读接口的整包故障。资源限制、队列拒绝和本地故障直接返回。 */
    private static final Set<Integer> READER_ELIGIBLE_ERRORS = Set.of(JmComicErrorCode.ARCHIVE_UNAVAILABLE.getCode(),
        JmComicErrorCode.ARCHIVE_ACCESS_DENIED.getCode(), JmComicErrorCode.ARCHIVE_HTTP_FAILED.getCode(),
        JmComicErrorCode.CHAPTER_DOWNLOAD_FAILED.getCode(), JmComicErrorCode.UPSTREAM_UNAVAILABLE.getCode(),
        JmComicErrorCode.ARCHIVE_INVALID.getCode(), JmComicErrorCode.AUTHENTICATION_REQUIRED.getCode());

    /** 本地下载、暂存及资源预算。 */
    @Resource
    private JmComicProperties jmComicProperties;
    /** 移动端签发各章文件地址。 */
    @Resource
    private JmComicClient jmComicClient;
    /** 提供经过校验的章节目录，支持网页读取。 */
    @Resource
    private JmComicCatalogClient jmComicCatalogClient;
    /** 目录展示补查章名，不影响整包下载所需的编号解析。 */
    @Resource
    private JmComicChapterDirectory jmComicChapterDirectory;
    /** 流式传输上游章节文件或单页图片。 */
    @Resource
    private JmComicFileDownloader jmComicFileDownloader;
    /** 全部章节就绪后按上游顺序校验和合成。 */
    @Resource
    private JmComicArchiveAssembler jmComicArchiveAssembler;
    /** 同作品同格式在集群内复用已校验成品。 */
    @Resource
    private JmComicArtifactCache jmComicArtifactCache;
    /** 各任务共享的章节下载线程池。 */
    @Resource(name = "jmDownloadExecutor")
    private ThreadPoolTaskExecutor threadPoolTaskExecutor;

    private Semaphore taskPermits;

    /** 初始化默认JM下载的运行状态与依赖资源。 */
    @PostConstruct
    void initialize() {
        taskPermits = new Semaphore(jmComicProperties.getMaxConcurrentTasks(), true);
    }

    /**
     * 查找作品。
     *
     * @param albumId 作品标识
     * @return JM作品
     */
    @Override
    public JmComicAlbumDTO findAlbum(String albumId) {
        return jmComicChapterDirectory.complete(jmComicCatalogClient.album(normalizeAlbumId(albumId)));
    }

    /**
     * 下载作品。
     *
     * @param albumId 作品标识
     * @param traceId 跟踪标识
     * @return JM下载链接
     */
    @Override
    public JmComicDownloadLinkVO downloadAlbum(String albumId, String traceId) {
        JmComicDownloadTarget jmComicDownloadTarget = new JmComicDownloadTarget(normalizeAlbumId(albumId), null);
        // 只有缓存未命中才分配下载许可和目录，ZIP 上传后立即清理本地文件。
        return jmComicArtifactCache.resolveAlbum(jmComicDownloadTarget, traceId,
            () -> prepareDownload(jmComicDownloadTarget, traceId, false, workspace -> {
                JmComicAlbumDTO album = jmComicCatalogClient.album(jmComicDownloadTarget.albumId());
                List<String> ids = album.chapterIds();
                JmComicDocument document = ids.size() == 1
                    ? downloadSingleChapter(jmComicDownloadTarget, album.title(), ids.getFirst(), workspace, traceId)
                    : downloadArchives(jmComicDownloadTarget, album.title(), ids, workspace, traceId,
                        new Budget(jmComicProperties.getMaxDownloadBytes()));
                return jmComicArtifactCache.storeAlbum(document);
            }));
    }

    /**
     * 下载章节。
     *
     * @param albumId 作品标识
     * @param chapterNumber 章节数值
     * @param traceId 跟踪标识
     * @return JM文档
     */
    @Override
    public JmComicDocument downloadChapter(String albumId, int chapterNumber, String traceId) {
        String id = normalizeAlbumId(albumId);
        BusinessAssert.isTrue(chapterNumber > 0, JmComicErrorCode.INVALID_CHAPTER_NUMBER);
        JmComicAlbumDTO album = jmComicCatalogClient.album(id);
        List<String> chapterIds = album.chapterIds();
        BusinessAssert.isTrue(chapterNumber <= chapterIds.size(), JmComicErrorCode.CHAPTER_NUMBER_OUT_OF_RANGE);
        String chapter = chapterIds.get(chapterNumber - 1);
        JmComicDownloadTarget target = new JmComicDownloadTarget(id, chapter);
        // 发送器接管单章 PDF 路径，等消息渠道发送完毕再清理。
        return prepareDownload(target, traceId, true,
            workspace -> jmComicArtifactCache.resolveChapter(target, workspace, traceId,
                () -> downloadSingleChapter(target, album.title(), chapter, workspace, traceId)));
    }

    /**
     * 准备下载。
     *
     * @param target 当前操作使用的JM下载目标
     * @param traceId 跟踪标识
     * @param retainOnSuccess 保留{@code On}成功
     * @param prepare {@code prepare}
     * @return T
     */
    private <T> T prepareDownload(JmComicDownloadTarget target, String traceId, boolean retainOnSuccess,
        Function<Path, T> prepare) {
        acquireTaskPermit();
        Path workspace = null;
        boolean retained = false;
        try {
            Path root = Files.createDirectories(jmComicProperties.getTemporaryDirectory().toAbsolutePath().normalize());
            workspace = Files.createTempDirectory(root, "album-" + target.albumId() + "-");
            T result = prepare.apply(workspace);
            retained = retainOnSuccess;
            return result;
        } catch (IOException failure) {
            throw new BusinessException(JmComicErrorCode.TEMP_WORKSPACE_FAILED, failure);
        } finally {
            taskPermits.release();
            if (!retained && workspace != null) {
                cleanup(workspace, traceId);
            }
        }
    }

    /** 单章 PDF 和仅含一章的 ZIP 可切换阅读接口。整包线程全部退出后才重新分配工作，避免池内互等。 */
    private JmComicDocument downloadSingleChapter(JmComicDownloadTarget target, String title, String chapter,
        Path workspace, String traceId) {
        Budget budget = new Budget(jmComicProperties.getMaxDownloadBytes());
        try {
            return downloadArchives(target, title, List.of(chapter), workspace, traceId, budget);
        } catch (BusinessException archiveFailure) {
            if (!READER_ELIGIBLE_ERRORS.contains(archiveFailure.getCode())) {
                throw archiveFailure;
            }
            log.info("JM 单章整包不可用，改用阅读页 trace={} 章节={} 错误码={}", traceId, chapter, archiveFailure.getCode());
            try {
                List<JmComicPageDTO> pages = jmComicClient.readerPages(chapter);
                JmComicPageFileDTO[] files = new JmComicPageFileDTO[pages.size()];
                runDownloads(pages.size(), index -> {
                    JmComicPageDTO page = pages.get(index);
                    Path path = workspace.resolve("reader-" + index + ".part");
                    try {
                        jmComicFileDownloader.downloadPage(page.url(), path, budget);
                        files[index] = new JmComicPageFileDTO(path, page.segments());
                    } catch (IOException failure) {
                        JmComicErrorCode error = JmComicErrorCode.PAGE_DOWNLOAD_FAILED;
                        throw new BusinessException(error, error.getMessage().formatted(chapter, index + 1), failure);
                    }
                });
                JmComicDocument document = jmComicArchiveAssembler.assembleReaderPages(target, title, chapter,
                    List.of(files), workspace);
                log.info("JM 阅读页合成完成 trace={} 章节={} 页数={}", traceId, chapter, pages.size());
                return document;
            } catch (RuntimeException pageFailure) {
                pageFailure.addSuppressed(archiveFailure);
                throw pageFailure;
            }
        }
    }

    /** 多章 ZIP 只进入整包流程，不逐章切换到阅读图片。 */
    private JmComicDocument downloadArchives(JmComicDownloadTarget target, String title, List<String> chapterIds,
        Path workspace, String traceId, Budget budget) {
        long started = System.nanoTime();
        Set<String> links = ConcurrentHashMap.newKeySet();
        Set<String> digests = ConcurrentHashMap.newKeySet();
        Path[] archives = new Path[chapterIds.size()];
        runDownloads(chapterIds.size(), index -> {
            String id = chapterIds.get(index);
            Path path = workspace.resolve("chapter-" + id + ".part");
            try {
                String digest = downloadChapterArchive(id, path, budget, links, traceId);
                requireDistinct(digests, digest, id);
                archives[index] = path;
            } catch (IOException failure) {
                log.warn("JM 章节文件传输失败 trace={} 章节={} 异常={}", traceId, id, failure.getClass().getSimpleName());
                JmComicErrorCode error = JmComicErrorCode.CHAPTER_DOWNLOAD_FAILED;
                throw new BusinessException(error, error.getMessage().formatted(id), failure);
            }
        });
        List<Path> files = List.of(archives);
        long downloaded = System.nanoTime();
        JmComicDocument document = jmComicArchiveAssembler.assemble(target, title, chapterIds, files, workspace);
        log.info("JM 文件就绪 trace={} 格式={} 章节数={} 原始页数={} 下载ms={} 组装ms={}", traceId, target.format(), files.size(),
            document.pageCount(), TimeUnit.NANOSECONDS.toMillis(downloaded - started),
            TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - downloaded));
        return document;
    }

    /** 目录和单页共用有界下载池。每个线程按索引领取任务，结果写回原位置，首个失败停止派发。 */
    private void runDownloads(int count, IntConsumer download) {
        AtomicInteger next = new AtomicInteger();
        AtomicReference<RuntimeException> firstFailure = new AtomicReference<>();
        List<CompletableFuture<Void>> tasks = new ArrayList<>();
        try {
            for (int slot = 0; slot < Math.min(count, jmComicProperties.getDownloadThreads()); slot++) {
                tasks.add(CompletableFuture.runAsync(() -> {
                    int index;
                    while (firstFailure.get() == null && (index = next.getAndIncrement()) < count) {
                        try {
                            download.accept(index);
                        } catch (RuntimeException failure) {
                            firstFailure.compareAndSet(null, failure);
                        }
                    }
                }, threadPoolTaskExecutor));
            }
        } catch (RejectedExecutionException failure) {
            firstFailure.compareAndSet(null, new BusinessException(JmComicErrorCode.BUSY, failure));
        }
        // 失败后停止领取后续章节，已领取的工作退出后才清理，避免后台线程继续写入被删除的目录。
        CompletableFuture.allOf(tasks.toArray(CompletableFuture[]::new)).join();
        if (firstFailure.get() != null) {
            throw firstFailure.get();
        }
    }

    /**
     * 校验必需的{@code Distinct}。
     *
     * @param observed {@code observed}
     * @param key 用于检索或存储的键
     * @param chapterId 章节标识
     */
    private void requireDistinct(Set<String> observed, String key, String chapterId) {
        if (!observed.add(key)) {
            JmComicErrorCode error = JmComicErrorCode.DUPLICATE_CHAPTER_ARCHIVE;
            throw new BusinessException(error, error.getMessage().formatted(chapterId));
        }
    }

    /**
     * 文件端拒绝时仅向原接口重新申请一次地址。相同地址不重复请求，新地址仍参与跨章查重。
     * 403 在写入文件前处理，所有成功响应沿用同一作品的字节预算。
     */
    private String downloadChapterArchive(String id, Path target, Budget budget, Set<String> links, String traceId)
        throws IOException {
        HttpUrl url = jmComicClient.archive(id);
        requireDistinct(links, url.toString(), id);
        try {
            return jmComicFileDownloader.downloadArchive(url, target, budget);
        } catch (BusinessException failure) {
            if (failure.getCode() != JmComicErrorCode.ARCHIVE_ACCESS_DENIED.getCode()) {
                throw failure;
            }
            log.info("JM 文件服务器返回 403，重新申请整包地址 trace={} 章节={}", traceId, id);
            HttpUrl refreshed = jmComicClient.archive(id);
            if (url.equals(refreshed)) {
                throw failure;
            }
            requireDistinct(links, refreshed.toString(), id);
            return jmComicFileDownloader.downloadArchive(refreshed, target, budget);
        }
    }

    /**
     * 规范化作品标识。
     *
     * @param albumId 作品标识
     * @return 对应的规范化作品标识
     */
    private String normalizeAlbumId(String albumId) {
        BusinessAssert.isTrue(jmComicProperties.isEnabled(), JmComicErrorCode.DISABLED);
        String id = StrUtil.trimToEmpty(albumId);
        BusinessAssert.isTrue(ID.matcher(id).matches(), JmComicErrorCode.INVALID_ALBUM_ID);
        return id.replaceFirst("^0+(?!$)", "");
    }

    /** 处理获取任务许可相关状态。 */
    private void acquireTaskPermit() {
        try {
            BusinessAssert.isTrue(
                taskPermits.tryAcquire(jmComicProperties.getDownloadWaitTimeout().toMillis(), TimeUnit.MILLISECONDS),
                JmComicErrorCode.BUSY);
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            throw new BusinessException(JmComicErrorCode.DOWNLOAD_QUEUE_INTERRUPTED, failure);
        }
    }

    /**
     * 处理清理相关状态。
     *
     * @param workspace 工作区
     * @param traceId 跟踪标识
     */
    private void cleanup(Path workspace, String traceId) {
        try {
            FileSystemUtils.deleteRecursively(workspace);
        } catch (IOException failure) {
            log.warn("JM 临时目录清理失败 trace={}", traceId, failure);
        }
    }
}
