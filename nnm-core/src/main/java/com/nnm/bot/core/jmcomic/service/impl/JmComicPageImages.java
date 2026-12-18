package com.nnm.bot.core.jmcomic.service.impl;

import cn.hutool.core.util.ObjUtil;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.core.jmcomic.constant.JmComicErrorCode;
import com.nnm.bot.core.jmcomic.model.JmComicPageFileDTO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/** PDF 和单章 ZIP 共用的逐页解码、像素校验与分片还原。 */
final class JmComicPageImages {
    /** 仅提供无状态的单页操作。 */
    private JmComicPageImages() {}

    /** 返回阅读方向的图像，由调用方在写入后释放。 */
    static BufferedImage read(JmComicPageFileDTO page, long maxPixels, int maxWidth) throws IOException {
        BufferedImage source = readImage(page.path(), maxPixels);
        BufferedImage output = null;
        try {
            output = prepareImage(source, page.segments(), maxWidth);
            return output;
        } finally {
            if (source != output) {
                source.flush();
            }
        }
    }

    /**
     * 读取图像。
     *
     * @param imageFile 图像文件
     * @return 带缓冲的图像
     * @throws IOException 发生读取、写入或传输错误
     */
    private static BufferedImage readImage(Path imageFile, long maxPixels) throws IOException {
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
                if ((long)width * height > maxPixels) {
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
     * 在缩放时还原阅读器分片。
     *
     * @param source 业务输入中的带缓冲的图像
     * @return 带缓冲的图像
     */
    private static BufferedImage prepareImage(BufferedImage source, int segments, int maxWidth) {
        int targetWidth = Math.min(source.getWidth(), maxWidth);
        int targetHeight = Math.max(1, Math.round((float)source.getHeight() * targetWidth / source.getWidth()));
        if (segments == 0 && source.getType() == BufferedImage.TYPE_INT_RGB && source.getWidth() == targetWidth) {
            return source;
        }
        BufferedImage target = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = target.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            if (segments == 0 || source.getHeight() < segments) {
                graphics.drawImage(source, 0, 0, targetWidth, targetHeight, null);
            } else {
                // 阅读图片自下而上存放分片，余数归阅读顺序的首片。缩放时共用相邻边界，避免白缝。
                int height = source.getHeight();
                int step = height / segments;
                int bottom = height;
                int top = 0;
                for (int index = 1; index <= segments; index++) {
                    int start = (segments - index) * step;
                    int end = (int)Math.round((double)(height - start) * targetHeight / height);
                    graphics.drawImage(source, 0, top, targetWidth, end, 0, start, source.getWidth(), bottom, null);
                    bottom = start;
                    top = end;
                }
            }
        } finally {
            graphics.dispose();
        }
        return target;
    }

}
