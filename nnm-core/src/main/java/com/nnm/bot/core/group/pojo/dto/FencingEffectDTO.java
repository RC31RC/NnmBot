package com.nnm.bot.core.group.pojo.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/** 角色已激活的道具效果，按有效对战场数或实际触发次数消耗。 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record FencingEffectDTO(Integer remainingRounds, Integer remainingUses) {
    /** 只保留一种正数计量，耗尽的效果应从角色移除。 */
    public FencingEffectDTO {
        if ((remainingRounds == null) == (remainingUses == null)
            || (remainingRounds != null ? remainingRounds : remainingUses) <= 0)
            throw new IllegalArgumentException("击剑道具效果须有且仅有一种正数余量");
    }

    /** 返回当前效果的剩余场数或次数，用于消耗与同类效果合并。 */
    public int remaining() {
        return remainingRounds != null ? remainingRounds : remainingUses;
    }

    /** 扣减一次，返回空值时由角色移除该效果。 */
    public FencingEffectDTO consumeOne() {
        if (remaining() == 1)
            return null;
        return remainingRounds != null ? new FencingEffectDTO(remainingRounds - 1, null)
            : new FencingEffectDTO(null, remainingUses - 1);
    }
}
