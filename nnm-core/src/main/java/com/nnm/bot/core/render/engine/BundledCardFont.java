package com.nnm.bot.core.render.engine;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.Route;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** 将随 JAR 发放的 Noto Sans SC UTF 子集直接交给浏览器，按 CSS unicode-range 加载。 */
final class BundledCardFont {
    private static final String BASE = "https://nnmbot.invalid/card-font/";
    private final Map<String, byte[]> files;
    private final String styleSheet;

    /** 初始化{@code Bundled}卡片字体持有的状态与依赖。 */
    private BundledCardFont() {
        files = read();
        styleSheet = new String(files.get("index.css"), StandardCharsets.UTF_8).replace("./files/", BASE + "files/");
    }

    /** 在加载 HTML 前登记内存字库的请求处理。 */
    static void route(Page page) {
        page.route(BASE + "**", route -> {
            byte[] font = Resources.FONT.files.get(route.request().url().substring(BASE.length()));
            if (font == null) {
                route.abort();
                return;
            }
            route.fulfill(new Route.FulfillOptions().setContentType("font/woff2")
                .setHeaders(Map.of("Access-Control-Allow-Origin", "*")).setBodyBytes(font));
        });
    }

    /**
     * 返回{@code inject}。
     *
     * @param html HTML
     * @return {@code inject}文本
     */
    static String inject(String html) {
        // 文档只加载静态图片、内联样式和应用内字库，浏览器仍能执行 Playwright 自身的测量代码。
        String head =
            """
                <head><meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'unsafe-inline'; img-src https: http://localhost:* data:; font-src https://nnmbot.invalid">
                """;
        return html.replace("<head>", head + "<style>" + Resources.FONT.styleSheet + "</style>");
    }

    /**
     * 读取{@code Bundled}卡片字体。
     *
     * @return 按键组织的字节映射
     */
    private static Map<String, byte[]> read() {
        InputStream stream = BundledCardFont.class.getResourceAsStream("/render/fonts/noto-sans-sc.zip");
        if (stream == null)
            throw new IllegalStateException("Bundled Noto Sans SC is missing");
        try (ZipInputStream archive = new ZipInputStream(stream)) {
            Map<String, byte[]> contents = new HashMap<>();
            ZipEntry entry;
            while ((entry = archive.getNextEntry()) != null) {
                if (!entry.isDirectory())
                    contents.put(entry.getName(), archive.readAllBytes());
            }
            return Map.copyOf(contents);
        } catch (IOException failure) {
            throw new UncheckedIOException("Unable to read the bundled card font", failure);
        }
    }

    /** 仅在第一次启动现代模板渲染时加载字库。 */
    private static final class Resources {
        private static final BundledCardFont FONT = new BundledCardFont();
    }
}
