package com.nnm.bot.core.render.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nnm.bot.common.concurrent.BoundedTaskExecutor;
import com.nnm.bot.common.constant.ComputationErrorCode;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.core.config.ExecutorProperties;
import com.nnm.bot.core.messaging.exception.BotImageRenderException;
import com.nnm.bot.core.messaging.render.BotImageRenderer;
import com.nnm.bot.core.messaging.render.RenderInput;
import com.nnm.bot.core.messaging.render.RenderedCommandImage;
import com.nnm.bot.core.metrics.BotMetrics;
import com.nnm.bot.core.resource.constant.TemplateAssetConstants;
import com.nnm.bot.core.render.ImageService;
import com.nnm.bot.core.render.RenderEngine;
import com.nnm.bot.core.render.RenderOptions;
import com.nnm.bot.core.render.TemplateRenderer;
import com.nnm.bot.core.render.config.RenderProperties;
import com.nnm.bot.core.render.engine.PlaywrightEngine;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.stereotype.Service;

/** 协调模板变量序列化、模板处理、引擎渲染与输出限额。 */
@Slf4j
@Service
public class DefaultImageService implements ImageService, BotImageRenderer {
    /** 可选的本机运行指标。 */
    @Autowired(required = false)
    private MeterRegistry meterRegistry;

    private static final String MATERIAL_CARD = "<meta name=\"nnm-card-layout\" content=\"material-3\">";
    private static final String APPLE_CARD = "<meta name=\"nnm-card-layout\" content=\"apple\">";
    private static final String WORLD_STATE_CARD = "<meta name=\"nnm-card-layout\" content=\"worldstate\">";
    private static final String OROKIN_CARD = "<meta name=\"nnm-card-layout\" content=\"orokin\">";
    private static final int MATERIAL_VIEWPORT_WIDTH = 960;
    private static final Pattern TEMPLATE_ASSET_REFERENCE = Pattern.compile(
        "((?:\\b(?:src|href|poster)\\s*=|\\burl\\()\\s*(?:[\"']|&quot;|&apos;|&#(?:34|39);)?)"
            + "(" + TemplateAssetConstants.PUBLIC_ASSET_URI_PATTERN + ")(?=[\"'&\\s)>]|$)",
        Pattern.CASE_INSENSITIVE);
    /** 内置命令卡片共用 Chromium 的字库、素材缓存和长图重排。 */
    private final List<PlaywrightEngine> workers = new ArrayList<>();
    private LinkedBlockingDeque<PlaywrightEngine> idle;

    /** 将数据库中的 HTML 模板展开为最终文档。 */
    @Resource
    private TemplateRenderer templateRenderer;
    /** 按配置选出的具体图片渲染引擎。 */
    @Resource
    private RenderEngine renderEngine;
    /** 限制高成本渲染任务的并发与排队。 */
    @Resource(name = "imageTaskExecutor")
    private BoundedTaskExecutor taskExecutor;
    /** 输入和输出大小上限。 */
    @Resource
    private RenderProperties renderProperties;
    /** 与渲染执行器共享最大并发预算。 */
    @Resource
    private ExecutorProperties executorProperties;
    /** 在异步任务边界序列化并恢复模板变量。 */
    @Resource
    private ObjectMapper objectMapper;

    /** 使用已有后台执行器预热，不占用命令、截图或连接续租线程。 */
    @Resource(name = "adminTaskExecutor")
    private AsyncTaskExecutor background;

    /** 只在有备用工作实例时尝试一次。预热失败仍由首次正常渲染按需启动。 */
    @EventListener(ApplicationReadyEvent.class)
    void warmupBrowser() {
        if (!renderProperties.getPlaywright().isWarmup() || workers.size() < 2)
            return;
        try {
            background.execute(() -> {
                PlaywrightEngine worker = idle.pollFirst();
                if (worker == null)
                    return;
                try {
                    worker.warmup();
                } catch (RuntimeException failure) {
                    log.warn("浏览器预热失败，后续命令将按需启动", failure);
                } finally {
                    idle.addFirst(worker);
                }
            });
        } catch (TaskRejectedException busy) {
            log.debug("后台执行器繁忙，跳过浏览器预热");
        }
    }

    /** 仅为能并行执行的命令卡片分配浏览器工作实例。 */
    @PostConstruct
    void configureMaterialRenderer() {
        PlaywrightEngine materialRenderer = renderEngine instanceof PlaywrightEngine playwright ? playwright
            : new PlaywrightEngine(renderProperties.getPlaywright().getChromiumArgs());
        materialRenderer.configureMaterial(renderProperties.getPlaywright());
        materialRenderer.observe(meterRegistry);
        int capacity = executorProperties.getPlatform().getTask().renderWorkers(renderProperties);
        idle = new LinkedBlockingDeque<>(capacity);
        workers.add(materialRenderer);
        for (int index = 1; index < capacity; index++)
            workers.add(materialRenderer.newWorker());
        idle.addAll(workers);
        if (meterRegistry != null) {
            meterRegistry.gauge("nnm.render.workers", workers, List::size);
            meterRegistry.gauge("nnm.render.active", idle, queue -> capacity - queue.size());
        }
    }

    /** 释放由本服务创建的 Chromium。配置为渲染 Bean 的实例由 Spring 关闭。 */
    @PreDestroy
    void closeMaterialRenderer() {
        for (PlaywrightEngine worker : workers)
            if (worker != renderEngine)
                worker.close();
    }

    /** 优先复用刚释放的热浏览器，只有并发请求才会启动第二个进程。 */
    private RenderedCommandImage renderCard(String html, RenderOptions options) {
        long start = System.nanoTime();
        PlaywrightEngine worker;
        try {
            worker = idle.takeFirst();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new BotImageRenderException("等待渲染器时被中断", interrupted);
        }
        try {
            BotMetrics.duration(meterRegistry, "workerWait", System.nanoTime() - start);
            return worker.renderMaterialCard(html, options);
        } finally {
            idle.addFirst(worker);
        }
    }

    /**
     * 生成HTML。
     *
     * @param html HTML
     * @param data 数据
     * @return {@code generate}HTML
     */
    @Override
    public byte[] generateHtml(String html, Map<String, Object> data) {
        return this.generateHtml(html, data, RenderOptions.builder().build());
    }

    /**
     * 生成HTML。
     *
     * @param html HTML
     * @param data 数据
     * @param renderOptions 渲染选项
     * @return {@code generate}HTML
     */
    @Override
    public byte[] generateHtml(String html, Map<String, Object> data, RenderOptions renderOptions) {
        return generateImage(html, snapshot(data), renderOptions).content();
    }

    /**
     * 生成图像。
     *
     * @param html HTML
     * @param data 数据
     * @param options 选项
     * @return {@code Rendered}命令图像
     */
    private RenderedCommandImage generateImage(String html, RenderInput data, RenderOptions options) {
        Objects.requireNonNull(html, "html must not be null");
        Objects.requireNonNull(data, "data must not be null");
        Objects.requireNonNull(options, "options must not be null");
        int limit = renderProperties.getLimits().getMaxInputBytes();
        if (html.length() > limit || html.getBytes(StandardCharsets.UTF_8).length > limit) {
            throw new BusinessException(ComputationErrorCode.INPUT_TOO_LARGE);
        }
        if (options.getWidth() < 1 || options.getDpi() < 1 || options.getMaxImagePixels() < 1) {
            throw new IllegalArgumentException("Render width, dpi and pixel limit must be positive");
        }
        RenderOptions bounded = options.toBuilder()
            .maxImagePixels(Math.min(options.getMaxImagePixels(), renderProperties.getLimits().getMaxImagePixels()))
            .build();
        long submitted = System.nanoTime();
        return taskExecutor.execute(() -> {
            BotMetrics.duration(meterRegistry, "renderWait", System.nanoTime() - submitted);
            return renderSnapshot(html, data, bounded);
        });
    }

    /**
     * 在线程池任务内恢复变量并完成模板处理与图片转换。
     *
     * @param html 原始模板
     * @param variables 已限长的变量 JSON
     * @param options 已合并全局上限的渲染参数
     * @return 单张位图及资源加载结果
     */
    private RenderedCommandImage renderSnapshot(String html, RenderInput variables, RenderOptions options) {
        try {
            Map<String, Object> data = variables.read(objectMapper);
            String rendered = resolveTemplateAssetUris(this.templateRenderer.renderHtml(html, data));
            if (rendered.length() > renderProperties.getLimits().getMaxInputBytes()
                || rendered.getBytes(StandardCharsets.UTF_8).length > renderProperties.getLimits().getMaxInputBytes()) {
                throw new BusinessException(ComputationErrorCode.INPUT_TOO_LARGE);
            }
            RenderedCommandImage image = html.contains(MATERIAL_CARD) || html.contains(APPLE_CARD)
                || html.contains(WORLD_STATE_CARD) || html.contains(OROKIN_CARD)
                ? renderCard(rendered,
                    options.toBuilder().width(MATERIAL_VIEWPORT_WIDTH).build())
                : new RenderedCommandImage(renderEngine.renderHtmlToImage(rendered, options), true);
            if (image.content().length > renderProperties.getLimits().getMaxResultBytes())
                throw new BusinessException(ComputationErrorCode.RESULT_TOO_LARGE);
            return image;
        } catch (IOException exception) {
            throw new BotImageRenderException("解析渲染数据失败", exception);
        } catch (RuntimeException exception) {
            if (exception instanceof BusinessException business)
                throw business;
            if (exception instanceof BotImageRenderException renderException) {
                throw renderException;
            }
            throw new BotImageRenderException("数据库 HTML 模板处理或图片转换失败", exception);
        }
    }

    /** 展开图片属性和 CSS url 中的已发布素材 URI，其他模板路径使用原格式。 */
    private String resolveTemplateAssetUris(String html) {
        if (!html.contains(TemplateAssetConstants.PUBLIC_ASSET_PATH))
            return html;
        return TEMPLATE_ASSET_REFERENCE.matcher(html).replaceAll(match -> Matcher.quoteReplacement(
            match.group(1) + renderProperties.getTemplateAssetOrigin().resolve(match.group(2)).toASCIIString()));
    }

    /** 入队前一次性冻结参数，缓存命中和渲染路径执行相同的限额校验。 */
    @Override
    public RenderInput snapshot(Map<String, Object> data) {
        return RenderInput.capture(objectMapper, data, renderProperties.getLimits().getMaxInputBytes());
    }

    /**
     * 渲染HTML。
     *
     * @param html HTML
     * @param data 数据
     * @return {@code Rendered}命令图像
     */
    @Override
    public RenderedCommandImage renderHtml(String html, RenderInput data) {
        return generateImage(html, data, RenderOptions.builder().build());
    }
}
