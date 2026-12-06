package com.nnm.bot.admin.schedule.group;

import com.nnm.bot.admin.service.bot.group.BotGroupMemberSyncService;
import jakarta.annotation.Resource;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 定期补齐 OneBot 断线期间漏掉的群成员变更，仅同步本节点持有的群绑定。 */
@Component
public class OneBotGroupMemberScheduler {

    /** 使用当前群绑定查询并同步成员。 */
    @Resource
    private BotGroupMemberSyncService botGroupMemberSyncService;

    /** 每十五分钟同步一次当前实例已连接的 OneBot 群。 */
    @Scheduled(initialDelayString = "15m", fixedDelayString = "15m")
    public void refreshConnectedOneBotGroupMembers() {
        botGroupMemberSyncService.refreshConnectedOneBotGroups();
    }
}
