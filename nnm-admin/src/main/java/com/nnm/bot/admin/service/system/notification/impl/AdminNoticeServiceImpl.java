package com.nnm.bot.admin.service.system.notification.impl;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.text.CharSequenceUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nnm.bot.admin.config.AdminNoticeProperties;
import com.nnm.bot.admin.constant.AdminNoticeChannel;
import com.nnm.bot.admin.constant.AdminNoticeErrorCode;
import com.nnm.bot.admin.pojo.dto.system.notification.AdminNoticeIndexDTO;
import com.nnm.bot.admin.pojo.dto.system.notification.AdminNoticePublishDTO;
import com.nnm.bot.admin.pojo.dto.system.notification.AdminTaskPreviewMetadataDTO;
import com.nnm.bot.admin.pojo.entity.system.AdminNotice;
import com.nnm.bot.admin.pojo.query.system.notification.AdminNoticeQuery;
import com.nnm.bot.admin.pojo.vo.system.notification.AdminNoticeInboxVO;
import com.nnm.bot.admin.pojo.vo.system.notification.AdminNoticeVO;
import com.nnm.bot.admin.repository.system.AdminNoticeRepository;
import com.nnm.bot.admin.repository.system.SysUserRepository;
import com.nnm.bot.admin.service.system.notification.AdminNoticePreviewProvider;
import com.nnm.bot.admin.service.system.notification.AdminNoticeService;
import com.nnm.bot.common.response.PageResult;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.core.task.constant.TaskConstants.AdminTaskStatus;
import com.nnm.bot.core.task.event.AdminTaskFinishedEvent;
import com.nnm.bot.core.task.pojo.dto.AdminTaskDTO;
import jakarta.annotation.Resource;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 任务结束时生成每位有权管理员的消息；预览消息以预览到期时间为上限。 */
@Slf4j
@Service
public class AdminNoticeServiceImpl implements AdminNoticeService {
    private static final int INBOX_PAGE_SIZE = 20;
    private static final String PREVIEW_PERMISSION = "warframe:game:view";
    private static final int MAX_HISTORY_PAGE_SIZE = 100;
    private static final String OFFICIAL_APPLY_TASK = "WARFRAME_OFFICIAL_APPLY:";
    private static final String OFFICIAL_REFRESH_ALL_TASK = "WARFRAME_OFFICIAL_REFRESH_ALL:";
    private static final String OFFICIAL_REFRESH_TASK = "WARFRAME_OFFICIAL_REFRESH:";

    /** 收件人提醒的轻量索引与分页正文。 */
    @Resource
    private AdminNoticeRepository adminNoticeRepository;
    /** 查询允许接收公告或任务信息的账号。 */
    @Resource
    private SysUserRepository sysUserRepository;
    /** 管理公告与任务消息的保留期限。 */
    @Resource
    private AdminNoticeProperties adminNoticeProperties;
    /** 提取异构任务结果中的预览元数据。 */
    @Resource
    private ObjectMapper objectMapper;

    /** 批量核实预览是否仍可处理，避免仅凭任务完成时的状态判断待办。 */
    @Resource
    private AdminNoticePreviewProvider adminNoticePreviewProvider;

    /** 分栏计数后各取一页，避免大量任务挤掉其他栏目的公告。 */
    @Override
    @Transactional(readOnly = true)
    public AdminNoticeInboxVO list(long userId) {
        Map<AdminNoticeChannel, List<String>> inbox = visibleInbox(userId);
        Map<AdminNoticeChannel, Integer> totals = new EnumMap<>(AdminNoticeChannel.class);
        Map<String, AdminNoticeChannel> page = new LinkedHashMap<>();
        inbox.forEach((channel, ids) -> {
            totals.put(channel, ids.size());
            ids.stream().limit(INBOX_PAGE_SIZE).forEach(id -> page.put(id, channel));
        });
        return new AdminNoticeInboxVO(readPage(page), totals);
    }

    /** 历史分页与顶部摘要使用同一收件人、权限和待办判定。 */
    @Override
    @Transactional(readOnly = true)
    public PageResult<AdminNoticeVO> history(long userId, AdminNoticeQuery query) {
        int current = Objects.requireNonNullElse(query.current(), 1);
        int size = Objects.requireNonNullElse(query.size(), INBOX_PAGE_SIZE);
        BusinessAssert.isTrue(current > 0 && size > 0 && size <= MAX_HISTORY_PAGE_SIZE,
            AdminNoticeErrorCode.HISTORY_PAGE_INVALID);
        PageResult<String> ids = PageResult.slice(visibleInbox(userId).get(query.channel()), current, size);
        Map<String, AdminNoticeChannel> page = new LinkedHashMap<>();
        ids.records().forEach(id -> page.put(id, query.channel()));
        return PageResult.of(readPage(page), current, size, ids.total());
    }

    /** 按来源分类，已处理的预览回归任务消息。单次请求内每个权限码只核实一次。 */
    private Map<AdminNoticeChannel, List<String>> visibleInbox(long userId) {
        Map<String, Boolean> permissions = new HashMap<>();
        List<AdminNoticeIndexDTO> visible = adminNoticeRepository
            .findAllProjectedByRecipientIdAndExpiresAtAfterOrderByCreatedAtDescIdDesc(userId, Instant.now()).stream()
            .filter(item -> item.requiredPermission() == null
                || permissions.computeIfAbsent(item.requiredPermission(), StpUtil::hasPermission))
            .toList();
        Set<String> candidates = visible.stream().filter(AdminNoticeServiceImpl::isPreviewResult)
            .map(AdminNoticeIndexDTO::previewId).collect(Collectors.toSet());
        Set<String> pending =
            !candidates.isEmpty() && permissions.computeIfAbsent(PREVIEW_PERMISSION, StpUtil::hasPermission)
                ? adminNoticePreviewProvider.pendingPreviewIds(candidates) : Set.of();
        Map<AdminNoticeChannel, List<String>> inbox = new EnumMap<>(AdminNoticeChannel.class);
        for (AdminNoticeChannel channel : AdminNoticeChannel.values())
            inbox.put(channel, new ArrayList<>());
        for (AdminNoticeIndexDTO item : visible) {
            AdminNoticeChannel channel = AdminNoticeChannel.NOTICE;
            if (item.taskId() != null)
                channel = isPreviewResult(item) && pending.contains(item.previewId()) ? AdminNoticeChannel.TODO
                    : AdminNoticeChannel.MESSAGE;
            inbox.get(channel).add(item.id());
        }
        return inbox;
    }

    /** 仅刷新成功的任务可能产生待审核预览，采纳任务不会重复产生待办。 */
    private static boolean isPreviewResult(AdminNoticeIndexDTO item) {
        return item.previewId() != null && item.taskType() != null
            && AdminTaskStatus.COMPLETED.name().equals(item.taskStatus())
            && (item.taskType().startsWith(OFFICIAL_REFRESH_TASK)
                || item.taskType().startsWith(OFFICIAL_REFRESH_ALL_TASK));
    }

    /** 批量读取当页正文，按索引顺序返回，忽略期间已被关闭的记录。 */
    private List<AdminNoticeVO> readPage(Map<String, AdminNoticeChannel> page) {
        if (page.isEmpty())
            return List.of();
        Map<String, AdminNotice> notices = new HashMap<>();
        adminNoticeRepository.findAllById(page.keySet()).forEach(notice -> notices.put(notice.getId(), notice));
        return page.keySet().stream().map(notices::get).filter(Objects::nonNull)
            .map(notice -> view(notice, page.get(notice.getId()))).toList();
    }

    /**
     * 发布后台通知。
     *
     * @param publisherId 发布方标识
     * @param adminNoticePublishDTO 公告内容和有效期
     */
    @Override
    @Transactional
    public void publish(long publisherId, AdminNoticePublishDTO adminNoticePublishDTO) {
        Instant now = Instant.now();
        BusinessAssert.isTrue(
            adminNoticePublishDTO.expiresAt().isAfter(now)
                && !adminNoticePublishDTO.expiresAt().isAfter(now.plus(adminNoticeProperties.getMaxManualRetention())),
            AdminNoticeErrorCode.INVALID_EXPIRY);
        String title = CharSequenceUtil.trim(adminNoticePublishDTO.title());
        String content = CharSequenceUtil.trim(adminNoticePublishDTO.content());
        BusinessAssert.isTrue(CharSequenceUtil.isNotEmpty(title) && CharSequenceUtil.isNotEmpty(content),
            AdminNoticeErrorCode.CONTENT_REQUIRED);
        List<AdminNotice> batch = new ArrayList<>();
        for (Long recipientId : sysUserRepository.findNoticeRecipientIds(null)) {
            AdminNotice notice = base(recipientId, title, content, now, adminNoticePublishDTO.expiresAt());
            notice.setPublisherId(publisherId);
            batch.add(notice);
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
        List<Long> recipients = sysUserRepository.findNoticeRecipientIds(permission);
        if (recipients.isEmpty())
            return;
        String sourcePrefix = "task:" + event.taskId() + ":";
        Set<String> delivered = adminNoticeRepository
            .findDeliveredSourceKeys(recipients.stream().map(recipientId -> sourcePrefix + recipientId).toList());
        for (Long recipientId : recipients) {
            String sourceKey = sourcePrefix + recipientId;
            if (delivered.contains(sourceKey))
                continue;
            AdminNotice notice = base(recipientId, taskTitle(event.taskType()), event.message(), now, expiresAt);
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

    /** 关闭该栏全部可见提醒，不改变预览及任务本身。 */
    @Override
    @Transactional
    public void dismissAll(long userId, AdminNoticeChannel channel) {
        List<String> ids = visibleInbox(userId).get(channel);
        if (!ids.isEmpty())
            adminNoticeRepository.deleteRecipientNotices(userId, ids);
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
     * @param channel 本次查询所属栏目
     * @return 后台通知
     */
    private AdminNoticeVO view(AdminNotice adminNotice, AdminNoticeChannel channel) {
        return new AdminNoticeVO(adminNotice.getId(), channel, adminNotice.getTitle(), adminNotice.getContent(),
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
     * 预览元数据。
     *
     * @param value 本次操作接收的值
     * @return 后台任务预览元数据
     */
    private AdminTaskPreviewMetadataDTO previewMetadata(Object value) {
        if (value == null)
            return new AdminTaskPreviewMetadataDTO(null, null, null);
        try {
            return objectMapper.convertValue(value, AdminTaskPreviewMetadataDTO.class);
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
