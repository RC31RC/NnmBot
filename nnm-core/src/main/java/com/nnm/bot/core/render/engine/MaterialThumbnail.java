package com.nnm.bot.core.render.engine;

import com.nnm.bot.core.render.engine.MaterialImageCache.CachedImage;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;

/** 仅处理模板显式标记的小图标。使用原图的缓存期限，不主动下载素材。 */
final class MaterialThumbnail {
    private static final String ATTRIBUTE = "data-nnm-thumbnail";
    /** 80 CSS 像素的图标在两倍像素密度下仍有足够的细节。 */
    static final int EDGE = 160;
    private static final int MAX_SOURCE_EDGE = 2048;

    private MaterialThumbnail() {}

    /** 同一 URL 兼作大图时让整页使用原图，浏览器只按请求 URL 区分资源。 */
    static Set<String> sources(String html) {
        if (!html.contains(ATTRIBUTE))
            return Set.of();
        Set<String> small = new HashSet<>();
        Set<String> original = new HashSet<>();
        for (Element image : Jsoup.parse(html).select("img[src]")) {
            String source = image.attr("src");
            if (source.startsWith("https://") || source.startsWith("http://"))
                (image.hasAttr(ATTRIBUTE) ? small : original).add(source);
        }
        small.removeAll(original);
        return small;
    }

    /** 只在重复读取已缓存位图时生成。先核实尺寸，拒绝超大输入，失败时仍可用原图。 */
    static CachedImage resize(CachedImage source) {
        try (MemoryCacheImageInputStream input =
            new MemoryCacheImageInputStream(new ByteArrayInputStream(source.body()))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext())
                return source;
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                int longest = Math.max(width, height);
                if (longest <= EDGE || longest > MAX_SOURCE_EDGE || width < 1 || height < 1)
                    return source;
                BufferedImage scaled = new BufferedImage(Math.max(1, width * EDGE / longest),
                    Math.max(1, height * EDGE / longest), BufferedImage.TYPE_INT_ARGB);
                Graphics2D graphics = scaled.createGraphics();
                try {
                    graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                        RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                    graphics.drawImage(reader.read(0), 0, 0, scaled.getWidth(), scaled.getHeight(), null);
                } finally {
                    graphics.dispose();
                }
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                try (MemoryCacheImageOutputStream output = new MemoryCacheImageOutputStream(bytes)) {
                    if (!ImageIO.write(scaled, "png", output))
                        return source;
                }
                return new CachedImage(bytes.toByteArray(), "image/png", source.expires(), source.publicCors());
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException failure) {
            // 驱动支持的图像格式可能比本机解码器多，原图已通过浏览器解码。
            return source;
        }
    }
}
