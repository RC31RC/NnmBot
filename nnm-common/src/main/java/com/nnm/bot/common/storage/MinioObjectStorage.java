package com.nnm.bot.common.storage;

import io.minio.Result;
import io.minio.StatObjectResponse;
import io.minio.messages.Item;
import cn.hutool.core.lang.Assert;
import io.minio.CopyObjectArgs;
import io.minio.CopySource;
import io.minio.GetObjectArgs;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.ListObjectsArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.StatObjectArgs;
import io.minio.errors.ErrorResponseException;
import io.minio.errors.InvalidResponseException;
import io.minio.errors.ServerException;
import io.minio.http.Method;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.stereotype.Service;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicInteger;

/** 通过共享 MinIO 客户端执行限流的对象存储操作。 */
@Service
public class MinioObjectStorage implements ObjectStorage {

    /** 使用与 SDK 共用的连接池和超时配置。 */
    @Resource
    private MinioClient objectStorageClient;
    /** 在接收方可访问的地址上签发下载链接。 */
    @Resource
    private MinioClient objectStorageDownloadClient;
    /** 提供 bucket、键校验与并发上限。 */
    @Resource
    private ObjectStorageProperties objectStorageProperties;
    /** 公平信号量限制进程内的同步存储请求数。 */
    private Semaphore permits;

    /** 根据配置初始化请求许可数。 */
    @PostConstruct
    void initialize() {
        permits = new Semaphore(objectStorageProperties.getMaxConcurrentRequests(), true);
    }

    /**
     * 返回{@code put}。
     *
     * @param objectId 对象标识
     * @param inputStream 供本次操作读取的输入源
     * @param size 本次处理的数据规模
     * @param contentType 内容类型
     * @return {@code put}文本
     * @throws IOException 发生读取、写入或传输错误
     */
    @Override
    public String put(String objectId, InputStream inputStream, long size, String contentType) throws IOException {
        validateId(objectId);
        Assert.notNull(inputStream, "Object input is required");
        Assert.isTrue(size >= 0, "Object size cannot be negative");
        return execute("put", () -> {
            // 限制 multipart part 为 5 MiB，避免 SDK 对大文件使用过大的内存缓冲。
            objectStorageClient.putObject(PutObjectArgs.builder().bucket(objectStorageProperties.getBucket())
                .object(objectId).stream(inputStream, size, 5L * 1024 * 1024).contentType(contentType).build());
            return objectId;
        });
    }

    /**
     * 读取对象元数据，供下载前获取类型、大小和有效期。
     *
     * @param objectId 对象标识
     * @return 匹配到的结果，找不到时为空
     */
    @Override
    public Optional<StoredObject> stat(String objectId) {
        validateId(objectId);
        return execute("stat", () -> {
            try {
                StatObjectResponse statObjectResponse = objectStorageClient.statObject(
                    StatObjectArgs.builder().bucket(objectStorageProperties.getBucket()).object(objectId).build());
                return Optional
                    .of(new StoredObject(objectId, statObjectResponse.size(), statObjectResponse.contentType()));
            } catch (ErrorResponseException exception) {
                // bucket 缺失、403、网络错误不能伪装成附件不存在。
                if ("NoSuchKey".equals(exception.errorResponse().code())
                    || "NoSuchObject".equals(exception.errorResponse().code())) {
                    return Optional.empty();
                }
                throw exception;
            }
        });
    }

    /**
     * 打开输入流。
     *
     * @param objectId 对象标识
     * @return 供调用方继续使用并关闭的流
     * @throws IOException 发生读取、写入或传输错误
     */
    @Override
    public InputStream open(String objectId) throws IOException {
        return open(objectId, null, null);
    }

    /** {@inheritDoc} 不遍历子目录，也不逐个发起元数据请求。 */
    @Override
    public List<ObjectEntry> listDirectory(String prefix) {
        validateId(prefix);
        Assert.isTrue(prefix.endsWith("/"), "Listing requires a directory prefix");
        return execute("list", () -> {
            List<ObjectEntry> entries = new ArrayList<>();
            for (Result<Item> result : objectStorageClient.listObjects(ListObjectsArgs.builder()
                .bucket(objectStorageProperties.getBucket()).prefix(prefix).recursive(false).build())) {
                Item item = result.get();
                if (!item.isDir())
                    entries.add(new ObjectEntry(item.objectName(), item.size(), item.lastModified().toInstant()));
            }
            return List.copyOf(entries);
        });
    }

    /**
     * 打开指定的对象字节区间供流式读取。
     *
     * @param objectId 对象标识
     * @param offset 开始读取的偏移量
     * @param length 待处理数据的长度
     * @return 供调用方继续使用并关闭的流
     * @throws IOException 发生读取、写入或传输错误
     */
    @Override
    public InputStream openRange(String objectId, long offset, long length) throws IOException {
        Assert.isTrue(offset >= 0 && length > 0, "Object range must be nonempty and nonnegative");
        return open(objectId, offset, length);
    }

    /**
     * 为已存储对象生成限时下载地址。
     *
     * @param objectId 对象标识
     * @param validity 本次操作使用的{@code validity}
     * @param fileName 文件名
     * @return URI
     */
    @Override
    public URI signDownload(String objectId, Duration validity, String fileName) {
        validateId(objectId);
        Assert.notNull(validity, "Download link validity is required");
        long seconds = validity.toSeconds();
        Assert.isTrue(seconds > 0 && seconds <= Duration.ofDays(7).toSeconds(),
            "Download link validity must be between one second and seven days");
        Assert.notBlank(fileName, "Download name is required");
        Assert.isTrue(fileName.codePoints().noneMatch(Character::isISOControl),
            "Download name contains control characters");
        String disposition =
            ContentDisposition.attachment().filename(fileName, StandardCharsets.UTF_8).build().toString();
        return execute("sign-download",
            () -> URI.create(objectStorageDownloadClient.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
                .method(Method.GET).bucket(objectStorageProperties.getBucket()).object(objectId).expiry((int)seconds)
                .extraQueryParams(Map.of("response-content-disposition", disposition)).build())));
    }

    /**
     * 打开输入流。
     *
     * @param objectId 对象标识
     * @param offset 开始读取的偏移量
     * @param length 待处理数据的长度
     * @return 供调用方继续使用并关闭的流
     * @throws IOException 发生读取、写入或传输错误
     */
    private InputStream open(String objectId, Long offset, Long length) throws IOException {
        validateId(objectId);
        acquire();
        try {
            io.minio.GetObjectArgs.Builder args =
                GetObjectArgs.builder().bucket(objectStorageProperties.getBucket()).object(objectId);
            if (offset != null)
                args.offset(offset).length(length);
            InputStream input = objectStorageClient.getObject(args.build());
            // permit 与响应流同生命周期，不能在返回流时就释放，也不能靠 ThreadLocal 传播。
            return new FilterInputStream(input) {
                private boolean closed;

                /**
                 * 释放MinIO对象存储持有的资源。
                 *
                 * @throws IOException 发生读取、写入或传输错误
                 */
                @Override
                public void close() throws IOException {
                    if (!closed) {
                        closed = true;
                        try {
                            super.close();
                        } finally {
                            permits.release();
                        }
                    }
                }
            };
        } catch (Exception exception) {
            permits.release();
            throw failure("get", exception);
        }
    }

    /**
     * 处理{@code copy}相关状态。
     *
     * @param sourceId 来源标识
     * @param targetId 目标标识
     */
    @Override
    public void copy(String sourceId, String targetId) {
        validateId(sourceId);
        validateId(targetId);
        execute("copy", () -> {
            objectStorageClient
                .copyObject(CopyObjectArgs.builder().bucket(objectStorageProperties.getBucket()).object(targetId)
                    .source(CopySource.builder().bucket(objectStorageProperties.getBucket()).object(sourceId).build())
                    .build());
            return null;
        });
    }

    /**
     * 删除MinIO对象存储。
     *
     * @param objectId 对象标识
     */
    @Override
    public void delete(String objectId) {
        validateId(objectId);
        execute("delete", () -> {
            objectStorageClient.removeObject(
                RemoveObjectArgs.builder().bucket(objectStorageProperties.getBucket()).object(objectId).build());
            return null;
        });
    }

    /**
     * 扫描并删除达到清理条件的对象。
     *
     * @param prefix 前缀
     * @param cutoff 本次操作使用的截止点
     * @return {@code delete}已过期
     */
    @Override
    public int deleteExpired(String prefix, Instant cutoff) {
        validateId(prefix);
        Assert.isTrue(prefix.endsWith("/"), "Cleanup requires a directory prefix");
        Assert.notNull(cutoff, "Cleanup cutoff is required");
        AtomicInteger deleted = new AtomicInteger();
        for (int attempt = 1;; attempt++) {
            try {
                return execute("cleanup", () -> {
                    // 已有对象删除成功时不重试整次清理，避免重复计数；下次定时任务会继续清理。
                    for (Result<Item> result : objectStorageClient.listObjects(ListObjectsArgs.builder()
                        .bucket(objectStorageProperties.getBucket()).prefix(prefix).recursive(true).build())) {
                        Item item = result.get();
                        if (!item.isDir() && item.lastModified().toInstant().isBefore(cutoff)) {
                            objectStorageClient.removeObject(RemoveObjectArgs.builder()
                                .bucket(objectStorageProperties.getBucket()).object(item.objectName()).build());
                            deleted.incrementAndGet();
                        }
                    }
                    return deleted.get();
                });
            } catch (ObjectStorageException failure) {
                if (deleted.get() > 0 || attempt >= objectStorageProperties.getCleanupMaxAttempts()
                    || !retryableCleanup(failure.getCause())) {
                    throw failure;
                }
                try {
                    // permit 已由 execute 释放；仅对幂等的过期清理进行有界重试。
                    Thread.sleep(objectStorageProperties.getCleanupRetryDelay().toMillis());
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    failure.addSuppressed(interrupted);
                    throw failure;
                }
            }
        }
    }

    /**
     * 检查可重试清理是否满足条件。
     *
     * @param cause 提供底层诊断的原始异常
     * @return 检查通过时返回 true
     */
    private boolean retryableCleanup(Throwable cause) {
        return cause instanceof IOException || cause instanceof InvalidResponseException
            || cause instanceof ServerException
            || cause instanceof ErrorResponseException error && error.response().code() >= 500;
    }

    /**
     * 校验标识。
     *
     * @param objectId 对象标识
     */
    static void validateId(String objectId) {
        Assert.isTrue(objectId != null && objectId.length() <= 1024 && objectId.matches("[A-Za-z0-9][A-Za-z0-9._/-]*")
            && !objectId.contains("//"), "Object ID must be a relative S3 key, not a URL or filesystem path");
        for (String segment : objectId.split("/")) {
            Assert.isTrue(!".".equals(segment) && !"..".equals(segment), "Object ID cannot contain traversal segments");
        }
    }

    /** 获取对象存储操作的并发名额。 */
    private void acquire() {
        try {
            permits.acquire();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw failure("acquire", exception);
        }
    }

    /**
     * 执行T。
     *
     * @param operation 操作
     * @param call {@code call}
     * @return T
     */
    private <T> T execute(String operation, StorageCall<T> call) {
        acquire();
        try {
            return call.run();
        } catch (Exception exception) {
            throw failure(operation, exception);
        } finally {
            permits.release();
        }
    }

    /**
     * 将底层 SDK 异常转换为对象存储操作失败。
     *
     * @param operation 操作
     * @param cause 提供底层诊断的原始异常
     * @return 对象存储异常
     */
    private ObjectStorageException failure(String operation, Exception cause) {
        return new ObjectStorageException("对象存储操作失败: " + operation, cause);
    }

    @FunctionalInterface
    private interface StorageCall<T> {
        /**
         * 返回{@code run}。
         *
         * @return T
         * @throws Exception 底层操作失败且无法在本层恢复
         */
        T run() throws Exception;
    }
}
