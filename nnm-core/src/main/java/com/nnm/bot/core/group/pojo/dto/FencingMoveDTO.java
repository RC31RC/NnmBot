package com.nnm.bot.core.group.pojo.dto;

import com.nnm.bot.core.group.constant.FencingConstants.Action;

/** 仅道具使用编号，提及身份来自渠道结构化消息。 */
public record FencingMoveDTO(Action action, long itemId, String mentionedId) {
}
