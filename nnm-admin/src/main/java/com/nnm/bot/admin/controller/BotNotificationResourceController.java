package com.nnm.bot.admin.controller;

import com.nnm.bot.admin.pojo.vo.bot.notification.BotNotificationResourceVO;
import com.nnm.bot.admin.controller.assembler.bot.AdminBotNotificationViewAssembler;
import java.io.InputStream;
import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import com.nnm.bot.admin.pojo.dto.bot.notification.BotNotificationResourceDTO;
import com.nnm.bot.common.response.ApiResponse;
import com.nnm.bot.core.mq.message.notification.NotificationResource;
import com.nnm.bot.core.channel.notification.store.NotificationResourceStorage;
import jakarta.annotation.Resource;
import java.io.IOException;
import java.util.UUID;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** 提供通知附件的受限上传、预览和清理接口。 */
@RestController
@RequestMapping("/api/admin/bot-notification-resources")
public class BotNotificationResourceController {
    @Resource
    private NotificationResourceStorage notificationResourceStorage;

    /**
     * 返回上传。
     *
     * @param file 文件
     * @return 包含机器人通知资源VO的响应
     * @throws IOException 发生读取、写入或传输错误
     */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @SaCheckPermission("bot:notification:upload")
    public ApiResponse<BotNotificationResourceVO> upload(@RequestPart("file") MultipartFile file) throws IOException {
        try (InputStream inputStream = file.getInputStream()) {
            NotificationResource notificationResource =
                notificationResourceStorage.upload(StpUtil.getLoginIdAsLong(), inputStream, file.getSize());
            return ApiResponse
                .ok(AdminBotNotificationViewAssembler.toBotNotificationResourceVO(new BotNotificationResourceDTO(
                    notificationResource.id(), notificationResource.contentType(), notificationResource.size(),
                    notificationResource.width(), notificationResource.height(), notificationResource.expiresAt())));
        }
    }

    /**
     * 返回图像。
     *
     * @param id 目标机器人通知资源的标识
     * @return 包含输入流资源的响应
     * @throws IOException 发生读取、写入或传输错误
     */
    @PostMapping("/{id}")
    @SaCheckPermission("bot:notification:preview")
    public ResponseEntity<InputStreamResource> image(@PathVariable UUID id) throws IOException {
        long owner = StpUtil.getLoginIdAsLong();
        NotificationResource resource = notificationResourceStorage.owned(owner, id);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(resource.contentType()))
            .contentLength(resource.size()).cacheControl(CacheControl.noStore())
            .header("X-Content-Type-Options", "nosniff")
            .body(new InputStreamResource(notificationResourceStorage.openOwned(owner, id)));
    }

    /**
     * 删除机器人通知资源。
     *
     * @param id 目标机器人通知资源的标识
     * @return 本次操作的响应状态
     */
    @PostMapping("/{id}/delete")
    @SaCheckPermission("bot:notification:upload")
    public ApiResponse<Void> delete(@PathVariable UUID id) {
        notificationResourceStorage.deleteOwned(StpUtil.getLoginIdAsLong(), id);
        return ApiResponse.ok();
    }
}
