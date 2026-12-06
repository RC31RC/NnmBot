package com.nnm.bot.core.jmcomic.service.impl;

import cn.hutool.core.util.StrUtil;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.core.jmcomic.client.JmComicArchiveDownloader;
import com.nnm.bot.core.jmcomic.client.JmComicArchiveDownloader.Budget;
import com.nnm.bot.core.jmcomic.client.JmComicCatalogClient;
import com.nnm.bot.core.jmcomic.client.JmComicClient;
import com.nnm.bot.core.jmcomic.config.JmComicProperties;
import com.nnm.bot.core.jmcomic.constant.JmComicErrorCode;
import com.nnm.bot.core.jmcomic.model.JmComicAlbumDTO;
import com.nnm.bot.core.jmcomic.model.JmComicDocument;
import com.nnm.bot.core.jmcomic.model.JmComicDownloadLinkVO;
import com.nnm.bot.core.jmcomic.model.JmComicDownloadTarget;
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
    private JmComicChapterDirectory directory;
    /** 流式传输上游章节文件。 */
    @Resource
    private JmComicArchiveDownloader jmComicArchiveDownloader;
    /** 全部章节就绪后按上游顺序校验和合成。 */
    @Resource
    private JmComicArchiveAssembler assembler;
    /** 同作品同格式在集群内复用已校验成品。 */
    @Resource
    private JmComicArtifactCache artifacts;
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
        return directory.complete(jmComicCatalogClient.album(normalizeAlbumId(albumId)));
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
        return artifacts.resolveAlbum(jmComicDownloadTarget, traceId,
            () -> prepareDownload(jmComicDownloadTarget, traceId, false, workspace -> {
                JmComicAlbumDTO album = jmComicCatalogClient.album(jmComicDownloadTarget.albumId());
                return artifacts.storeAlbum(
                    downloadFromUpstream(jmComicDownloadTarget, album.title(), album.chapterIds(), workspace, traceId));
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
        return prepareDownload(target, traceId, true, workspace -> artifacts.resolveChapter(target, workspace, traceId,
            () -> downloadFromUpstream(target, album.title(), List.of(chapter), workspace, traceId)));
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

    /**
     * 下载来源{@code Upstream}。
     *
     * @param target 当前操作使用的JM下载目标
     * @param title 标题
     * @param chapterIds 章节标识集合
     * @param workspace 工作区
     * @param traceId 跟踪标识
     * @return JM文档
     */
    private JmComicDocument downloadFromUpstream(JmComicDownloadTarget target, String title, List<String> chapterIds,
        Path workspace, String traceId) {
        long started = System.nanoTime();
        List<Path> files = downloadChapters(chapterIds, workspace);
        long downloaded = System.nanoTime();
        JmComicDocument document = assembler.assemble(target, title, chapterIds, files, workspace);
        log.info("JM 文件就绪 trace={} 格式={} 章节数={} 原始页数={} 下载ms={} 组装ms={}", traceId, target.format(), files.size(),
            document.pageCount(), TimeUnit.NANOSECONDS.toMillis(downloaded - started),
            TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - downloaded));
        return document;
    }

    /**
     * 下载{@code Chapters}。
     *
     * @param ids 标识集合
     * @param workspace 工作区
     * @return 匹配到的路径列表
     */
    private List<Path> downloadChapters(List<String> ids, Path workspace) {
        Budget budget = new Budget(jmComicProperties.getMaxDownloadBytes());
        Set<String> links = ConcurrentHashMap.newKeySet();
        Set<String> digests = ConcurrentHashMap.newKeySet();
        AtomicInteger next = new AtomicInteger();
        AtomicReference<RuntimeException> firstFailure = new AtomicReference<>();
        Path[] files = new Path[ids.size()];
        List<CompletableFuture<Void>> tasks = new ArrayList<>();
        try {
            for (int slot = 0; slot < Math.min(ids.size(), jmComicProperties.getDownloadThreads()); slot++) {
                tasks.add(CompletableFuture.runAsync(() -> {
                    int index;
                    while (firstFailure.get() == null && (index = next.getAndIncrement()) < ids.size()) {
                        String id = ids.get(index);
                        Path target = workspace.resolve("chapter-" + id + ".part");
                        try {
                            HttpUrl url = jmComicClient.archive(id);
                            requireDistinct(links, url.toString(), id);
                            requireDistinct(digests, jmComicArchiveDownloader.download(url, target, budget), id);
                            files[index] = target;
                        } catch (IOException failure) {
                            firstFailure.compareAndSet(null, chapterFailure(id, failure));
                        } catch (RuntimeException failure) {
                            firstFailure.compareAndSet(null, describeChapterFailure(id, failure));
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
        return List.of(files);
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
     * 描述章节失败。
     *
     * @param id 当前业务对象的唯一标识
     * @param failure 触发本次处理的异常或失败原因
     * @return 运行时异常
     */
    private RuntimeException describeChapterFailure(String id, RuntimeException failure) {
        if (failure instanceof BusinessException business
            && business.getCode() == JmComicErrorCode.ARCHIVE_UNAVAILABLE.getCode()) {
            return chapterFailure(id, business);
        }
        return failure;
    }

    /**
     * 返回章节失败。
     *
     * @param id 当前业务对象的唯一标识
     * @param cause 提供底层诊断的原始异常
     * @return 业务异常
     */
    private BusinessException chapterFailure(String id, Exception cause) {
        JmComicErrorCode error = JmComicErrorCode.CHAPTER_DOWNLOAD_FAILED;
        return new BusinessException(error, error.getMessage().formatted(id), cause);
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
