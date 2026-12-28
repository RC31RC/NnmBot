package com.nnm.bot.core.render.engine;

import com.google.gson.JsonObject;
import com.microsoft.playwright.CDPSession;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.options.ScreenshotType;
import com.microsoft.playwright.options.WaitUntilState;
import com.nnm.bot.common.constant.ComputationErrorCode;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.core.messaging.exception.BotImageRenderException;
import com.nnm.bot.core.messaging.render.RenderedCommandImage;
import com.nnm.bot.core.resource.constant.TemplateAssetConstants;
import com.nnm.bot.core.resource.PlaywrightDriver;
import com.nnm.bot.core.render.RenderEngine;
import com.nnm.bot.core.render.RenderOptions;
import com.nnm.bot.core.render.config.RenderProperties;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import com.nnm.bot.core.metrics.BotMetrics;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;

/** 使用同一个无头 Chromium，每次渲染创建并关闭独立浏览器上下文。 */
@Slf4j
public class PlaywrightEngine implements RenderEngine, AutoCloseable {
    private static final String PLAYWRIGHT_CLASS = "com.microsoft.playwright.Playwright";
    private static final double MATERIAL_DPR = 2;
    /** 像素密度按百分之一为一档向下取整。 */
    private static final int DENSITY_STEPS_PER_UNIT = 100;
    /** Chromium 单次位图截图的边长上限。 */
    private static final int MAX_BITMAP_EDGE = 16_000;
    private static final int MATERIAL_VIEWPORT_HEIGHT = 96;
    /** 模板声明的首选宽度不能过窄，避免长文本在极小视口中产生超高页面。 */
    private static final int MIN_CARD_VIEWPORT_WIDTH = 320;
    /** 常规自适应排版在这里停止，避免为少量换行缩小预览。 */
    private static final int MAX_ADAPTIVE_VIEWPORT_WIDTH = 1600;
    /** 密集卡片最后一次重排的 CSS 宽度，实际截图仍受像素数、边长和高宽比限制。 */
    private static final int DENSE_VIEWPORT_WIDTH = 2000;
    /** 每次给重排留出足够的横向空间，避免反复测量只相差几个像素的布局。 */
    private static final int MIN_VIEWPORT_GROWTH = 128;
    /** 每个浏览器实例只允许一个线程调用 Playwright。 */
    private final ReentrantLock browserLock = new ReentrantLock(true);
    private final List<String> chromiumArgs;
    private Duration assetTimeout;
    private Duration templateArtTimeout;
    private MaterialImageCache assets;
    private MeterRegistry metrics;

    /** 在接收任务前绑定运行指标。 */
    public void observe(MeterRegistry meterRegistry) {
        metrics = meterRegistry;
    }

    /** 隔离浏览器驱动及页面，只共享有字节上限的公共图片缓存。 */
    public PlaywrightEngine newWorker() {
        PlaywrightEngine worker = new PlaywrightEngine(chromiumArgs);
        worker.assetTimeout = assetTimeout;
        worker.templateArtTimeout = templateArtTimeout;
        worker.assets = assets;
        worker.metrics = metrics;
        return worker;
    }

    private Playwright playwright;
    private Browser browser;
    /** 与浏览器生命周期共用锁，避免已排队的预热任务在销毁后重启进程。 */
    private boolean closed;

    /** 只启动驱动，不创建页面或请求外部素材。已有渲染任务时直接跳过。 */
    public void warmup() {
        if (!browserLock.tryLock())
            return;
        try {
            if (!closed)
                browser();
        } finally {
            browserLock.unlock();
        }
    }

    /**
     * 构造浏览器引擎供渲染 SPI 使用。
     *
     * @param chromiumArgs Chromium 启动参数
     */
    public PlaywrightEngine(List<String> chromiumArgs) {
        this.chromiumArgs = List.copyOf(chromiumArgs);
        configureMaterial(new RenderProperties.Playwright());
    }

    /**
     * 初始化 Material 素材预算。由图片服务在接收渲染任务前调用。
     *
     * @param settings 当前应用的素材加载和缓存配置
     */
    public void configureMaterial(RenderProperties.Playwright settings) {
        assetTimeout = settings.getAssetTimeout();
        templateArtTimeout = settings.getTemplateArtTimeout();
        assets = new MaterialImageCache(settings);
    }

    /**
     * 渲染HTML到图像。
     *
     * @param html HTML
     * @return 渲染HTML到图像
     */
    @Override
    public byte[] renderHtmlToImage(String html) {
        return renderHtmlToImage(html, RenderOptions.builder().build());
    }

    /**
     * 渲染HTML到图像。
     *
     * @param html HTML
     * @param renderOptions 渲染选项
     * @return 渲染HTML到图像
     */
    @Override
    public byte[] renderHtmlToImage(String html, RenderOptions renderOptions) {
        return render(html, renderOptions, false).content();
    }

    /**
     * 等待素材解码并渲染一张 Material 命令图，内容较多时先扩宽重排，再按资源上限计算像素密度。
     *
     * @param html 已展开的静态 HTML
     * @param options 视口与位图预算
     * @return 单张 PNG 及素材加载状态
     */
    public RenderedCommandImage renderMaterialCard(String html, RenderOptions options) {
        return render(html, options, true);
    }

    /**
     * 返回渲染。
     *
     * @param html HTML
     * @param options 选项
     * @param material 材料
     * @return {@code Rendered}命令图像
     */
    private RenderedCommandImage render(String html, RenderOptions options, boolean material) {
        try {
            browserLock.lockInterruptibly();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new BotImageRenderException("等待 Chromium 渲染时被中断", interrupted);
        }
        long started = System.nanoTime();
        double preferredDensity = material ? MATERIAL_DPR : 1;
        int viewportWidth = options.getWidth();
        int viewportHeight = material ? MATERIAL_VIEWPORT_HEIGHT : 800;
        try (BrowserContext browserContext = browser().newContext(new Browser.NewContextOptions()
            .setViewportSize(viewportWidth, viewportHeight).setDeviceScaleFactor(preferredDensity))) {
            Page page = browserContext.newPage();
            page.setDefaultTimeout(8000);
            Map<?, ?> readiness;
            long loading;
            // 回源等待只覆盖页面加载，不占用后续排版、截图及编码阶段。
            try (MaterialImageCache.PageAssets pageAssets = material ? assets.attach(page, metrics, html) : null) {
                if (material)
                    BundledCardFont.route(page);
                page.setContent(material ? BundledCardFont.inject(html) : html,
                    new Page.SetContentOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED));
                loading = System.nanoTime();
                readiness = awaitAssets(page);
                if (pageAssets != null)
                    pageAssets.remember((List<?>)readiness.get("loaded"));
            }
            BotMetrics.duration(metrics, "asset.decode", ((Number)readiness.get("decodeMicros")).longValue() * 1000L);
            int missing = ((Number)readiness.get("missing")).intValue();
            boolean complete = missing == 0 && Boolean.TRUE.equals(readiness.get("fontsReady"));
            long shooting = System.nanoTime();
            DocumentSize documentSize = measureDocument(page);
            // 模板按渲染结果声明首选宽度。只在宽度变化时重排，样式和内容始终来自当前模板。
            int preferredWidth = documentSize.preferredWidth();
            if (material && preferredWidth >= MIN_CARD_VIEWPORT_WIDTH && preferredWidth <= MAX_ADAPTIVE_VIEWPORT_WIDTH
                && preferredWidth != viewportWidth) {
                viewportWidth = preferredWidth;
                page.setViewportSize(viewportWidth, viewportHeight);
                documentSize = measureDocument(page);
            }
            if (material && RenderedCommandImage.needsCompactLayout(documentSize.width(), documentSize.height())) {
                page.evaluate("() => document.documentElement.dataset.nnmLayout = 'wide'");
                documentSize = measureDocument(page);
                while (viewportWidth < MAX_ADAPTIVE_VIEWPORT_WIDTH
                    && RenderedCommandImage.needsCompactLayout(documentSize.width(), documentSize.height())) {
                    int balancedWidth =
                        RenderedCommandImage.estimatedLayoutWidth(documentSize.width(), documentSize.height());
                    viewportWidth = Math.min(MAX_ADAPTIVE_VIEWPORT_WIDTH,
                        Math.max(viewportWidth + MIN_VIEWPORT_GROWTH, balancedWidth));
                    page.setViewportSize(viewportWidth, viewportHeight);
                    documentSize = measureDocument(page);
                }
                if (RenderedCommandImage.needsCompactLayout(documentSize.width(), documentSize.height())) {
                    page.evaluate("() => document.documentElement.dataset.nnmLayout = 'compact'");
                    documentSize = measureDocument(page);
                }
                // 紧凑排版已落入可发送范围就保留字号，只在超过硬上限时再扩宽一次。
                if (viewportWidth < DENSE_VIEWPORT_WIDTH
                    && RenderedCommandImage.exceedsReplyAspectRatio(documentSize.width(), documentSize.height())) {
                    page.setViewportSize(DENSE_VIEWPORT_WIDTH, viewportHeight);
                    documentSize = measureDocument(page);
                }
                if (RenderedCommandImage.exceedsReplyAspectRatio(documentSize.width(), documentSize.height())) {
                    log.warn("命令图片紧凑排版后仍超出高宽比限制 width={} height={}", documentSize.width(), documentSize.height());
                    throw new BusinessException(ComputationErrorCode.RESULT_TOO_LARGE);
                }
            }
            double density = rasterDensity(documentSize, options, preferredDensity, material);
            long capture = System.nanoTime();
            byte[] png = density < preferredDensity
                ? captureAtReducedDensity(page, documentSize, density / preferredDensity) : screenshot(page);
            RenderedCommandImage result = new RenderedCommandImage(png, complete);
            long captured = System.nanoTime();
            BotMetrics.duration(metrics, "layout", capture - shooting);
            BotMetrics.duration(metrics, "capture", captured - capture);
            BotMetrics.duration(metrics, "screenshot", captured - shooting);
            BotMetrics.duration(metrics, "browser", loading - started);
            BotMetrics.duration(metrics, "assets", shooting - loading);
            if (!complete)
                BotMetrics.event(metrics, "asset.incomplete");
            log.info("命令图片渲染 初始化ms={} 素材ms={} 截图ms={} 缺失素材={} DPR={}", ms(loading - started), ms(shooting - loading),
                ms(System.nanoTime() - shooting), missing, density);
            if (!complete)
                log.warn("模板素材未全部就绪 缺失图片={} 其中超时={} 字体就绪={}", missing, readiness.get("timedOut"),
                    readiness.get("fontsReady"));
            return result;
        } catch (LinkageError failure) {
            throw new BotImageRenderException("无法加载 Playwright 渲染依赖", failure);
        } finally {
            browserLock.unlock();
        }
    }

    /**
     * 提供当前渲染引擎使用的 Chromium 浏览器。
     *
     * @return 浏览器
     */
    private Browser browser() {
        if (browser != null && browser.isConnected())
            return browser;
        closeBrowser();
        playwright = PlaywrightDriver.open();
        // 截图使用预装完整 Chromium 的无头模式。
        browser = playwright.chromium()
            .launch(new BrowserType.LaunchOptions().setChannel("chromium").setHeadless(true).setArgs(chromiumArgs));
        return browser;
    }

    /**
     * 主动加载整张图片的素材，同时等待解码。完成的素材保留，失败或超时后才降级。
     *
     * @param page 页面
     * @return 可缓存的地址、图片缺失和超时数量及字体状态
     */
    private Map<?, ?> awaitAssets(Page page) {
        return (Map<?, ?>)page.evaluate(
            """
                async ([timeout, artTimeout, assetPath, assetPattern]) => {
                  const images = Array.from(document.images);
                  const templateArt = new Set(images.filter(image => image.closest('[data-nnm-template-art]')));
                  // CSS 刊载的主题素材也使用短等待预算，和正文图片并行解码。
                  const managedPath = new RegExp('^' + assetPattern + '$');
                  const imageSources = new Set(images.map(image => image.src));
                  for (const element of document.querySelectorAll('style, [style]')) {
                    const css = element.getAttribute('style') ?? element.textContent;
                    if (!css.includes(assetPath)) continue;
                    for (const [, source] of css.matchAll(/\\burl\\(\\s*["']?(https?:[^\\s"'()]+)["']?\\s*\\)/gi)) {
                      const url = URL.parse(source);
                      if (!url || !managedPath.test(url.pathname) || imageSources.has(url.href)) continue;
                      const image = new Image();
                      image.src = url.href;
                      templateArt.add(image);
                      imageSources.add(url.href);
                    }
                  }
                  const loaded = new Set();
                  const decoded = new Set();
                  let settledContent = 0;
                  // 图片并行就绪，只记录单页最长的加载完成到 decode 就绪等待，避免重复累加下载时间。
                  let decodeMicros = 0;
                  let fontsReady = false;
                  const waitAtMost = (tasks, duration) => {
                    let timer;
                    const deadline = new Promise(resolve => { timer = setTimeout(resolve, duration); });
                    return Promise.race([Promise.all(tasks), deadline]).finally(() => clearTimeout(timer));
                  };
                  const fonts = document.fonts.ready.then(() => { fontsReady = [...document.fonts].every(face => face.status !== 'error'); });
                  const decode = async image => {
                    image.loading = 'eager';
                    let loadedAt = image.complete ? performance.now() : null;
                    image.addEventListener('load', () => { loadedAt = performance.now(); }, {once: true});
                    try {
                      try {
                        await image.decode();
                      } catch (error) {
                        // 仅首选图失败时按需加载原图，两次解码共享正文的等待上限。
                        const original = image.getAttribute('data-nnm-original-src');
                        if (!original || !original.startsWith('https://') || original === image.src) throw error;
                        loadedAt = null;
                        image.src = original;
                        await image.decode();
                      }
                      if (image.naturalWidth > 0) {
                        if (loadedAt !== null)
                          decodeMicros = Math.max(decodeMicros, Math.round((performance.now() - loadedAt) * 1000));
                        decoded.add(image);
                        loaded.add(image.currentSrc);
                      }
                    } catch {
                      // 该资源已明确失败，其他资源继续等待解码。
                    } finally {
                      if (!templateArt.has(image)) settledContent++;
                    }
                  };
                  const contentImages = images.filter(image => !templateArt.has(image));
                  await Promise.all([
                    waitAtMost([fonts, ...contentImages.map(decode)], timeout),
                    waitAtMost([...templateArt].map(decode), Math.min(timeout, artTimeout))
                  ]);
                  for (const image of images) {
                    if (decoded.has(image)) continue;
                    const optionalArt = image.closest('[data-nnm-optional-art], [data-nnm-template-art]');
                    if (optionalArt) {
                      image.remove();
                      if (!optionalArt.querySelector('img')) optionalArt.remove();
                      continue;
                    }
                    const replacement = document.createElement('span');
                    replacement.className = 'asset-unavailable';
                    replacement.textContent = '图标暂不可用';
                    image.replaceWith(replacement);
                  }
                  const missing = contentImages.filter(image => !decoded.has(image)).length;
                  return { loaded: [...loaded], decodeMicros, missing, timedOut: contentImages.length - settledContent, fontsReady };
                }
                """,
            List.of((double)assetTimeout.toMillis(), (double)templateArtTimeout.toMillis(),
                TemplateAssetConstants.PUBLIC_ASSET_PATH, TemplateAssetConstants.PUBLIC_ASSET_PATH_PATTERN));
    }

    /**
     * @param page 已排版的 Chromium 页面
     * @return 包含横向或纵向溢出内容的 CSS 尺寸
     */
    private static DocumentSize measureDocument(Page page) {
        Map<?, ?> dimensions = (Map<?, ?>)page.evaluate("""
            () => {
              const width = Math.max(innerWidth, document.documentElement.scrollWidth);
              const height = Math.max(innerHeight, document.documentElement.scrollHeight);
              const hint = getComputedStyle(document.documentElement).getPropertyValue('--nnm-card-width').trim();
              const preferredWidth = /^[0-9]{3,4}px$/.test(hint) ? parseInt(hint, 10) : 0;
              return {width, height, preferredWidth};
            }
            """);
        return new DocumentSize(((Number)dimensions.get("width")).intValue(),
            ((Number)dimensions.get("height")).intValue(), ((Number)dimensions.get("preferredWidth")).intValue());
    }

    /**
     * @param documentSize 完成重排后的 CSS 尺寸
     * @param options 本次渲染的资源预算
     * @param preferredDensity 首选像素密度
     * @param material 是否允许命令卡在超预算时按比例降低密度
     * @return 横纵统一采用的像素密度
     */
    private static double rasterDensity(DocumentSize documentSize, RenderOptions options, double preferredDensity,
        boolean material) {
        int width = documentSize.width();
        int height = documentSize.height();
        double density =
            Math.min(preferredDensity, Math.min(Math.sqrt(options.getMaxImagePixels() / ((double)width * height)),
                (double)MAX_BITMAP_EDGE / Math.max(width, height)));
        if (density < preferredDensity) {
            // Chromium 会将设备像素尺寸向上取整，平方根算出的连续面积还需用实际整数边长复核。
            int densitySteps = (int)Math.floor(density * DENSITY_STEPS_PER_UNIT);
            while (Math.ceilDiv((long)width * densitySteps, DENSITY_STEPS_PER_UNIT)
                * Math.ceilDiv((long)height * densitySteps, DENSITY_STEPS_PER_UNIT) > options.getMaxImagePixels()) {
                densitySteps--;
            }
            density = (double)densitySteps / DENSITY_STEPS_PER_UNIT;
            if (!material || density < .25)
                throw new BusinessException(ComputationErrorCode.RESULT_TOO_LARGE);
        }
        return density;
    }

    /** 在已解码的 Chromium 页面直接按目标比例截取整页，避免另开上下文重新请求素材。 */
    private static byte[] captureAtReducedDensity(Page page, DocumentSize document, double scale) {
        CDPSession session = page.context().newCDPSession(page);
        try {
            JsonObject clip = new JsonObject();
            clip.addProperty("x", 0);
            clip.addProperty("y", 0);
            clip.addProperty("width", document.width());
            clip.addProperty("height", document.height());
            clip.addProperty("scale", scale);
            JsonObject options = new JsonObject();
            options.add("clip", clip);
            options.addProperty("captureBeyondViewport", true);
            options.addProperty("format", "png");
            return Base64.getDecoder()
                .decode(session.send("Page.captureScreenshot", options).get("data").getAsString());
        } finally {
            session.detach();
        }
    }

    /**
     * @param page 素材和布局已就绪的页面
     * @return 完整的 PNG 图像
     */
    private static byte[] screenshot(Page page) {
        return page.screenshot(new Page.ScreenshotOptions().setFullPage(true).setType(ScreenshotType.PNG));
    }

    /** 浏览器排出的 CSS 尺寸，与最终 PNG 的像素密度独立。 */
    private record DocumentSize(int width, int height, int preferredWidth) {
    }

    /**
     * 计算或读取毫秒。
     *
     * @param nanos 纳秒
     * @return 毫秒
     */
    private static long ms(long nanos) {
        return TimeUnit.NANOSECONDS.toMillis(nanos);
    }

    /** 在渲染完成后关闭 Spring 所有的浏览器进程。 */
    @Override
    public void close() {
        browserLock.lock();
        try {
            closed = true;
            closeBrowser();
        } finally {
            browserLock.unlock();
        }
    }

    /** 关闭浏览器。 */
    private void closeBrowser() {
        if (playwright != null) {
            try {
                playwright.close();
            } finally {
                playwright = null;
                browser = null;
            }
        }
    }

    /**
     * 提供供配置与诊断使用的渲染引擎名称。
     *
     * @return 供配置与诊断使用的渲染引擎名称
     */
    @Override
    public String engineName() {
        return "playwright";
    }

    /**
     * 判断可用是否成立。
     *
     * @return 可用是否成立
     */
    @Override
    public boolean isAvailable() {
        try {
            Class.forName(PLAYWRIGHT_CLASS, false, PlaywrightEngine.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError unavailable) {
            return false;
        }
    }
}
