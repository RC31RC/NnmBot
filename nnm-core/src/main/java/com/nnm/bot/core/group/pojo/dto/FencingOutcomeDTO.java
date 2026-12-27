package com.nnm.bot.core.group.pojo.dto;

import com.nnm.bot.core.group.pojo.vo.FencingCardVO;
import com.nnm.bot.core.messaging.model.BotMemberMention;
import java.util.List;

/** 失败交给命令事务回滚，概率未命中属于已消费的正常结算。成员身份独立于正文传递。 */
public record FencingOutcomeDTO(boolean successful, String message, List<BotMemberMention> mentions,
    FencingCardVO card) {
}
