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
    private ObjectStorageProperties properties;
    /** 公平信号量限制进程内的同步存储请求数。 */
    private Semaphore permits;

    /** 根据配置初始化请求许可数。 */
    @PostConstruct
    void initialize() {
        permits = new Semaphore(properties.getMaxConcurrentRequests(), true);
    }

    @Override
    public String put(String objectId, InputStream input, long size, String contentType) throws IOException {
        validateId(objectId);
        Assert.notNull(input, "Object input is required");
        Assert.isTrue(size >= 0, "Object size cannot be negative");
        return execute("put", () -> {
            // 限制 multipart part 为 5 MiB，避免 SDK 对大文件使用过大的内存缓冲。
            objectStorageClient.putObject(PutObjectArgs.builder().bucket(properties.getBucket()).object(objectId)
                .stream(input, size, 5L * 1024 * 1024).contentType(contentType).build());
            return objectId;
        });
    }

    @Override
    public Optional<StoredObject> stat(String objectId) {
        validateId(objectId);
        return execute("stat", () -> {
            try {
                StatObjectResponse result = objectStorageClient
                    .statObject(StatObjectArgs.builder().bucket(properties.getBucket()).object(objectId).build());
                return Optional.of(new StoredObject(objectId, result.size(), result.contentType()));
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

    @Override
    public InputStream open(String objectId) throws IOException {
        return open(objectId, null, null);
    }

    @Override
    public InputStream openRange(String objectId, long offset, long length) throws IOException {
        Assert.isTrue(offset >= 0 && length > 0, "Object range must be nonempty and nonnegative");
        return open(objectId, offset, length);
    }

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
                .method(Method.GET).bucket(properties.getBucket()).object(objectId).expiry((int)seconds)
                .extraQueryParams(Map.of("response-content-disposition", disposition)).build())));
    }

    private InputStream open(String objectId, Long offset, Long length) throws IOException {
        validateId(objectId);
        acquire();
        try {
            io.minio.GetObjectArgs.Builder args =
                GetObjectArgs.builder().bucket(properties.getBucket()).object(objectId);
            if (offset != null)
                args.offset(offset).length(length);
            InputStream input = objectStorageClient.getObject(args.build());
            // permit 与响应流同生命周期，不能在返回流时就释放，也不能靠 ThreadLocal 传播。
            return new FilterInputStream(input) {
                private boolean closed;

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

    @Override
    public void copy(String sourceId, String targetId) {
        validateId(sourceId);
        validateId(targetId);
        execute("copy", () -> {
            objectStorageClient.copyObject(CopyObjectArgs.builder().bucket(properties.getBucket()).object(targetId)
                .source(CopySource.builder().bucket(properties.getBucket()).object(sourceId).build()).build());
            return null;
        });
    }

    @Override
    public void delete(String objectId) {
        validateId(objectId);
        execute("delete", () -> {
            objectStorageClient
                .removeObject(RemoveObjectArgs.builder().bucket(properties.getBucket()).object(objectId).build());
            return null;
        });
    }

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
                        .bucket(properties.getBucket()).prefix(prefix).recursive(true).build())) {
                        Item item = result.get();
                        if (!item.isDir() && item.lastModified().toInstant().isBefore(cutoff)) {
                            objectStorageClient.removeObject(RemoveObjectArgs.builder().bucket(properties.getBucket())
                                .object(item.objectName()).build());
                            deleted.incrementAndGet();
                        }
                    }
                    return deleted.get();
                });
            } catch (ObjectStorageException failure) {
                if (deleted.get() > 0 || attempt >= properties.getCleanupMaxAttempts()
                    || !retryableCleanup(failure.getCause())) {
                    throw failure;
                }
                try {
                    // permit 已由 execute 释放；仅对幂等的过期清理进行有界重试。
                    Thread.sleep(properties.getCleanupRetryDelay().toMillis());
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    failure.addSuppressed(interrupted);
                    throw failure;
                }
            }
        }
    }

    private boolean retryableCleanup(Throwable cause) {
        return cause instanceof IOException || cause instanceof InvalidResponseException
            || cause instanceof ServerException
            || cause instanceof ErrorResponseException error && error.response().code() >= 500;
    }

    static void validateId(String objectId) {
        Assert.isTrue(objectId != null && objectId.length() <= 1024 && objectId.matches("[A-Za-z0-9][A-Za-z0-9._/-]*")
            && !objectId.contains("//"), "Object ID must be a relative S3 key, not a URL or filesystem path");
        for (String segment : objectId.split("/")) {
            Assert.isTrue(!".".equals(segment) && !"..".equals(segment), "Object ID cannot contain traversal segments");
        }
    }

    private void acquire() {
        try {
            permits.acquire();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw failure("acquire", exception);
        }
    }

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

    private ObjectStorageException failure(String operation, Exception cause) {
        return new ObjectStorageException("对象存储操作失败: " + operation, cause);
    }

    @FunctionalInterface
    private interface StorageCall<T> {
        T run() throws Exception;
    }
}
