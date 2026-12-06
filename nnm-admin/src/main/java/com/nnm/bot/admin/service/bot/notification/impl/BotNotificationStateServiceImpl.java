package com.nnm.bot.admin.service.bot.notification.impl;

import com.nnm.bot.admin.constant.bot.BotManagementErrorCode;
import com.nnm.bot.admin.service.bot.notification.BotNotificationStateService;
import com.nnm.bot.common.error.BusinessException;

import com.nnm.bot.admin.pojo.entity.bot.notification.BotNotificationJob;
import com.nnm.bot.admin.repository.bot.notification.BotNotificationJobRepository;
import jakarta.annotation.Resource;
import java.time.Instant;
import java.util.UUID;
import java.util.function.Consumer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 行锁只覆盖短数据库状态变更，不跨线程、渲染或平台发送持有事务。 */
@Service
public class BotNotificationStateServiceImpl implements BotNotificationStateService {
    @Resource
    private BotNotificationJobRepository botNotificationJobRepository;

    /**
     * 更新机器人预约通知作业。
     *
     * @param id 目标机器人通知状态的标识
     * @param change {@code change}
     * @return 机器人预约通知作业
     */
    @Transactional
    public BotNotificationJob update(UUID id, Consumer<BotNotificationJob> change) {
        BotNotificationJob botNotificationJob = botNotificationJobRepository.lockById(id)
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.NOTIFICATION_NOT_FOUND));
        change.accept(botNotificationJob);
        botNotificationJob.setUpdatedAt(Instant.now());
        return botNotificationJobRepository.save(botNotificationJob);
    }
}
