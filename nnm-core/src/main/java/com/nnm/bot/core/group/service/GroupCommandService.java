package com.nnm.bot.core.group.service;

import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.group.pojo.dto.GroupCommandOutcomeDTO;

/**
 * 群组成员命令服务，与后台系统用户和 RBAC 业务相互独立。
 */
public interface GroupCommandService {

    /**
     * 签名在集合中。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @return 组命令结果
     */
    GroupCommandOutcomeDTO signIn(BotMessageContext context);

    /**
     * 返回当前积分。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @return 组命令结果
     */
    GroupCommandOutcomeDTO currentPoints(BotMessageContext context);

    /**
     * 绑定QQ。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @param qqUserId QQ后台用户标识
     * @return 组命令结果
     */
    GroupCommandOutcomeDTO bindQq(BotMessageContext context, String qqUserId);

}
