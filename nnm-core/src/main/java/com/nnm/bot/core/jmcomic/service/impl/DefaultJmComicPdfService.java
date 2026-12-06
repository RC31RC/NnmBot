package com.nnm.bot.core.jmcomic.service.impl;

import cn.hutool.core.util.ObjUtil;

import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.core.jmcomic.config.JmComicProperties;
import com.nnm.bot.core.jmcomic.constant.JmComicErrorCode;
import com.nnm.bot.core.jmcomic.service.JmComicPdfService;
import jakarta.annotation.Resource;
import org.apache.pdfbox.multipdf.LayerUtility;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.PDXObject;
import org.apache.pdfbox.pdmodel.graphics.form.PDFormXObject;
import org.apache.pdfbox.pdmodel.graphics.image.JPEGFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.util.Matrix;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 将下载图片依次压缩并拼到连续画布，每次只解码一张原图。
 */
@Service
public class DefaultJmComicPdfService implements JmComicPdfService {

    private static final float PAGE_WIDTH_POINTS = 595F;
    /** PDF 阅读器普遍支持的无 UserUnit 页面上限为 200 英寸。 */
    private static final float MAX_PAGE_HEIGHT_POINTS = 14_400F;
    /** 相邻裁剪框在缩放时可能分别取整；微量覆盖防止渲染出空白像素。 */
    private static final float MAX_SEAM_OVERLAP_POINTS = 1F;

    /** 图片解码限制和输出 JPEG 压缩质量。 */
    @Resource
    private JmComicProperties jmComicProperties;

    /**
     * 追加{@code Pages}。
     *
     * @param document 文档
     * @param imageFiles 图像文件
     * @throws IOException 发生读取、写入或传输错误
     */
    @Override
    public void appendPages(PDDocument document, List<Path> imageFiles) throws IOException {
        List<Strip> strips = new ArrayList<>(imageFiles.size());
        for (Path image : imageFiles) {
            strips.add(encode(document, image));
        }
        if (!strips.isEmpty()) {
            writeChapter(document, strips);
        }
    }

    /**
     * 追加章节。
     *
     * @param document 文档
     * @param chapter 章节
     * @throws IOException 发生读取、写入或传输错误
     */
    @Override
    public void appendChapter(PDDocument document, PDDocument chapter) throws IOException {
        List<Strip> strips = new ArrayList<>(chapter.getNumberOfPages());
        LayerUtility importer = new LayerUtility(document);
        for (PDPage source : chapter.getPages()) {
            PDRectangle box = source.getCropBox();
            if (box.getWidth() <= 0 || box.getHeight() <= 0) {
                throw new BusinessException(JmComicErrorCode.ARCHIVE_INVALID);
            }
            int rotation = source.getRotation();
            PDFormXObject form = importer.importPageAsForm(chapter, source);
            form.setMatrix(normalizePage(box, rotation));
            boolean sideways = rotation == 90 || rotation == 270;
            strips.add(new Strip(form, sideways ? box.getHeight() : box.getWidth(),
                sideways ? box.getWidth() : box.getHeight()));
        }
        if (!strips.isEmpty()) {
            writeChapter(document, strips);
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
     * 返回编码。
     *
     * @param document 文档
     * @param imageFile 图像文件
     * @return {@code Strip}
     * @throws IOException 发生读取、写入或传输错误
     */
    private Strip encode(PDDocument document, Path imageFile) throws IOException {
        BufferedImage bufferedImage = this.readImage(imageFile);
        BufferedImage compressedImage = null;
        try {
            compressedImage = this.prepareJpegImage(bufferedImage);
            return new Strip(JPEGFactory.createFromImage(document, compressedImage, jmComicProperties.getJpegQuality()),
                compressedImage.getWidth(), compressedImage.getHeight());
        } finally {
            if (ObjUtil.isNotNull(compressedImage) && compressedImage != bufferedImage) {
                compressedImage.flush();
            }
            bufferedImage.flush();
        }
    }

    /** 章节始终占一页；超长时整体等比例收缩 PDF 坐标，仍保留原有图像与矢量内容。 */
    private void writeChapter(PDDocument document, List<Strip> strips) throws IOException {
        double proportions = strips.stream().mapToDouble(Strip::proportion).sum();
        float width = (float)Math.min(PAGE_WIDTH_POINTS, MAX_PAGE_HEIGHT_POINTS / proportions);
        float height = (float)Math.min(MAX_PAGE_HEIGHT_POINTS, width * proportions);
        PDPage page = new PDPage(new PDRectangle(width, height));
        document.addPage(page);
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
         * 计算或读取比例。
         *
         * @return 比例
         */
        private double proportion() {
            return (double)height / width;
        }
    }

    /**
     * 读取图像。
     *
     * @param imageFile 图像文件
     * @return 带缓冲的图像
     * @throws IOException 发生读取、写入或传输错误
     */
    private BufferedImage readImage(Path imageFile) throws IOException {
        if (!Files.isRegularFile(imageFile) || !Files.isReadable(imageFile)) {
            throw new BusinessException(JmComicErrorCode.IMAGE_FILE_UNREADABLE);
        }
        try (ImageInputStream imageInputStream = ImageIO.createImageInputStream(imageFile.toFile())) {
            if (ObjUtil.isNull(imageInputStream)) {
                throw new BusinessException(JmComicErrorCode.IMAGE_READ_FAILED);
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(imageInputStream);
            if (!readers.hasNext()) {
                throw new BusinessException(JmComicErrorCode.IMAGE_FORMAT_INVALID);
            }
            ImageReader imageReader = readers.next();
            try {
                imageReader.setInput(imageInputStream, true, true);
                int width = imageReader.getWidth(0);
                int height = imageReader.getHeight(0);
                if (width <= 0 || height <= 0) {
                    throw new BusinessException(JmComicErrorCode.IMAGE_DIMENSIONS_INVALID);
                }
                if ((long)width * height > this.jmComicProperties.getMaxImagePixels()) {
                    throw new BusinessException(JmComicErrorCode.IMAGE_PIXEL_LIMIT);
                }
                // 在同一读取器上验证尺寸并解码，避免每页重新打开文件和识别格式。
                BufferedImage image = imageReader.read(0);
                if (ObjUtil.isNull(image)) {
                    throw new BusinessException(JmComicErrorCode.IMAGE_FORMAT_INVALID);
                }
                return image;
            } finally {
                imageReader.dispose();
            }
        }
    }

    /**
     * 准备JPEG图像。
     *
     * @param source 业务输入中的带缓冲的图像
     * @return 带缓冲的图像
     */
    private BufferedImage prepareJpegImage(BufferedImage source) {
        int targetWidth = Math.min(source.getWidth(), this.jmComicProperties.getMaxImageWidth());
        int targetHeight = Math.max(1, Math.round((float)source.getHeight() * targetWidth / source.getWidth()));
        if (source.getType() == BufferedImage.TYPE_INT_RGB && source.getWidth() == targetWidth) {
            return source;
        }
        BufferedImage target = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = target.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            graphics.drawImage(source, 0, 0, targetWidth, targetHeight, null);
        } finally {
            graphics.dispose();
        }
        return target;
    }

}
