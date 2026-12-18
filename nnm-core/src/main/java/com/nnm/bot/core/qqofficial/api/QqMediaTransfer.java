package com.nnm.bot.core.qqofficial.api;

import com.nnm.bot.core.messaging.model.BotFile;
import com.nnm.bot.core.metrics.BotMetrics;
import com.nnm.bot.core.qqofficial.message.context.QqOfficialMessageSource;
import com.nnm.bot.qqsdk.api.QqOfficialEndpointClient;
import com.nnm.bot.qqsdk.api.QqOfficialException;
import com.nnm.bot.qqsdk.api.QqOfficialMarkdownImages;
import com.nnm.bot.qqsdk.api.QqOfficialMediaUploader.FileMetadata;
import com.nnm.bot.qqsdk.api.QqOfficialMediaUploader;
import com.nnm.bot.qqsdk.api.QqOfficialTransport;
import com.nnm.bot.qqsdk.api.QqOfficialUploadFile;
import com.nnm.bot.qqsdk.api.dto.QqOfficialApiResponseDTO;
import com.nnm.bot.qqsdk.config.QqOfficialConnection;
import com.nnm.bot.qqsdk.constant.QqOfficialErrorCode;
import io.micrometer.core.instrument.MeterRegistry;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;

/** 区分可复用的会话素材与单条消息独占的临时图片，不在素材层重试消息创建。 */
final class QqMediaTransfer {
    private final QqOfficialConnection connection;
    private final BooleanSupplier ownership;
    private final MeterRegistry meterRegistry;
    /** 已上传 QQ 素材引用的短期缓存。 */
    private final QqOfficialMediaCache mediaCache;
    /** 文件分片上传器。 */
    private final QqOfficialMediaUploader uploader;
    /** Markdown 图片素材上传器。 */
    private final QqOfficialMarkdownImages markdownImages;

    /** 上传和消息创建共用当前连接的令牌及所有权守卫。 */
    QqMediaTransfer(QqOfficialTransport qqOfficialTransport, QqOfficialEndpointClient qqOfficialEndpointClient,
        QqOfficialConnection connection, BooleanSupplier ownership, QqOfficialMediaCache mediaCache,
        Executor partExecutor, int partWorkers, MeterRegistry meterRegistry) {
        this.connection = connection;
        this.ownership = ownership;
        this.meterRegistry = meterRegistry;
        this.mediaCache = mediaCache;
        this.uploader = new QqOfficialMediaUploader(qqOfficialTransport, qqOfficialEndpointClient, ownership,
            partExecutor, partWorkers, nanos -> BotMetrics.duration(meterRegistry, "qqUploadThrottle", nanos));
        this.markdownImages = new QqOfficialMarkdownImages(qqOfficialTransport, qqOfficialEndpointClient, ownership);
    }

    /** 普通素材按机器人、会话和实际文件摘要共享平台引用。 */
    String uploadMedia(QqOfficialMessageSource source, BotFile file, int fileType) {
        try {
            QqOfficialUploadFile input =
                new QqOfficialUploadFile(file.fileName(), file.size(), file::openStream);
            FileMetadata metadata = mediaCache.metadata(file, ownership, () -> uploader.inspect(input));
            QqOfficialMediaCache.Key key = new QqOfficialMediaCache.Key(connection.apiBaseUrl(), connection.appId(),
                source.chatType(), source.targetId(), fileType, input.fileName(), metadata.size(), metadata.sha1());
            return mediaCache.fileInfo(key,
                () -> uploader.upload(source.chatType(), source.targetId(), input, fileType, metadata));
        } catch (IOException failure) {
            throw new QqOfficialBusinessException(QqOfficialErrorCode.FILE_SIZE_READ_FAILED, failure);
        } catch (QqOfficialException failure) {
            throw new QqOfficialBusinessException(failure);
        }
    }

    /**
     * 上传Markdown图像。
     *
     * @param image 图像
     * @return Markdown图像
     */
    MarkdownImage uploadMarkdownImage(BotFile image) {
        try {
            byte[] bytes = image.readAllBytes(QqOfficialMarkdownImages.MAX_IMAGE_BYTES);
            String label = markdownImageLabel(bytes);
            long started = System.nanoTime();
            QqOfficialApiResponseDTO.ImageCompleteDTO uploaded;
            try {
                uploaded = markdownImages.upload(image.contentType(), bytes);
            } finally {
                BotMetrics.duration(meterRegistry, "qqMarkdownUpload", System.nanoTime() - started);
            }
            return new MarkdownImage(uploaded.imageId(), uploaded.url(), label);
        } catch (IOException failure) {
            throw new QqOfficialBusinessException(QqOfficialErrorCode.MARKDOWN_IMAGE_READ_FAILED, failure);
        } catch (QqOfficialException failure) {
            throw new QqOfficialBusinessException(failure);
        }
    }

    /** 只读取图片头尺寸，供 QQ 手机客户端排版。 */
    private static String markdownImageLabel(byte[] bytes) throws IOException {
        try (MemoryCacheImageInputStream memoryCacheImageInputStream =
            new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(memoryCacheImageInputStream);
            if (!readers.hasNext())
                return "图片";
            ImageReader imageReader = readers.next();
            try {
                imageReader.setInput(memoryCacheImageInputStream, true, true);
                return "图片 #%dpx #%dpx".formatted(imageReader.getWidth(0), imageReader.getHeight(0));
            } finally {
                imageReader.dispose();
            }
        }
    }

    /** 素材确认后用于构建 Markdown 图片引用。 */
    record MarkdownImage(String imageId, String url, String label) {
    }

    /**
     * 删除Markdown图像。
     *
     * @param imageId 图像标识
     */
    void deleteMarkdownImage(String imageId) {
        try {
            markdownImages.delete(imageId);
        } catch (QqOfficialException failure) {
            throw new QqOfficialBusinessException(failure);
        }
    }
}
