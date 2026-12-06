package com.nnm.bot.admin.pojo.dto.bot.notification;

import com.nnm.bot.core.plugin.constant.CommandDeliveryConstants.Presentation;
import java.util.List;

public record BotNotificationPreviewDTO(long groupId, String groupName, String platform, String botAccountId,
    String conversationId, boolean feasible, String reason, List<MessageDTO> messages) {
    public record MessageDTO(int logicalMessage, int part, List<String> blocks, String text, String markdown,
        List<ActionDTO> actions) {
        /**
         * 构造消息DTO并初始化随结果传递的数据。
         *
         * @param logicalMessage {@code logical}消息
         * @param part 部分
         * @param blocks 内容块
         * @param text 文本
         * @param markdown Markdown
         * @param actions 交互集合
         */
        public MessageDTO {
            blocks = List.copyOf(blocks);
            actions = List.copyOf(actions);
        }
    }

    public record ActionDTO(String label, String value, Presentation presentation) {
    }
}
