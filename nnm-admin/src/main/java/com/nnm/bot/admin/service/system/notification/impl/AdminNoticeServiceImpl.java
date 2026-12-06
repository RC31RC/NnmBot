package com.nnm.bot.admin.service.system.notification.impl;

import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.admin.constant.AdminNoticeErrorCode;
import cn.dev33.satoken.stp.StpUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nnm.bot.admin.config.AdminNoticeProperties;
import com.nnm.bot.admin.pojo.dto.system.notification.AdminTaskPreviewMetadataDTO;
import com.nnm.bot.admin.pojo.dto.system.notification.AdminNoticePublishDTO;
import com.nnm.bot.admin.pojo.entity.system.AdminNotice;
import com.nnm.bot.admin.pojo.entity.system.SysUser;
import com.nnm.bot.admin.pojo.vo.system.notification.AdminNoticeVO;
import com.nnm.bot.admin.repository.system.AdminNoticeRepository;
import com.nnm.bot.admin.repository.system.SysUserRepository;
import com.nnm.bot.admin.service.system.notification.AdminNoticeService;
import com.nnm.bot.common.response.PageResult;
import com.nnm.bot.core.task.constant.TaskConstants.AdminTaskStatus;
import com.nnm.bot.core.task.pojo.dto.AdminTaskDTO;
import com.nnm.bot.core.task.event.AdminTaskFinishedEvent;
import com.nnm.bot.common.validation.BusinessAssert;
import jakarta.annotation.Resource;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 任务结束时生成每位有权管理员的消息；预览消息以预览到期时间为上限。 */
@Slf4j
@Service
public class AdminNoticeServiceImpl implements AdminNoticeService {
    private static final int MAX_HISTORY_PAGE_SIZE = 100;
    private static final String OFFICIAL_APPLY_TASK = "WARFRAME_OFFICIAL_APPLY:";
    private static final String OFFICIAL_REFRESH_ALL_TASK = "WARFRAME_OFFICIAL_REFRESH_ALL:";
    private static final String OFFICIAL_REFRESH_TASK = "WARFRAME_OFFICIAL_REFRESH:";
    @Resource
    private AdminNoticeRepository adminNoticeRepository;
    @Resource
    private SysUserRepository users;
    @Resource
    private AdminNoticeProperties adminNoticeProperties;
    @Resource
    private ObjectMapper jsonObjectMapper;

    /**
     * list后台通知。
     *
     * @param userId 后台用户标识
     * @return 匹配到的后台通知VO列表
     */
    @Override
    @Transactional(readOnly = true)
    public List<AdminNoticeVO> list(long userId) {
        return adminNoticeRepository.findTop100ByRecipientIdAndExpiresAtAfterOrderByCreatedAtDesc(userId, Instant.now())
            .stream().filter(notice -> notice.getRequiredPermission() == null
                || StpUtil.hasPermission(notice.getRequiredPermission()))
            .map(this::view).toList();
    }

    /**
     * 提供匹配到的历史记录。
     *
     * @param userId 后台用户标识
     * @param current 当前
     * @param size 本次处理的数据规模
     * @return 匹配到的历史记录
     */
    @Override
    @Transactional(readOnly = true)
    public PageResult<AdminNoticeVO> history(long userId, int current, int size) {
        BusinessAssert.isTrue(current > 0 && size > 0 && size <= MAX_HISTORY_PAGE_SIZE,
            AdminNoticeErrorCode.HISTORY_PAGE_INVALID);
        List<AdminNoticeVO> visible =
            adminNoticeRepository.findByRecipientIdAndExpiresAtAfterOrderByCreatedAtDesc(userId, Instant.now()).stream()
                .filter(notice -> notice.getRequiredPermission() == null
                    || StpUtil.hasPermission(notice.getRequiredPermission()))
                .map(this::view).toList();
        long start = ((long)current - 1) * size;
        if (start >= visible.size())
            return PageResult.of(List.of(), current, size, visible.size());
        int from = (int)start;
        return PageResult.of(visible.subList(from, Math.min(from + size, visible.size())), current, size,
            visible.size());
    }

    /**
     * 发布后台通知。
     *
     * @param publisherId 发布方标识
     * @param adminNoticePublish 后台通知{@code Publish}
     */
    @Override
    @Transactional
    public void publish(long publisherId, AdminNoticePublishDTO adminNoticePublish) {
        Instant now = Instant.now();
        BusinessAssert.isTrue(
            adminNoticePublish.expiresAt().isAfter(now)
                && !adminNoticePublish.expiresAt().isAfter(now.plus(adminNoticeProperties.getMaxManualRetention())),
            AdminNoticeErrorCode.INVALID_EXPIRY);
        String title = CharSequenceUtil.trim(adminNoticePublish.title());
        String content = CharSequenceUtil.trim(adminNoticePublish.content());
        BusinessAssert.isTrue(CharSequenceUtil.isNotEmpty(title) && CharSequenceUtil.isNotEmpty(content),
            AdminNoticeErrorCode.CONTENT_REQUIRED);
        List<AdminNotice> batch = new ArrayList<>();
        for (SysUser user : users.findAll()) {
            if (admin(user)) {
                AdminNotice notice = base(user.getId(), title, content, now, adminNoticePublish.expiresAt());
                notice.setPublisherId(publisherId);
                batch.add(notice);
            }
        }
        adminNoticeRepository.saveAll(batch);
    }

    /** 由任务线程广播终态；不读取或传递 Web/Sa-Token 的线程上下文。 */
    @EventListener
    @Transactional
    public void taskFinished(AdminTaskFinishedEvent finished) {
        AdminTaskDTO event = finished.event();
        if (event.status() != AdminTaskStatus.COMPLETED && event.status() != AdminTaskStatus.FAILED
            && event.status() != AdminTaskStatus.CANCELLED)
            return;
        AdminTaskPreviewMetadataDTO adminTaskPreviewMetadata = previewMetadata(event.result());
        String previewId = text(adminTaskPreviewMetadata.id());
        String dataset = text(adminTaskPreviewMetadata.dataset());
        String expires = text(adminTaskPreviewMetadata.expiresAt());
        Instant now = Instant.now();
        Instant expiresAt = now.plus(adminNoticeProperties.getTaskHistoryRetention());
        if (previewId != null && expires != null) {
            try {
                expiresAt = Instant.parse(expires);
            } catch (RuntimeException invalid) {
                log.warn("预览时间异常, taskId={}", event.taskId(), invalid);
            }
        }
        if (!expiresAt.isAfter(now))
            return;
        List<AdminNotice> batch = new ArrayList<>();
        String permission = finished.requiredPermission();
        for (SysUser user : users.findAll()) {
            if (!admin(user) || !allowed(user, permission))
                continue;
            String sourceKey = "task:" + event.taskId() + ":" + user.getId();
            if (adminNoticeRepository.existsBySourceKey(sourceKey))
                continue;
            AdminNotice notice = base(user.getId(), taskTitle(event.taskType()), event.message(), now, expiresAt);
            notice.setSourceKey(sourceKey);
            notice.setRequiredPermission(permission);
            notice.setTaskId(event.taskId().toString());
            notice.setTaskType(event.taskType());
            notice.setTaskStatus(event.status().name());
            notice.setPreviewId(previewId);
            notice.setPreviewDataset(dataset);
            batch.add(notice);
        }
        adminNoticeRepository.saveAll(batch);
    }

    /**
     * 处理关闭相关状态。
     *
     * @param userId 后台用户标识
     * @param id 目标后台通知的标识
     */
    @Override
    @Transactional
    public void dismiss(long userId, String id) {
        adminNoticeRepository.deleteByIdAndRecipientId(id, userId);
    }

    /**
     * 处理关闭全部相关状态。
     *
     * @param userId 后台用户标识
     */
    @Override
    @Transactional
    public void dismissAll(long userId) {
        adminNoticeRepository.deleteByRecipientId(userId);
    }

    /**
     * 处理清理相关状态。
     *
     * @param now 执行本操作使用的当前时刻
     */
    @Override
    @Transactional
    public void cleanup(Instant now) {
        adminNoticeRepository.deleteByExpiresAtBefore(now);
    }

    /**
     * 返回展示视图。
     *
     * @param adminNotice 后台通知
     * @return 后台通知
     */
    private AdminNoticeVO view(AdminNotice adminNotice) {
        return new AdminNoticeVO(adminNotice.getId(), adminNotice.getTitle(), adminNotice.getContent(),
            adminNotice.getTaskId(), adminNotice.getTaskType(), adminNotice.getTaskStatus(), adminNotice.getPreviewId(),
            adminNotice.getPreviewDataset(), adminNotice.getCreatedAt(), adminNotice.getExpiresAt());
    }

    /**
     * 返回任务标题。
     *
     * @param type 类型
     * @return 任务标题文本
     */
    private static String taskTitle(String type) {
        if (type.startsWith(OFFICIAL_APPLY_TASK))
            return "Warframe 官方 JSON 采纳入库";
        if (type.startsWith(OFFICIAL_REFRESH_ALL_TASK))
            return "Warframe 官方数据全量刷新";
        if (type.startsWith(OFFICIAL_REFRESH_TASK))
            return "Warframe 官方数据单文件刷新";
        return type;
    }

    /**
     * 提供计算采用的基准值。
     *
     * @param recipientId 收件人标识
     * @param title 标题
     * @param content 内容
     * @param now 执行本操作使用的当前时刻
     * @param expiresAt 本次操作使用的截止时间
     * @return 计算采用的基准值
     */
    private static AdminNotice base(long recipientId, String title, String content, Instant now, Instant expiresAt) {
        AdminNotice notice = new AdminNotice();
        notice.setId(UUID.randomUUID().toString());
        notice.setRecipientId(recipientId);
        notice.setTitle(title);
        notice.setContent(content);
        notice.setCreatedAt(now);
        notice.setExpiresAt(expiresAt);
        return notice;
    }

    /**
     * 检查后台是否满足条件。
     *
     * @param user 用户
     * @return 检查通过时返回 true
     */
    private static boolean admin(SysUser user) {
        return user.isEnabled() && user.getRoles().stream().anyMatch(
            role -> role.isEnabled() && ("R_SUPER".equals(role.getCode()) || "R_ADMIN".equals(role.getCode())));
    }

    /**
     * 检查允许是否满足条件。
     *
     * @param user 用户
     * @param permission 权限
     * @return 检查通过时返回 true
     */
    private static boolean allowed(SysUser user, String permission) {
        return permission == null || user.getRoles().stream().filter(role -> role.isEnabled())
            .anyMatch(role -> "R_SUPER".equals(role.getCode()) || role.getPermissions().stream()
                .anyMatch(grant -> grant.isEnabled() && permission.equals(grant.getCode())));
    }

    /**
     * 预览元数据。
     *
     * @param value 本次操作接收的值
     * @return 后台任务预览元数据
     */
    private AdminTaskPreviewMetadataDTO previewMetadata(Object value) {
        if (value == null)
            return new AdminTaskPreviewMetadataDTO(null, null, null);
        try {
            return jsonObjectMapper.convertValue(value, AdminTaskPreviewMetadataDTO.class);
        } catch (IllegalArgumentException exception) {
            // 非预览类任务可能返回标量或列表，不能因此影响任务终态通知。
            log.debug("任务结果没有预览元信息", exception);
            return new AdminTaskPreviewMetadataDTO(null, null, null);
        }
    }

    /**
     * 用指定文字内容构造回复内容。
     *
     * @param value 本次操作接收的值
     * @return 文字内容
     */
    private static String text(String value) {
        return value == null || CharSequenceUtil.isBlank(value) ? null : CharSequenceUtil.trim(value);
    }
}
