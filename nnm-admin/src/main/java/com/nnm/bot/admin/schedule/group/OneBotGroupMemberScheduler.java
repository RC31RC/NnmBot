package com.nnm.bot.admin.schedule.group;

import com.nnm.bot.admin.service.bot.group.BotGroupMemberSyncService;
import jakarta.annotation.Resource;
import java.util.concurrent.TimeUnit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 定期补齐 OneBot 断线期间漏掉的群成员变更，仅同步本节点持有的群绑定。 */
@Component
public class OneBotGroupMemberScheduler {

    /** 使用当前群绑定查询并同步成员。 */
    @Resource
    private BotGroupMemberSyncService members;

    /** 启动一分钟后首次检查，每轮完成十五分钟后再次检查。 */
    @Scheduled(initialDelay = 1, fixedDelay = 15, timeUnit = TimeUnit.MINUTES)
    public void refresh() {
        members.refreshConnectedOneBotGroups();
    }
}
