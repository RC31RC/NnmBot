package com.nnm.bot.admin.service.bot.notification.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.nnm.bot.admin.constant.bot.notification.BotNotificationConstants.JobStatus;
import com.nnm.bot.admin.pojo.entity.bot.channel.BotChannelInstance;
import com.nnm.bot.admin.pojo.entity.bot.notification.BotNotificationJob;
import com.nnm.bot.admin.repository.bot.channel.BotChannelInstanceRepository;
import com.nnm.bot.admin.repository.bot.notification.BotNotificationJobRepository;
import com.nnm.bot.admin.repository.system.SysUserRepository;
import com.nnm.bot.core.group.service.BotGroupBindingService;
import com.nnm.bot.core.group.service.BotGroupService;
import com.nnm.bot.core.messaging.exception.BotMessageNotSentException;
import com.nnm.bot.core.messaging.model.BotProactiveTarget;
import com.nnm.bot.core.plugin.response.NotificationDeliveryGuard;
import jakarta.annotation.Resource;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** 使用管理端群组绑定校验通知目标及可投递机器人实例。 */
@Service
public class DatabaseNotificationDeliveryGuard implements NotificationDeliveryGuard {
    @Resource
    private BotNotificationJobRepository botNotificationJobRepository;
    @Resource
    private SysUserRepository sysUserRepository;
    @Resource
    private BotChannelInstanceRepository botChannelInstanceRepository;
    @Resource
    private BotGroupService botGroupService;
    @Resource
    private BotGroupBindingService botGroupBindingService;

    /**
     * 在执行预约通知前重新校验当前任务及投递权限。
     *
     * @param submissionId 提交标识
     * @param botProactiveTarget 机器人主动目标
     */
    @Override
    public void validate(UUID submissionId, BotProactiveTarget botProactiveTarget) {
        BotNotificationJob botNotificationJob = botNotificationJobRepository.findById(submissionId)
            .orElseThrow(() -> new BotMessageNotSentException("通知任务已不存在"));
        if (botNotificationJob.getStatus().terminal() || botNotificationJob.getStatus() == JobStatus.CANCEL_REQUESTED
            || !sysUserRepository.existsByIdAndEnabledTrue(botNotificationJob.getOwnerId())
            || !StpUtil.hasPermission(botNotificationJob.getOwnerId(), "bot:notification:send")) {
            throw new BotMessageNotSentException("通知任务已结束、取消或发起人已无发送权限");
        }
        if (botNotificationJob.getRequest().mentionAll() != botProactiveTarget.mentionAll()) {
            throw new BotMessageNotSentException("全体提醒设置与已提交的通知不一致");
        }
        BotChannelInstance bot = botChannelInstanceRepository
            .findByPlatformAndBotAccountId(botProactiveTarget.platform(), botProactiveTarget.botAccountId())
            .filter(instance -> instance.isEnabled()).orElseThrow(() -> new BotMessageNotSentException("机器人已停用或删除"));
        List<Long> groupIds = botGroupService.findGroups(botNotificationJob.getRequest().groupIds()).stream()
            .filter(group -> group.isEnabled()).map(group -> group.getId()).toList();
        boolean bound = botGroupBindingService.enabledBindings(groupIds).stream()
            .anyMatch(binding -> binding.getBotInstanceId().equals(bot.getId())
                && botProactiveTarget.platform().name().equals(binding.getPlatform())
                && botProactiveTarget.conversationId().equals(binding.getScopeKey()));
        if (!bound)
            throw new BotMessageNotSentException("接收群组已停用或机器人绑定已移除");
    }
}
