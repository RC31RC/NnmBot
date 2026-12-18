package com.nnm.bot.qqsdk.api;

import com.nnm.bot.qqsdk.api.dto.QqOfficialApiRequestDTO.ImageCompleteDTO;
import com.nnm.bot.qqsdk.api.dto.QqOfficialApiRequestDTO.ImagePrepareDTO;
import com.nnm.bot.qqsdk.api.dto.QqOfficialApiResponseDTO;
import com.nnm.bot.qqsdk.constant.QqOfficialApiEndpoint;
import com.nnm.bot.qqsdk.constant.QqOfficialErrorCode;
import java.net.URI;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** 申请、上传并确认供 Markdown 使用的 QQ 平台图片素材。 */
public final class QqOfficialMarkdownImages {
    public static final int MAX_IMAGE_BYTES = 10 * 1024 * 1024;
    private final QqOfficialTransport qqOfficialTransport;
    private final QqOfficialEndpointClient qqOfficialEndpointClient;
    private final BooleanSupplier ownership;

    /**
     * 初始化QQ 官方Markdown图片集合持有的状态与依赖。
     *
     * @param qqOfficialTransport 传输
     * @param qqOfficialEndpointClient API
     * @param ownership 所有权
     */
    public QqOfficialMarkdownImages(QqOfficialTransport qqOfficialTransport,
        QqOfficialEndpointClient qqOfficialEndpointClient, BooleanSupplier ownership) {
        this.qqOfficialTransport = qqOfficialTransport;
        this.qqOfficialEndpointClient = qqOfficialEndpointClient;
        this.ownership = ownership;
    }

    /**
     * 上传单张图片，验证平台摘要并返回 Markdown 可引用的素材地址。
     *
     * @param contentType 图片 MIME 类型
     * @param bytes 待上传的内容，最多 10 MiB
     * @return 图片 ID 与 QQ 引用地址
     */
    public QqOfficialApiResponseDTO.ImageCompleteDTO upload(String contentType, byte[] bytes) {
        if (bytes.length <= 0 || bytes.length > MAX_IMAGE_BYTES)
            throw new QqOfficialException(QqOfficialErrorCode.MARKDOWN_IMAGE_READ_FAILED);
        String extension = switch (contentType) {
            case "image/png" -> "png";
            case "image/jpeg" -> "jpeg";
            case "image/gif" -> "gif";
            case "image/webp" -> "webp";
            default -> throw new QqOfficialException(QqOfficialErrorCode.MARKDOWN_IMAGE_FORMAT_UNSUPPORTED);
        };
        String md5 = digest("MD5", bytes);
        QqOfficialApiResponseDTO.ImagePrepareDTO prepared = call(QqOfficialApiEndpoint.MARKDOWN_IMAGE_PREPARE, Map.of(),
            new ImagePrepareDTO("reply." + extension, bytes.length, contentType, md5, digest("SHA-1", bytes)),
            QqOfficialApiResponseDTO.ImagePrepareDTO.class);
        if (prepared == null || prepared.uploadId() == null || prepared.uploadId().isBlank()
            || prepared.presignedUrl() == null || !prepared.presignedUrl().startsWith("https://"))
            throw new QqOfficialException(QqOfficialErrorCode.MARKDOWN_UPLOAD_URL_INVALID);
        requireOwnership();
        String etag;
        try {
            etag = qqOfficialTransport.uploadBytes(URI.create(prepared.presignedUrl()), contentType, bytes);
        } catch (QqOfficialHttpException | QqOfficialException | IllegalArgumentException failure) {
            throw new QqOfficialException(QqOfficialErrorCode.MARKDOWN_UPLOAD_FAILED, failure);
        }
        if (etag != null && !etag.replace("\"", "").equalsIgnoreCase(md5))
            throw new QqOfficialException(QqOfficialErrorCode.MARKDOWN_UPLOAD_DIGEST_INVALID);
        QqOfficialApiResponseDTO.ImageCompleteDTO finished = call(QqOfficialApiEndpoint.MARKDOWN_IMAGE_COMPLETE,
            Map.of(), new ImageCompleteDTO(prepared.uploadId(), md5), QqOfficialApiResponseDTO.ImageCompleteDTO.class);
        if (finished == null || finished.imageId() == null || finished.url() == null
            || !finished.imageId().matches("[A-Za-z0-9_-]+")
            || !finished.url().matches("qqbot-media://image/v1/[A-Za-z0-9_-]+"))
            throw new QqOfficialException(QqOfficialErrorCode.MARKDOWN_IMAGE_REFERENCE_INVALID);
        return finished;
    }

    /** 撤掉不再使用的素材 ID。调用方负责判断是否已有消息引用。 */
    public void delete(String imageId) {
        try {
            call(QqOfficialApiEndpoint.MARKDOWN_IMAGE_DELETE, Map.of("image_id", imageId), null, Void.class);
        } catch (RuntimeException failure) {
            throw new QqOfficialException(QqOfficialErrorCode.MARKDOWN_IMAGE_CLEANUP_FAILED, failure);
        }
    }

    /**
     * 返回{@code call}。
     *
     * @param endpoint 端点
     * @param target 目标
     * @param body 正文
     * @param type 类型
     * @return T
     */
    private <T> T call(QqOfficialApiEndpoint endpoint, Map<String, ?> target, Object body, Class<T> type) {
        requireOwnership();
        Supplier<T> request = qqOfficialEndpointClient.prepare(endpoint, target, Map.of(), body, type);
        requireOwnership();
        return request.get();
    }

    /** 检查当前调用者仍持有 Markdown 图片上传权限。 */
    private void requireOwnership() {
        if (!ownership.getAsBoolean())
            throw new QqOfficialException(QqOfficialErrorCode.CONNECTION_LEASE_EXPIRED);
    }

    /**
     * 返回摘要。
     *
     * @param algorithm {@code algorithm}
     * @param bytes 字节
     * @return 摘要文本
     */
    private static String digest(String algorithm, byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance(algorithm).digest(bytes));
        } catch (NoSuchAlgorithmException failure) {
            throw new IllegalStateException("JVM 缺少 QQ 上传所需的摘要算法", failure);
        }
    }
}
