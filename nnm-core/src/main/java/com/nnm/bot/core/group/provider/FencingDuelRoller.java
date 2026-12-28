package com.nnm.bot.core.group.provider;

import com.nnm.bot.core.group.constant.FencingConstants.BattleEvent;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.stereotype.Component;

/** 对战随机判定。双方共用暴击档位，各自独立抽取长度变化的方向和幅度。 */
@Component
public class FencingDuelRoller {
    public static final int CRITICAL_PERCENT = 15;
    public static final int MAGNET_PERCENT = 75;
    public static final int HIDDEN_PERCENT = 25;
    public static final int SUPER_PERCENT = 3;
    public static final int SWAP_PERCENT = 5;
    public static final int BOTH_LOSE_PERCENT = 5;
    public static final int BOTH_GAIN_PERCENT = 5;
    public static final int DROP_PERCENT = 3;
    public static final int COMEBACK_PERCENT = 15;
    public static final int COMEBACK_BONUS_CM = 5;
    public static final int SUPER_MAX_CM = 20;
    public static final int NORMAL_MAX_CM = 5;
    public static final int CRITICAL_MAX_CM = 10;

    /** 每次成功发起对战只判定一次暴击。 */
    public boolean criticalHit() {
        return ThreadLocalRandom.current().nextInt(100) < CRITICAL_PERCENT;
    }

    /** 对战前目标长度为负数时才额外判定，允许与暴击同时触发。 */
    public boolean hiddenAttack() {
        return ThreadLocalRandom.current().nextInt(100) < HIDDEN_PERCENT;
    }

    /** 暴击的最小幅度高于普通回合最大值，结算时再按角色实际边界截断。 */
    public int lengthDelta(boolean critical) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        int magnitude =
            critical ? random.nextInt(NORMAL_MAX_CM + 1, CRITICAL_MAX_CM + 1) : random.nextInt(1, NORMAL_MAX_CM + 1);
        return random.nextBoolean() ? magnitude : -magnitude;
    }

    /** 超级暴击 3%，反弹、两败俱伤、幸运时刻各 5%，其余走普通判定。 */
    public BattleEvent event() {
        int roll = ThreadLocalRandom.current().nextInt(100);
        if (roll < SUPER_PERCENT)
            return BattleEvent.SUPER_CRITICAL;
        if (roll < SUPER_PERCENT + SWAP_PERCENT)
            return BattleEvent.SWAP;
        if (roll < SUPER_PERCENT + SWAP_PERCENT + BOTH_LOSE_PERCENT)
            return BattleEvent.BOTH_LOSE;
        return roll < SUPER_PERCENT + SWAP_PERCENT + BOTH_LOSE_PERCENT + BOTH_GAIN_PERCENT ? BattleEvent.BOTH_GAIN
            : BattleEvent.NORMAL;
    }

    /** 每位非零玩家独立判定回摆，正负方向共用概率。 */
    public boolean reversal() {
        return ThreadLocalRandom.current().nextInt(100) < COMEBACK_PERCENT;
    }

    /** 每轮给发起者一次掉落机会。 */
    public boolean drop() {
        return ThreadLocalRandom.current().nextInt(100) < DROP_PERCENT;
    }

    /** 幸运磁铁取命中为增长，诅咒取未命中为增长。 */
    public boolean luckyGain() {
        return ThreadLocalRandom.current().nextInt(100) < MAGNET_PERCENT;
    }

    /** 急进猛突只对符合条件的个人增长进行额外判定。 */
    public boolean rushHit(int chancePercent) {
        return ThreadLocalRandom.current().nextInt(100) < chancePercent;
    }

    /** 超级暴击和命运骰子使用指定闭区间内的非零带符号幅度。 */
    public int signedDelta(int min, int max) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        int value = random.nextInt(min, max + 1);
        return random.nextBoolean() ? value : -value;
    }
}
