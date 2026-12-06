package com.nnm.bot.core.mq.message.notification;

import com.nnm.bot.core.mq.messagedescriptor.notification.GroupNotificationMessageDescriptor;

/** 跨实例传输消息；发布和消费策略由独立描述符定义。 */
public final class GroupNotificationMessage extends GroupNotificationMessageDescriptor {
    /** 初始化组通知消息持有的状态与依赖。 */
    public GroupNotificationMessage() {}

    /**
     * 初始化组通知消息持有的状态与依赖。
     *
     * @param payload 载荷
     */
    public GroupNotificationMessage(GroupNotificationDTO payload) {
        super(payload);
    }
}
