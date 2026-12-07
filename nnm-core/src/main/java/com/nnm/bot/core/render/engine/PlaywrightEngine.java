package com.nnm.bot.core.render.engine;

import com.google.gson.JsonObject;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.CDPSession;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.options.ScreenshotType;
import com.microsoft.playwright.options.WaitUntilState;
import com.nnm.bot.common.constant.ComputationErrorCode;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.core.messaging.exception.BotImageRenderException;
import com.nnm.bot.core.messaging.render.RenderedCommandImage;
import com.nnm.bot.core.render.RenderEngine;
import com.nnm.bot.core.render.RenderOptions;
import com.nnm.bot.core.render.config.RenderProperties;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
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
    /** 自适应扩展的 CSS 视口上限，输出仍按像素预算限制。 */
    private static final int MAX_ADAPTIVE_VIEWPORT_WIDTH = 1600;
    /** 每次给重排留出足够的横向空间，避免反复测量只相差几个像素的布局。 */
    private static final int MIN_VIEWPORT_GROWTH = 128;
    /** 扩展视口后让正文用满空间，保留模板明确声明的列数、表格、图表和嵌套网格。 */
    private static final String WIDE_COMMAND_LAYOUT = """
        main { max-width: 100%; }
        :where(main) .grid:where(:is(.compact, .tiles):has(> .record-row:nth-child(2)):not([data-nnm-fixed-columns], :has(> .record-row :is(table, .chart)))),
        :where(main) > .grid:where(:has(> .record-row:nth-child(2)):not([data-nnm-fixed-columns], :has(> .record-row :is(table, .grid, .chart)))) {
          grid-template-columns: repeat(auto-fit, minmax(min(100%, 240px), 1fr));
          gap: 6px;
          align-items: start;
        }
        """;
    /** 横向空间用尽后，再收紧容器间距。 */
    private static final String COMPACT_COMMAND_LAYOUT = """
        main { padding: 16px; }
        main > :not(:first-child) { margin-block-start: 8px; }
        main > .hero { padding: 14px 18px; }
        """;

    /** 同一时间只有一个线程调用 Playwright，浏览器与图片缓存共用此边界。 */
    private final ReentrantLock browserLock = new ReentrantLock(true);
    private final List<String> chromiumArgs;
    private Duration assetTimeout;
    private MaterialImageCache assets;
    private Playwright playwright;
    private Browser browser;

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
        assets = new MaterialImageCache(settings.getMaxAssetCacheBytes(), settings.getAssetCacheTtl());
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
            MaterialImageCache.PageAssets pageAssets = null;
            if (material) {
                pageAssets = assets.attach(page);
                BundledCardFont.route(page);
            }
            page.setContent(material ? BundledCardFont.inject(html) : html,
                new Page.SetContentOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED));
            long loading = System.nanoTime();
            Map<?, ?> readiness = awaitAssets(page, assetTimeout.toMillis());
            if (pageAssets != null)
                pageAssets.remember((List<?>)readiness.get("loaded"));
            int missing = ((Number)readiness.get("missing")).intValue();
            boolean complete = missing == 0 && Boolean.TRUE.equals(readiness.get("fontsReady"));
            long shooting = System.nanoTime();
            DocumentSize documentSize = measureDocument(page);
            if (material && documentSize.height() > documentSize.width()) {
                page.addStyleTag(new Page.AddStyleTagOptions().setContent(WIDE_COMMAND_LAYOUT));
                while (documentSize.height() > documentSize.width() && viewportWidth < MAX_ADAPTIVE_VIEWPORT_WIDTH) {
                    // 以当前内容面积估算接近方形的宽度，再按模板实际换行结果重新测量。
                    int balancedWidth = (int)Math.ceil(Math.sqrt((double)documentSize.width() * documentSize.height()));
                    viewportWidth = Math.min(MAX_ADAPTIVE_VIEWPORT_WIDTH,
                        Math.max(viewportWidth + MIN_VIEWPORT_GROWTH, balancedWidth));
                    page.setViewportSize(viewportWidth, viewportHeight);
                    documentSize = measureDocument(page);
                }
                if (RenderedCommandImage.exceedsReplyAspectRatio(documentSize.width(), documentSize.height())) {
                    page.addStyleTag(new Page.AddStyleTagOptions().setContent(COMPACT_COMMAND_LAYOUT));
                    documentSize = measureDocument(page);
                }
                if (RenderedCommandImage.exceedsReplyAspectRatio(documentSize.width(), documentSize.height()))
                    throw new BusinessException(ComputationErrorCode.RESULT_TOO_LARGE);
            }
            BitmapLayout layout = bitmapLayout(documentSize, options, preferredDensity, material);
            byte[] result = capture(browserContext, page, viewportWidth, viewportHeight, preferredDensity, layout);
            log.debug("命令图片渲染 初始化ms={} 素材ms={} 截图ms={} 缺失素材={} DPR={}", ms(loading - started), ms(shooting - loading),
                ms(System.nanoTime() - shooting), missing, layout.density());
            if (!complete)
                log.warn("模板素材未全部就绪 缺失图片={} 其中超时={} 字体就绪={}", missing, readiness.get("timedOut"),
                    readiness.get("fontsReady"));
            return new RenderedCommandImage(result, complete);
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
        playwright = Playwright.create();
        browser = playwright.chromium().launch(new BrowserType.LaunchOptions().setHeadless(true).setArgs(chromiumArgs));
        return browser;
    }

    /**
     * 主动加载整张图片的素材，同时等待解码。完成的素材保留，失败或超时后才降级。
     *
     * @param page 页面
     * @param timeoutMillis 整张图片共享的等待上限（毫秒）
     * @return 可缓存的地址、图片缺失和超时数量及字体状态
     */
    private static Map<?, ?> awaitAssets(Page page, long timeoutMillis) {
        return (Map<?, ?>)page.evaluate(
            """
                async timeout => {
                  const images = Array.from(document.images);
                  const loaded = new Set();
                  const decoded = new Set();
                  let settled = 0;
                  let fontsReady = false;
                  let timer;
                  const deadline = new Promise(resolve => { timer = setTimeout(resolve, timeout); });
                  const fonts = document.fonts.ready.then(() => { fontsReady = [...document.fonts].every(face => face.status !== 'error'); });
                  const tasks = images.map(async image => {
                    image.loading = 'eager';
                    try {
                      await image.decode();
                      if (image.naturalWidth > 0) {
                        decoded.add(image);
                        loaded.add(image.currentSrc);
                      }
                    } catch {
                      // 该资源已明确失败，其他资源继续等待解码。
                    } finally {
                      settled++;
                    }
                  });
                  await Promise.race([Promise.all([fonts, ...tasks]), deadline]);
                  clearTimeout(timer);
                  for (const image of images) {
                    if (decoded.has(image)) continue;
                    const optionalArt = image.closest('[data-nnm-optional-art]');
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
                  return { loaded: [...loaded], missing: images.length - decoded.size, timedOut: images.length - settled, fontsReady };
                }
                """,
            (double)timeoutMillis);
    }

    /**
     * @param page 已排版的 Chromium 页面
     * @return 包含横向或纵向溢出内容的 CSS 尺寸
     */
    private static DocumentSize measureDocument(Page page) {
        Map<?, ?> dimensions = (Map<?, ?>)page.evaluate("""
            () => ({
              width: Math.max(innerWidth, document.documentElement.scrollWidth),
              height: Math.max(innerHeight, document.documentElement.scrollHeight)
            })
            """);
        return new DocumentSize(((Number)dimensions.get("width")).intValue(),
            ((Number)dimensions.get("height")).intValue());
    }

    /**
     * @param documentSize 完成重排后的 CSS 尺寸
     * @param options 本次渲染的资源预算
     * @param preferredDensity 首选像素密度
     * @param material 是否允许命令卡在超预算时按比例降低密度
     * @return 截图尺寸及实际像素密度，两边统一缩放
     */
    private static BitmapLayout bitmapLayout(DocumentSize documentSize, RenderOptions options, double preferredDensity,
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
        return new BitmapLayout(width, height, density);
    }

    /**
     * 返回采集。
     *
     * @param context 当前操作使用的浏览器上下文
     * @param page 页面
     * @param viewportWidth {@code viewport}宽度
     * @param viewportHeight {@code viewport}高度
     * @param preferredDensity 优先采用的{@code Density}
     * @param layout 版式
     * @return 采集
     */
    private static byte[] capture(BrowserContext context, Page page, int viewportWidth, int viewportHeight,
        double preferredDensity, BitmapLayout layout) {
        if (layout.density() >= preferredDensity)
            return page.screenshot(new Page.ScreenshotOptions().setFullPage(true).setType(ScreenshotType.PNG));

        // Playwright 的 fullPage 内部会恢复初始 DPR，长图使用同一会话直接捕获整个文档。
        CDPSession metrics = context.newCDPSession(page);
        JsonObject values = new JsonObject();
        values.addProperty("width", viewportWidth);
        values.addProperty("height", viewportHeight);
        values.addProperty("deviceScaleFactor", layout.density());
        values.addProperty("mobile", false);
        metrics.send("Emulation.setDeviceMetricsOverride", values);
        JsonObject clip = new JsonObject();
        clip.addProperty("x", 0);
        clip.addProperty("y", 0);
        clip.addProperty("width", layout.width());
        clip.addProperty("height", layout.height());
        clip.addProperty("scale", 1);
        JsonObject jsonObject = new JsonObject();
        jsonObject.addProperty("format", "png");
        jsonObject.addProperty("captureBeyondViewport", true);
        jsonObject.add("clip", clip);
        return Base64.getDecoder().decode(metrics.send("Page.captureScreenshot", jsonObject).get("data").getAsString());
    }

    /** 浏览器排出的 CSS 尺寸，与最终 PNG 的像素密度独立。 */
    private record DocumentSize(int width, int height) {
    }

    /** 截图区域和渲染该区域使用的像素密度。 */
    private record BitmapLayout(int width, int height, double density) {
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
