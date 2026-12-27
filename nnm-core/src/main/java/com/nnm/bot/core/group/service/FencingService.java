package com.nnm.bot.core.group.service;

import com.nnm.bot.core.group.pojo.dto.FencingItemDTO;
import com.nnm.bot.core.group.pojo.dto.FencingMoveDTO;
import com.nnm.bot.core.group.pojo.dto.FencingOutcomeDTO;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import java.util.List;

/** 按逻辑群隔离游戏状态，商店配置由管理端统一维护。 */
public interface FencingService {
    /** 在当前命令事务内完成群身份、道具和金币结算。 */
    FencingOutcomeDTO play(BotMessageContext context, FencingMoveDTO move, String trigger);

    /** 管理端读取所有道具。 */
    List<FencingItemDTO> items();

    /** 新建或更新道具，拒绝旧版本覆盖。 */
    FencingItemDTO save(FencingItemDTO item);
}
