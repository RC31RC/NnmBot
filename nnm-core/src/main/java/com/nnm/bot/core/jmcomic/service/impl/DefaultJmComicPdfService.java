package com.nnm.bot.core.jmcomic.service.impl;

import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.core.jmcomic.config.JmComicProperties;
import com.nnm.bot.core.jmcomic.constant.JmComicErrorCode;
import com.nnm.bot.core.jmcomic.model.JmComicPageFileDTO;
import com.nnm.bot.core.jmcomic.service.JmComicPdfService;
import jakarta.annotation.Resource;
import org.apache.pdfbox.multipdf.LayerUtility;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.PageLayout;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.PDXObject;
import org.apache.pdfbox.pdmodel.graphics.form.PDFormXObject;
import org.apache.pdfbox.pdmodel.graphics.image.JPEGFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageFitWidthDestination;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.util.Matrix;
import org.springframework.stereotype.Service;

import java.awt.Rectangle;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * 按阅读顺序裁去源页白边并拼到适宽的连续画布。图片逐张编码，已有 PDF 页面复用原始内容。
 */
@Service
public class DefaultJmComicPdfService implements JmComicPdfService {

    private static final float PAGE_WIDTH_POINTS = 595F;
    /** PDF 阅读器普遍支持的无 UserUnit 页面上限为 200 英寸。 */
    private static final float MAX_PAGE_HEIGHT_POINTS = 14_400F;
    /** 相邻裁剪框在缩放时可能分别取整；微量覆盖防止渲染出空白像素。 */
    private static final float MAX_SEAM_OVERLAP_POINTS = 1F;
    /** 上游 PDF 只用有界预览探测边缘，写出时仍嵌入原始页面内容。 */
    private static final int PREVIEW_MAX_SIDE = 1536;

    /** 图片解码限制和输出 JPEG 压缩质量。 */
    @Resource
    private JmComicProperties jmComicProperties;

    /**
     * 按指定顺序拼接本章的阅读图片。
     *
     * @param document 文档
     * @param imageFiles 图像文件
     * @throws IOException 发生读取、写入或传输错误
     */
    @Override
    public void appendPages(PDDocument document, List<JmComicPageFileDTO> imageFiles) throws IOException {
        List<Strip> strips = new ArrayList<>(imageFiles.size());
        for (JmComicPageFileDTO image : imageFiles) {
            strips.add(encode(document, image));
        }
        if (!strips.isEmpty()) {
            writeChapter(document, strips);
        }
    }

    /**
     * 通过有界预览确定页边，按原 PDF 的裁剪框和旋转方向嵌入各页。
     *
     * @param document 文档
     * @param chapter 章节
     * @throws IOException 发生读取、写入或传输错误
     */
    @Override
    public void appendChapter(PDDocument document, PDDocument chapter) throws IOException {
        List<Strip> strips = new ArrayList<>(chapter.getNumberOfPages());
        LayerUtility importer = new LayerUtility(document);
        PDFRenderer preview = new PDFRenderer(chapter);
        preview.setSubsamplingAllowed(true);
        for (PDPage source : chapter.getPages()) {
            PDRectangle box = source.getCropBox();
            if (box.getWidth() <= 0 || box.getHeight() <= 0) {
                throw new BusinessException(JmComicErrorCode.ARCHIVE_INVALID);
            }
            int rotation = source.getRotation();
            box = contentBox(preview, strips.size(), box, rotation);
            PDFormXObject form = importer.importPageAsForm(chapter, source);
            form.setBBox(box);
            form.setMatrix(normalizePage(box, rotation));
            boolean sideways = rotation == 90 || rotation == 270;
            strips.add(new Strip(form, sideways ? box.getHeight() : box.getWidth(),
                sideways ? box.getWidth() : box.getHeight()));
        }
        if (!strips.isEmpty()) {
            writeChapter(document, strips);
        }
    }

    /** 从阅读方向的预览定位连续空白边，按页面旋转角度还原到裁剪框的原始坐标。 */
    private PDRectangle contentBox(PDFRenderer renderer, int pageIndex, PDRectangle box, int rotation)
        throws IOException {
        float width = box.getWidth();
        float height = box.getHeight();
        float scale = Math.min(2F, PREVIEW_MAX_SIDE / Math.max(width, height));
        BufferedImage preview = renderer.renderImage(pageIndex, scale);
        try {
            Rectangle bounds = JmComicPageImages.contentBounds(preview);
            if (bounds.width == preview.getWidth() && bounds.height == preview.getHeight()) {
                return box;
            }
            // 顺时针旋转 90° 后，原图左边对应预览上边。按左、下、右、上循环取边距。
            float[] margins = {bounds.x / scale, (preview.getHeight() - bounds.y - bounds.height) / scale,
                (preview.getWidth() - bounds.x - bounds.width) / scale, bounds.y / scale};
            int left = Math.floorMod(-rotation / 90, 4);
            float x = margins[left];
            float y = margins[(left + 1) % 4];
            return new PDRectangle(box.getLowerLeftX() + x, box.getLowerLeftY() + y,
                width - x - margins[(left + 2) % 4], height - y - margins[(left + 3) % 4]);
        } finally {
            preview.flush();
        }
    }

    /** 将源页裁剪框旋转到阅读方向，并移到拼接坐标的原点。 */
    private AffineTransform normalizePage(PDRectangle box, int rotation) {
        AffineTransform transform = switch (rotation) {
            case 90 -> new AffineTransform(0, -1, 1, 0, 0, box.getWidth());
            case 180 -> new AffineTransform(-1, 0, 0, -1, box.getWidth(), box.getHeight());
            case 270 -> new AffineTransform(0, 1, -1, 0, box.getHeight(), 0);
            default -> new AffineTransform();
        };
        transform.translate(-box.getLowerLeftX(), -box.getLowerLeftY());
        return transform;
    }

    /**
     * 直接从原图的裁剪视图编码，避免为去边额外复制整张位图。
     *
     * @param document 文档
     * @param imageFile 图像文件
     * @return {@code Strip}
     * @throws IOException 发生读取、写入或传输错误
     */
    private Strip encode(PDDocument document, JmComicPageFileDTO imageFile) throws IOException {
        BufferedImage image = JmComicPageImages.read(imageFile, jmComicProperties.getMaxImagePixels(),
            jmComicProperties.getMaxImageWidth());
        try {
            Rectangle bounds = JmComicPageImages.contentBounds(image);
            BufferedImage content = image.getSubimage(bounds.x, bounds.y, bounds.width, bounds.height);
            return new Strip(JPEGFactory.createFromImage(document, content, jmComicProperties.getJpegQuality()),
                bounds.width, bounds.height);
        } finally {
            image.flush();
        }
    }

    /** 章节始终占一页；超长时整体等比例收缩 PDF 坐标，仍保留原有图像与矢量内容。 */
    private void writeChapter(PDDocument document, List<Strip> strips) throws IOException {
        double proportions = strips.stream().mapToDouble(Strip::proportion).sum();
        float width = (float)Math.min(PAGE_WIDTH_POINTS, MAX_PAGE_HEIGHT_POINTS / proportions);
        float height = (float)Math.min(MAX_PAGE_HEIGHT_POINTS, width * proportions);
        PDPage page = new PDPage(new PDRectangle(width, height));
        document.addPage(page);
        // 一章是一张长页。提示阅读器从页顶按宽度显示，避免默认缩放到整章高度。
        if (document.getNumberOfPages() == 1) {
            PDPageFitWidthDestination opening = new PDPageFitWidthDestination();
            opening.setPage(page);
            opening.setTop((int)Math.ceil(height));
            document.getDocumentCatalog().setOpenAction(opening);
            document.getDocumentCatalog().setPageLayout(PageLayout.ONE_COLUMN);
        }
        try (PDPageContentStream content = new PDPageContentStream(document, page)) {
            double remaining = proportions;
            float top = height;
            for (Strip strip : strips) {
                remaining -= strip.proportion();
                float bottom = (float)Math.max(0, width * remaining);
                float overlap = Math.min(MAX_SEAM_OVERLAP_POINTS, (top - bottom) / 100);
                float drawBottom = Math.max(0, bottom - overlap);
                float drawHeight = top - drawBottom;
                switch (strip.content()) {
                    case PDImageXObject image -> content.drawImage(image, 0, drawBottom, width, drawHeight);
                    case PDFormXObject form -> {
                        content.saveGraphicsState();
                        content.transform(
                            new Matrix(width / strip.width(), 0, 0, drawHeight / strip.height(), 0, drawBottom));
                        content.drawForm(form);
                        content.restoreGraphicsState();
                    }
                    default -> throw new IllegalStateException("Unsupported comic strip");
                }
                top = bottom;
            }
        }
    }

    /** PDFBox 持有的压缩内容及原始宽高；布局按每段的宽高比计算。 */
    private record Strip(PDXObject content, float width, float height) {
        /**
         * 计算按统一宽度排版时的高度系数。
         *
         * @return 比例
         */
        private double proportion() {
            return (double)height / width;
        }
    }
}
