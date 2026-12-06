package com.nnm.bot.core.messaging.model;

import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.core.messaging.constant.BotMessageConstants.ReferenceKind;
import java.util.List;
import java.util.Objects;

/**
 * 当前平台事件明确提供的一层引用，不包含可触发新命令的原文。
 *
 * @param kind 标识种类
 * @param id 原消息 ID 或渠道引用索引
 * @param attachments 平台同时提供的原消息附件；无内容时由渠道服务按需读取
 */
public record BotMessageReference(ReferenceKind kind, String id, List<BotIncomingAttachment> attachments) {
    /**
     * 初始化机器人消息引用持有的状态与依赖。
     *
     * @param kind 种类
     * @param id 当前业务对象的唯一标识
     * @param attachments 附件
     */
    public BotMessageReference {
        Objects.requireNonNull(kind, "引用类型不能为空");
        if (id == null || CharSequenceUtil.isBlank(id))
            throw new IllegalArgumentException("引用标识不能为空");
        attachments = List.copyOf(attachments);
    }
}
