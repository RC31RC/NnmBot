package com.nnm.bot.qqsdk.api;

import com.nnm.bot.qqsdk.api.dto.QqOfficialApiRequestDTO;
import com.nnm.bot.qqsdk.api.dto.QqOfficialApiResponseDTO.FilePartDTO;
import com.nnm.bot.qqsdk.api.dto.QqOfficialApiResponseDTO.FilePrepareDTO;
import com.nnm.bot.qqsdk.api.dto.QqOfficialApiResponseDTO.FileUploadDTO;
import com.nnm.bot.qqsdk.api.dto.QqOfficialApiResponseDTO;
import com.nnm.bot.qqsdk.constant.QqOfficialApiEndpoint;
import com.nnm.bot.qqsdk.constant.QqOfficialChatType;
import com.nnm.bot.qqsdk.constant.QqOfficialErrorCode;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import java.util.function.LongConsumer;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;

/** 一个 QQ 账号的分片协议和接口限速。分片执行器在账号间共享。 */
@Slf4j
public final class QqOfficialMediaUploader {
    private static final long MAX_FILE_BYTES = 200L * 1024 * 1024;
    private static final int MAX_MD5_PREFIX_BYTES = 10_002_432;
    private static final int FILE_BUFFER_BYTES = 64 * 1024;
    private static final long FILE_API_INTERVAL_NANOS = TimeUnit.SECONDS.toNanos(1) / 10;
    private static final String EXPIRED_UPLOAD_MESSAGE = "<Message>Request has expired</Message>";

    /** 向签名地址上传分片，避免将机器人令牌发给素材存储。 */
    private final QqOfficialTransport qqOfficialTransport;
    /** 用当前账号授权调用申请、分片确认和合并接口。 */
    private final QqOfficialEndpointClient qqOfficialEndpointClient;
    /** 在分片工作线程和 API 提交前核对连接所有权。 */
    private final BooleanSupplier ownership;
    /** 进程内共享的有界网络工作池。 */
    private final Executor partExecutor;
    /** 上报实际限流等待，不依赖业务监控框架。 */
    private final LongConsumer throttleWait;
    /** 单次提交的分片数量还受平台返回的并发度约束。 */
    private final int partWorkers;
    /** 分别记录申请和确认接口下一次可用的限速时刻。 */
    private final AtomicLong nextPrepareSlot = new AtomicLong(System.nanoTime());
    private final AtomicLong nextConfirmSlot = new AtomicLong(System.nanoTime());

    /**
     * 创建单账号上传器。
     *
     * @param qqOfficialTransport 用于签名 PUT 的无授权传输
     * @param qqOfficialEndpointClient 当前账号的授权客户端
     * @param ownership 外部连接有效性检查
     * @param partExecutor 调用方管理的有界执行器
     * @param partWorkers 分片批次的最大并行数
     * @param throttleWait 等待限流许可后的耗时回调，单位为纳秒
     */
    public QqOfficialMediaUploader(QqOfficialTransport qqOfficialTransport,
        QqOfficialEndpointClient qqOfficialEndpointClient, BooleanSupplier ownership, Executor partExecutor,
        int partWorkers, LongConsumer throttleWait) {
        if (partWorkers < 1) {
            throw new IllegalArgumentException("QQ 分片并行数必须为正数");
        }
        this.qqOfficialTransport = Objects.requireNonNull(qqOfficialTransport);
        this.qqOfficialEndpointClient = Objects.requireNonNull(qqOfficialEndpointClient);
        this.ownership = Objects.requireNonNull(ownership);
        this.partExecutor = Objects.requireNonNull(partExecutor);
        this.partWorkers = partWorkers;
        this.throttleWait = Objects.requireNonNull(throttleWait);
    }

    /**
     * 校验文件大小并计算预上传摘要。
     *
     * @param file 可重复打开的文件
     * @return 文件大小与摘要
     * @throws QqOfficialException 文件读取失败或超出平台限制时
     */
    public FileMetadata inspect(QqOfficialUploadFile file) {
        requireOwnership();
        long declaredSize = file.size();
        if (declaredSize > MAX_FILE_BYTES)
            throw new QqOfficialException(QqOfficialErrorCode.FILE_TOO_LARGE);
        try {
            return inspectFile(file, declaredSize);
        } catch (IOException exception) {
            throw new QqOfficialException(QqOfficialErrorCode.FILE_READ_FAILED, exception);
        }
    }

    /**
     * 执行本地文件的预上传、签名 PUT、分片确认和合并。等待已交付的分片结束后才返回。
     *
     * @param chatType 目标 QQ 会话类型
     * @param targetId 目标 OpenID
     * @param file 可重复打开的文件
     * @param fileType 官方文件类型编号
     * @param metadata 由 inspect 构造的文件摘要
     * @return 供富媒体消息引用的 file_info 与有效期
     * @throws QqOfficialException 上传协议失败或连接失效时
     * @throws QqOfficialHttpException 申请、分片确认或合并接口返回 QQ HTTP 错误时
     */
    public QqOfficialApiResponseDTO.FileUploadDTO upload(QqOfficialChatType chatType, String targetId,
        QqOfficialUploadFile file, int fileType, FileMetadata metadata) {
        long prepareStarted = System.nanoTime();
        awaitFileApiSlot(nextPrepareSlot);
        FilePrepareDTO prepared = post(chatType.uploadPrepareEndpoint(), chatType.uploadTarget(targetId),
            new QqOfficialApiRequestDTO.FilePrepareDTO(fileType, Long.toString(metadata.size()), file.fileName(),
                metadata.md5(), metadata.sha1(), metadata.md5First10m()),
            QqOfficialApiResponseDTO.FilePrepareDTO.class);
        List<UploadPart> parts = planParts(prepared, metadata.size());
        Integer concurrency = prepared.uploadConfig() == null ? null : prepared.uploadConfig().concurrency();
        int batchSize = Math.min(partWorkers, Math.max(1, Objects.requireNonNullElse(concurrency, 1)));

        long transferStarted = System.nanoTime();
        for (int offset = 0; offset < parts.size(); offset += batchSize) {
            int end = Math.min(offset + batchSize, parts.size());
            transferBatch(chatType.uploadConfirmEndpoint(), chatType.uploadTarget(targetId), file, prepared.uploadId(),
                parts.subList(offset, end));
        }

        long finishStarted = System.nanoTime();
        FileUploadDTO uploaded =
            post(
                chatType.mediaEndpoint(), chatType.target(targetId), new QqOfficialApiRequestDTO.FileUploadDTO(fileType,
                    prepared.uploadId(), file.fileName(), false, null, null),
                QqOfficialApiResponseDTO.FileUploadDTO.class);
        if (uploaded == null || (uploaded.fileInfo() == null || uploaded.fileInfo().isBlank()))
            throw new QqOfficialException(QqOfficialErrorCode.FILE_INFO_MISSING);
        log.info("QQ 富媒体就绪 类型={} 字节数={} 分片数={} 并发={} 申请ms={} 分片上传及确认ms={} 合并ms={}", fileType, metadata.size(),
            parts.size(), batchSize, TimeUnit.NANOSECONDS.toMillis(transferStarted - prepareStarted),
            TimeUnit.NANOSECONDS.toMillis(finishStarted - transferStarted),
            TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - finishStarted));
        return uploaded;
    }

    /**
     * 按平台返回的分片规格计算各片的字节区间。
     *
     * @param prepared 预处理完成的
     * @param size 本次处理的数据规模
     * @return 匹配到的上传分片列表
     */
    private List<UploadPart> planParts(QqOfficialApiResponseDTO.FilePrepareDTO prepared, long size) {
        if (prepared == null || (prepared.uploadId() == null || prepared.uploadId().isBlank())
            || (prepared.parts() == null || prepared.parts().isEmpty()) || prepared.blockSize() == null
            || prepared.blockSize() <= 0)
            throw new QqOfficialException(QqOfficialErrorCode.FILE_PARTS_MISSING);

        if (prepared.parts().stream().anyMatch(part -> part == null || part.index() == null))
            throw new QqOfficialException(QqOfficialErrorCode.FILE_PART_INVALID);
        List<FilePartDTO> sorted = prepared.parts().stream().sorted(Comparator.comparing(FilePartDTO::index)).toList();
        List<UploadPart> plan = new ArrayList<>(sorted.size());
        int firstIndex = sorted.getFirst().index();
        if (firstIndex != 0 && firstIndex != 1)
            throw new QqOfficialException(QqOfficialErrorCode.FILE_PART_INVALID);
        long offset = 0;
        for (int index = 0; index < sorted.size(); index++) {
            FilePartDTO part = sorted.get(index);
            long blockSize = Objects.requireNonNullElse(part.blockSize(), prepared.blockSize());
            // 文档索引从 0 开始。也接受 QQ 实际返回过的从 1 开始的连续分片列表。
            if (part.index() != index + firstIndex || blockSize <= 0 || blockSize > MAX_FILE_BYTES
                || (part.presignedUrl() == null || !part.presignedUrl().startsWith("https://")))
                throw new QqOfficialException(QqOfficialErrorCode.FILE_PART_INVALID);
            long length = Math.min(blockSize, size - offset);
            if (length <= 0 || (length < blockSize && index < sorted.size() - 1))
                throw new QqOfficialException(QqOfficialErrorCode.FILE_PART_LENGTH_MISMATCH);
            // 字节偏移由本地计算，确认请求使用平台下发的原始分片编号。
            plan.add(new UploadPart(part.index(), part.presignedUrl(), offset, length));
            offset += length;
        }
        if (offset != size)
            throw new QqOfficialException(QqOfficialErrorCode.FILE_TOTAL_SIZE_MISMATCH);
        return plan;
    }

    /**
     * 传输批次。
     *
     * @param confirmation 确认
     * @param target 目标
     * @param file 文件
     * @param uploadId 上传标识
     * @param batch 批次
     */
    private void transferBatch(QqOfficialApiEndpoint confirmation, Map<String, String> target,
        QqOfficialUploadFile file, String uploadId, List<UploadPart> batch) {
        List<CompletableFuture<Void>> pending = new ArrayList<>(batch.size());
        try {
            for (UploadPart part : batch) {
                pending.add(CompletableFuture.runAsync(() -> transferPart(confirmation, target, file, uploadId, part),
                    partExecutor));
            }
        } catch (RejectedExecutionException failure) {
            pending.add(
                CompletableFuture.failedFuture(new QqOfficialException(QqOfficialErrorCode.FILE_UPLOAD_BUSY, failure)));
        }
        try {
            // 等待已提交的分片退出后才释放发送文件，失败时也不留下读文件的工作线程。
            CompletableFuture.allOf(pending.toArray(CompletableFuture[]::new)).join();
        } catch (CompletionException failure) {
            if (failure.getCause() instanceof RuntimeException runtime)
                throw runtime;
            if (failure.getCause() instanceof Error error)
                throw error;
            throw new QqOfficialException(QqOfficialErrorCode.FILE_PART_UPLOAD_FAILED, failure);
        }
    }

    /**
     * 传输部分。
     *
     * @param confirmation 确认
     * @param target 目标
     * @param file 文件
     * @param uploadId 上传标识
     * @param part 部分
     */
    private void transferPart(QqOfficialApiEndpoint confirmation, Map<String, String> target, QqOfficialUploadFile file,
        String uploadId, UploadPart part) {
        requireOwnership();
        MessageDigest md5 = newDigest("MD5");
        try {
            qqOfficialTransport.upload(URI.create(part.url()), "application/octet-stream", part.length(),
                () -> openPart(file, part, md5));
        } catch (QqOfficialHttpException failure) {
            QqOfficialErrorCode code = failure.status() == 403 && failure.responseBody() != null
                && failure.responseBody().contains(EXPIRED_UPLOAD_MESSAGE)
                    ? QqOfficialErrorCode.FILE_PART_UPLOAD_EXPIRED : QqOfficialErrorCode.FILE_PART_UPLOAD_FAILED;
            throw new QqOfficialException(code, failure);
        } catch (QqOfficialException failure) {
            throw new QqOfficialException(QqOfficialErrorCode.FILE_PART_UPLOAD_FAILED, failure);
        }

        awaitFileApiSlot(nextConfirmSlot);
        post(confirmation, target, new QqOfficialApiRequestDTO.FilePartFinishDTO(uploadId, part.index(),
            Long.toString(part.length()), hex(md5.digest())), QqOfficialApiResponseDTO.FileUploadDTO.class);
    }

    /**
     * 打开部分。
     *
     * @param file 文件
     * @param part 部分
     * @param digest 摘要
     * @return 供调用方继续使用并关闭的流
     * @throws IOException 发生读取、写入或传输错误
     */
    private InputStream openPart(QqOfficialUploadFile file, UploadPart part, MessageDigest digest) throws IOException {
        InputStream inputStream = file.openStream();
        try {
            inputStream.skipNBytes(part.offset());
        } catch (IOException failure) {
            try {
                inputStream.close();
            } catch (IOException cleanup) {
                failure.addSuppressed(cleanup);
            }
            throw failure;
        }
        return new FilterInputStream(inputStream) {
            private long remaining = part.length();

            /**
             * 读取QQ 官方媒体上传器。
             *
             * @param buffer 缓冲区
             * @param offset 开始读取的偏移量
             * @param length 待处理数据的长度
             * @return 读取
             * @throws IOException 发生读取、写入或传输错误
             */
            @Override
            public int read(byte[] buffer, int offset, int length) throws IOException {
                Objects.checkFromIndexSize(offset, length, buffer.length);
                if (length == 0)
                    return 0;
                if (remaining == 0)
                    return -1;
                int read = in.read(buffer, offset, (int)Math.min(remaining, length));
                if (read < 0)
                    throw new IOException("文件在分片读取期间被截断");
                digest.update(buffer, offset, read);
                remaining -= read;
                return read;
            }

            /**
             * 读取QQ 官方媒体上传器。
             *
             * @return 读取
             * @throws IOException 发生读取、写入或传输错误
             */
            @Override
            public int read() throws IOException {
                if (remaining == 0)
                    return -1;
                int value = in.read();
                if (value < 0)
                    throw new IOException("文件在分片读取期间被截断");
                digest.update((byte)value);
                remaining--;
                return value;
            }
        };
    }

    /**
     * 等待本次文件 API 请求可用的限流名额。
     *
     * @param nextSlot 下一个槽位
     */
    private void awaitFileApiSlot(AtomicLong nextSlot) {
        long now = System.nanoTime();
        long slot = nextSlot.getAndUpdate(previous -> Math.max(now, previous) + FILE_API_INTERVAL_NANOS);
        if (slot <= now)
            return;
        try {
            TimeUnit.NANOSECONDS.sleep(slot - now);
            throttleWait.accept(System.nanoTime() - now);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new QqOfficialException(QqOfficialErrorCode.FILE_UPLOAD_BUSY, exception);
        }
    }

    /** 单片范围根据平台索引确定，传输线程只打开各自的文件流。 */
    private record UploadPart(int index, String url, long offset, long length) {
    }

    /**
     * 读取文件大小与摘要，形成 QQ 预上传所需的元数据。
     *
     * @param file 文件
     * @param expectedSize 预期大小
     * @return 文件元数据
     * @throws IOException 发生读取、写入或传输错误
     */
    private FileMetadata inspectFile(QqOfficialUploadFile file, long expectedSize) throws IOException {
        MessageDigest md5 = newDigest("MD5");
        MessageDigest sha1 = newDigest("SHA-1");
        // 普通命令卡片完全落在协议前缀内，可直接复用全文件摘要。
        MessageDigest md5First10m = expectedSize > MAX_MD5_PREFIX_BYTES ? newDigest("MD5") : null;
        int prefixRemaining = MAX_MD5_PREFIX_BYTES;
        long actualSize = 0;
        byte[] buffer = new byte[FILE_BUFFER_BYTES];
        try (InputStream input = file.openStream()) {
            int read;
            while ((read = input.read(buffer)) >= 0) {
                if (read == 0) {
                    continue;
                }
                actualSize += read;
                if (actualSize > MAX_FILE_BYTES) {
                    throw new QqOfficialException(QqOfficialErrorCode.FILE_PLATFORM_LIMIT_EXCEEDED);
                }
                md5.update(buffer, 0, read);
                sha1.update(buffer, 0, read);
                if (md5First10m != null && prefixRemaining > 0) {
                    int prefixRead = Math.min(prefixRemaining, read);
                    md5First10m.update(buffer, 0, prefixRead);
                    prefixRemaining -= prefixRead;
                }
            }
        }
        if (actualSize != expectedSize) {
            throw new IOException("文件在摘要计算期间发生变化");
        }
        String fullDigest = hex(md5.digest());
        return new FileMetadata(actualSize, fullDigest, hex(sha1.digest()),
            md5First10m == null ? fullDigest : hex(md5First10m.digest()));
    }

    /**
     * 返回{@code new}摘要。
     *
     * @param algorithm {@code algorithm}
     * @return 消息摘要
     */
    private static MessageDigest newDigest(String algorithm) {
        try {
            return MessageDigest.getInstance(algorithm);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("JVM 不支持摘要算法: " + algorithm, exception);
        }
    }

    /**
     * 返回{@code hex}。
     *
     * @param bytes 字节
     * @return {@code hex}文本
     */
    private static String hex(byte[] bytes) {
        return HexFormat.of().formatHex(bytes);
    }

    /**
     * 准备请求与实际提交前分别校验连接归属。
     *
     * @param endpoint 端点
     * @param target 目标
     * @param body 正文
     * @param responseType 响应类型
     * @return T
     */
    private <T> T post(QqOfficialApiEndpoint endpoint, Map<String, ?> target, Object body, Class<T> responseType) {
        requireOwnership();
        Supplier<T> request = qqOfficialEndpointClient.prepare(endpoint, target, Map.of(), body, responseType);
        requireOwnership();
        try {
            return request.get();
        } catch (QqOfficialHttpException failure) {
            String context = switch (body) {
                case QqOfficialApiRequestDTO.FilePrepareDTO prepare ->
                    "类型=" + prepare.fileType() + " 文件字节=" + prepare.fileSize() + " 文件名字节="
                        + Objects.toString(prepare.fileName(), "").getBytes(StandardCharsets.UTF_8).length;
                case QqOfficialApiRequestDTO.FilePartFinishDTO part ->
                    "分片=" + part.partIndex() + " 分片字节=" + part.blockSize();
                case QqOfficialApiRequestDTO.FileUploadDTO upload -> "类型=" + upload.fileType();
                default -> "";
            };
            log.warn("QQ 富媒体请求失败 接口={} {} HTTP={} QQ错误码={} 平台提示关键词={} trace={}", endpoint, context, failure.status(),
                failure.qqCode(), failure.diagnosticHints(), failure.traceId());
            throw failure;
        }
    }

    /** 检查当前调用者仍持有上传操作权限。 */
    private void requireOwnership() {
        if (!ownership.getAsBoolean()) {
            throw new QqOfficialException(QqOfficialErrorCode.CONNECTION_LEASE_EXPIRED);
        }
    }

    /** 文件的实际字节数及平台用于校验的摘要。 */
    public record FileMetadata(long size, String md5, String sha1, String md5First10m) {
    }
}
