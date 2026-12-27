package com.nnm.bot.core.group.constant;

import com.nnm.bot.common.error.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

/** 群击剑的动作、道具效果和稳定错误码。 */
public final class FencingConstants {
    /** 常量容器不允许实例化。 */
    private FencingConstants() {}

    /** 命令意图，避免业务层依赖聊天分词。 */
    public enum Action {
        HELP, JOIN, PROFILE, DUEL, SHOP, BUY, BAG, USE, LIST, RANK, INVALID;

        /** 仅改变角色或金币的操作需先锁定群成员身份。 */
        public boolean changesPlayer() {
            return switch (this) {
                case JOIN, DUEL, BUY, USE -> true;
                case HELP, PROFILE, SHOP, BAG, LIST, RANK, INVALID -> false;
            };
        }
    }

    /** 道具档位决定成功率或保护时长。 */
    public enum Effect {
        CAPTURE, SHIELD, RELEASE, EXTEND, SHRINK, GROW, MAGNET, MIRROR, DICE, RAGE, GUARD, CHEST, SIPHON, HASTE
    }

    /** 互斥的战场事件，额外掉落、反击和隐藏攻击独立判定。 */
    public enum BattleEvent {
        NORMAL, SUPER_CRITICAL, SWAP, BOTH_LOSE, BOTH_GAIN
    }

    /** 道具维护时的输入错误与并发冲突。 */
    @Getter
    @RequiredArgsConstructor
    public enum FencingErrorCode implements ErrorCode {
        INVALID_ITEM(400681, "请核对道具名称、单个图标、等级和价格", HttpStatus.BAD_REQUEST),
        MISSING_ITEM(404681, "找不到该击剑道具", HttpStatus.NOT_FOUND),
        STALE_ITEM(409681, "道具已被修改，请刷新后重试", HttpStatus.CONFLICT);

        private final int code;
        private final String message;
        private final HttpStatus status;
    }
}
