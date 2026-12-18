package com.nnm.bot.core.channel.notification.store;

import java.io.OutputStream;
import java.util.Iterator;
import com.nnm.bot.core.channel.notification.constant.NotificationConstants.ImageFormat;
import com.nnm.bot.core.channel.notification.constant.NotificationConstants.ResourceErrorCode;
import com.nnm.bot.common.storage.ObjectStorage;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.core.mq.message.notification.NotificationResource;
import com.nnm.bot.core.mq.message.notification.NotificationResourceManifest;
import com.nnm.bot.core.config.BotNotificationProperties;
import com.nnm.bot.core.config.ReplyProperties;
import com.nnm.bot.core.plugin.api.CommandAttachment;
import io.github.rdt.state.SharedStateStore;
import jakarta.annotation.Resource;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import org.springframework.stereotype.Service;
import lombok.extern.slf4j.Slf4j;

/** 草稿按用户授权，任务按不可变 manifest 读取；过期对象统一回收，包括提交失败和进程崩溃。 */
@Service
@Slf4j
public class NotificationResourceStorage {
    private static final String DRAFTS = "bot/notifications/drafts/";
    private static final String JOBS = "bot/notifications/jobs/";
    @Resource
    private ObjectStorage objectStorage;
    @Resource
    private SharedStateStore sharedStateStore;
    @Resource
    private ReplyProperties replyProperties;
    @Resource
    private BotNotificationProperties botNotificationProperties;

    /**
     * 返回上传。
     *
     * @param owner 持有者
     * @param inputStream 供本次操作读取的输入源
     * @param size 本次处理的数据规模
     * @return 通知资源
     * @throws IOException 发生读取、写入或传输错误
     */
    public NotificationResource upload(long owner, InputStream inputStream, long size) throws IOException {
        BusinessAssert.isTrue(size > 0 && size <= replyProperties.getMaxImageBytes(),
            ResourceErrorCode.IMAGE_SIZE_INVALID);
        UUID id = UUID.randomUUID();
        Path root = Files.createTempDirectory("nnm-notification-upload-");
        Path path = root.resolve("image");
        String objectId = DRAFTS + id;
        boolean objectMayExist = false;
        Throwable primary = null;
        try {
            copyBounded(inputStream, path, size);
            String contentType;
            int width;
            int height;
            try (ImageInputStream image = ImageIO.createImageInputStream(path.toFile())) {
                Iterator<ImageReader> readers = ImageIO.getImageReaders(image);
                BusinessAssert.isTrue(readers.hasNext(), ResourceErrorCode.IMAGE_UNREADABLE);
                ImageReader imageReader = readers.next();
                try {
                    imageReader.setInput(image, true, true);
                    ImageFormat format = ImageFormat.fromCode(imageReader.getFormatName());
                    BusinessAssert.isTrue(format != null, ResourceErrorCode.IMAGE_FORMAT_UNSUPPORTED);
                    width = imageReader.getWidth(0);
                    height = imageReader.getHeight(0);
                    BusinessAssert.isTrue(
                        width > 0 && height > 0 && (long)width * height <= replyProperties.getMaxImagePixels(),
                        ResourceErrorCode.IMAGE_PIXELS_INVALID);
                    contentType = format.getContentType();
                } finally {
                    imageReader.dispose();
                }
            }
            try (InputStream file = Files.newInputStream(path)) {
                objectMayExist = true;
                objectStorage.put(objectId, file, size, contentType);
                NotificationResource notificationResource = new NotificationResource(id, owner, objectId, contentType,
                    size, width, height, Instant.now().plus(botNotificationProperties.resourceRetention()));
                sharedStateStore.put(key(id), notificationResource, botNotificationProperties.resourceRetention());
                return notificationResource;
            }
        } catch (RuntimeException | IOException failure) {
            primary = failure;
            if (objectMayExist) {
                try {
                    objectStorage.delete(objectId);
                } catch (RuntimeException cleanup) {
                    failure.addSuppressed(cleanup);
                }
            }
            throw failure;
        } finally {
            try {
                Files.deleteIfExists(path);
                Files.deleteIfExists(root);
            } catch (IOException cleanup) {
                if (primary != null)
                    primary.addSuppressed(cleanup);
                else
                    throw cleanup;
            }
        }
    }

    /**
     * 返回归当前方持有。
     *
     * @param owner 持有者
     * @param id 当前业务对象的唯一标识
     * @return 通知资源
     */
    public NotificationResource owned(long owner, UUID id) {
        NotificationResource resource =
            sharedStateStore.<NotificationResource>get(key(id), NotificationResource.class).orElse(null);
        BusinessAssert.isTrue(
            resource != null && resource.ownerId() == owner && Instant.now().isBefore(resource.expiresAt()),
            ResourceErrorCode.IMAGE_RESOURCE_UNAVAILABLE);
        return resource;
    }

    /**
     * 打开归当前方持有。
     *
     * @param owner 持有者
     * @param id 当前业务对象的唯一标识
     * @return 供调用方继续使用并关闭的流
     * @throws IOException 发生读取、写入或传输错误
     */
    public InputStream openOwned(long owner, UUID id) throws IOException {
        return objectStorage.open(owned(owner, id).objectId());
    }

    /**
     * 删除归当前方持有。
     *
     * @param owner 持有者
     * @param id 当前业务对象的唯一标识
     */
    public void deleteOwned(long owner, UUID id) {
        NotificationResource resource = owned(owner, id);
        objectStorage.delete(resource.objectId());
        sharedStateStore.evict(key(id));
    }

    /**
     * 返回保留。
     *
     * @param owner 持有者
     * @param submission 提交
     * @param ids 标识集合
     * @param expiry 本次操作使用的过期时间
     * @return 通知资源清单
     */
    public NotificationResourceManifest retain(long owner, UUID submission, Collection<UUID> ids, Instant expiry) {
        BusinessAssert.isTrue(
            expiry.isAfter(Instant.now())
                && !expiry.isAfter(Instant.now().plus(botNotificationProperties.maxScheduleDelay())
                    .plus(botNotificationProperties.resourceRetention())),
            ResourceErrorCode.RESOURCE_RETENTION_INVALID);
        LinkedHashMap<UUID, NotificationResource> resources = new LinkedHashMap<UUID, NotificationResource>();
        ids.forEach(id -> resources.put(id, owned(owner, id)));
        LinkedHashMap<UUID, NotificationResource> retained = new LinkedHashMap<UUID, NotificationResource>();
        try {
            resources.forEach((id, resource) -> {
                String objectId = JOBS + submission + "/" + id;
                objectStorage.copy(resource.objectId(), objectId);
                retained.put(id, new NotificationResource(id, owner, objectId, resource.contentType(), resource.size(),
                    resource.width(), resource.height(), expiry));
            });
        } catch (RuntimeException failure) {
            retained.values().forEach(resource -> {
                try {
                    objectStorage.delete(resource.objectId());
                } catch (RuntimeException cleanup) {
                    failure.addSuppressed(cleanup);
                }
            });
            throw failure;
        }
        return new NotificationResourceManifest(submission, retained, expiry);
    }

    /**
     * 返回草稿资源。
     *
     * @param owner 持有者
     * @param ids 标识集合
     * @return 通知资源清单
     */
    public NotificationResourceManifest drafts(long owner, Collection<UUID> ids) {
        Map<UUID, NotificationResource> resources = new LinkedHashMap<>();
        ids.forEach(id -> resources.put(id, owned(owner, id)));
        Instant expiresAt = resources.values().stream().map(NotificationResource::expiresAt).min(Instant::compareTo)
            .orElseGet(() -> Instant.now().plus(botNotificationProperties.resourceRetention()));
        return new NotificationResourceManifest(UUID.randomUUID(), resources, expiresAt);
    }

    /**
     * materialize命令附件。
     *
     * @param manifest 清单
     * @param id 当前业务对象的唯一标识
     * @return 命令附件
     */
    public CommandAttachment materialize(NotificationResourceManifest manifest, UUID id) {
        NotificationResource resource = manifest.resources().get(id);
        BusinessAssert.isTrue(resource != null && Instant.now().isBefore(manifest.expiresAt()),
            ResourceErrorCode.TASK_RESOURCE_UNAVAILABLE);
        try {
            Path root = Files.createTempDirectory("nnm-notification-delivery-");
            Path file = root.resolve("image");
            try (InputStream input = objectStorage.open(resource.objectId())) {
                copyBounded(input, file, resource.size());
                return CommandAttachment.temporaryFile("notification-" + id, resource.contentType(), file, root);
            } catch (IOException | RuntimeException exception) {
                try {
                    Files.deleteIfExists(file);
                    Files.deleteIfExists(root);
                } catch (IOException cleanup) {
                    exception.addSuppressed(cleanup);
                }
                throw exception;
            }
        } catch (IOException exception) {
            throw new UncheckedIOException("读取跨节点通知图片失败", exception);
        }
    }

    /** 分别回收两个对象存储前缀，最后把清理失败交给分布式调度器记录。 */
    public void deleteExpired() {
        Instant cutoff = Instant.now().minus(botNotificationProperties.resourceRetention());
        RuntimeException draftCleanupFailure = null;
        try {
            objectStorage.deleteExpired(DRAFTS, cutoff);
        } catch (RuntimeException failure) {
            draftCleanupFailure = failure;
        }
        try {
            objectStorage.deleteExpired(JOBS, cutoff.minus(botNotificationProperties.maxScheduleDelay()));
        } catch (RuntimeException failure) {
            if (draftCleanupFailure == null)
                throw failure;
            if (draftCleanupFailure != failure)
                draftCleanupFailure.addSuppressed(failure);
        }
        if (draftCleanupFailure != null)
            throw draftCleanupFailure;
    }

    /**
     * 复制有界。
     *
     * @param input 供本次操作读取的输入源
     * @param target 目标
     * @param expected 预期
     * @throws IOException 发生读取、写入或传输错误
     */
    private void copyBounded(InputStream input, Path target, long expected) throws IOException {
        if (expected < 1 || expected > replyProperties.getMaxImageBytes())
            throw new IOException("Invalid notification image size");
        try (OutputStream outputStream = Files.newOutputStream(target)) {
            byte[] buffer = new byte[8192];
            long copied = 0;
            int count;
            while ((count = input.read(buffer)) != -1) {
                copied += count;
                if (copied > expected)
                    throw new IOException("Notification image exceeds its declared size");
                outputStream.write(buffer, 0, count);
            }
            if (copied != expected)
                throw new IOException("Incomplete notification image");
        }
    }

    /**
     * 提供对象在相应命名空间下的键。
     *
     * @param id 当前业务对象的唯一标识
     * @return 对象在相应命名空间下的键
     */
    private String key(UUID id) {
        return "notification-resource:" + id;
    }
}
