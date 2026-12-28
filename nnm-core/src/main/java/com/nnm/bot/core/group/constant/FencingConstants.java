package com.nnm.bot.core.group.constant;

import com.nnm.bot.common.error.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

/** 群击剑的动作、道具效果和稳定错误码。 */
public final class FencingConstants {
    /** 吸血只在双方长度边界以内转移，不能凭空增加长度。 */
    public static final int LIFE_STEAL_CM = 3;
    /** 急进猛突按有效参战场次累积的个人暴击概率，每场增加的百分点。 */
    public static final int RUSH_STEP_PERCENT = 10;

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

    /** 编码用于商店、背包和角色状态，效果名不随商店自定义名称变化。 */
    @Getter
    @RequiredArgsConstructor
    public enum Effect {
        CAPTURE("收服", 0), SHIELD("保护", 0), RELEASE("解契", 0), EXTEND("巩固契约", 0), SHRINK("缩短", 0), GROW("增长", 0),
        MAGNET("幸运磁铁", 3), MIRROR("反射镜", 0), DICE("命运骰子", 0), RAGE("狂暴药剂", 0), GUARD("一次性护盾", 0), CHEST("神秘宝箱", 0),
        SIPHON("虹吸针", 0), HASTE("追击令", 0), LIFE_STEAL("吸血", 3), CURSE("诅咒", 3), DOUBLE_COINS("双倍金币", 5),
        CRIT_IMMUNITY("免疫暴击", 0), COMBO_RUSH("急进猛突", 5), ADRENALINE("逆境回能", 5);

        private final String label;
        /** 按参战场数扣减的效果在此指定初始场数。其余效果只在满足各自条件时结算。 */
        private final int rounds;

        /** 购买提示、使用校验和一次性护盾共用同一份定向攻击定义。 */
        public boolean requiresTarget() {
            return this == CAPTURE || this == EXTEND || this == SIPHON || this == CURSE;
        }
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
