package com.nnm.bot.admin.adapter.onebot;

import com.mikuac.shiro.annotation.GroupDecreaseHandler;
import com.mikuac.shiro.annotation.GroupIncreaseHandler;
import com.mikuac.shiro.annotation.common.Shiro;
import com.mikuac.shiro.core.Bot;
import com.mikuac.shiro.dto.event.notice.GroupDecreaseNoticeEvent;
import com.mikuac.shiro.dto.event.notice.GroupIncreaseNoticeEvent;
import com.nnm.bot.core.channel.model.BotDiscoveredMember;
import com.nnm.bot.core.channel.port.BotGroupMemberEventHandler;
import com.nnm.bot.core.channel.constant.BotPlatform;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** 接收 OneBot 群成员变更通知，维护已经绑定的逻辑群组成员。 */
@Slf4j
@Shiro
@Component
public class OneBotGroupMemberEventHandler {

    @Resource
    private BotGroupMemberEventHandler botGroupMemberEventHandler;

    /**
     * 处理 OneBot 入群事件，同步对应业务群的成员身份。
     *
     * @param bot 机器人
     * @param event 事件
     */
    @GroupIncreaseHandler
    public void onIncrease(Bot bot, GroupIncreaseNoticeEvent event) {
        if (event == null || event.getGroupId() == null || event.getUserId() == null) {
            return;
        }
        if (event.getUserId() == bot.getSelfId()) {
            return;
        }
        try {
            botGroupMemberEventHandler.handleMemberJoined(BotPlatform.ONEBOT, String.valueOf(bot.getSelfId()),
                String.valueOf(event.getGroupId()),
                new BotDiscoveredMember(String.valueOf(event.getUserId()), null, null));
        } catch (RuntimeException exception) {
            log.warn("OneBot 入群成员同步失败: groupId={}, userId={}", event.getGroupId(), event.getUserId(), exception);
        }
    }

    /**
     * 处理 OneBot 退群事件，从对应业务群停用成员身份。
     *
     * @param bot 机器人
     * @param event 事件
     */
    @GroupDecreaseHandler
    public void onDecrease(Bot bot, GroupDecreaseNoticeEvent event) {
        if (event == null || event.getGroupId() == null || event.getUserId() == null) {
            return;
        }
        if (event.getUserId() == bot.getSelfId()) {
            return;
        }
        try {
            botGroupMemberEventHandler.handleMemberLeft(BotPlatform.ONEBOT, String.valueOf(bot.getSelfId()),
                String.valueOf(event.getGroupId()), String.valueOf(event.getUserId()));
        } catch (RuntimeException exception) {
            log.warn("OneBot 退群成员同步失败: groupId={}, userId={}", event.getGroupId(), event.getUserId(), exception);
        }
    }

}
