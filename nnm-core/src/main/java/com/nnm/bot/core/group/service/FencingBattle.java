package com.nnm.bot.core.group.service;

import com.nnm.bot.core.group.constant.FencingConstants.BattleEvent;
import com.nnm.bot.core.group.constant.FencingConstants.Effect;
import com.nnm.bot.core.group.domain.BotFencer;
import com.nnm.bot.core.group.provider.FencingDuelRoller;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import static com.nnm.bot.core.group.constant.FencingConstants.LIFE_STEAL_CM;
import static com.nnm.bot.core.group.constant.FencingConstants.RUSH_STEP_PERCENT;

/** 已获准的回合只修改双方当前状态，调用方负责事务、冷却、奖励和消息投递。 */
@Component
public class FencingBattle {
    public static final int LENGTH_LIMIT_CM = 100;

    /** 随机判定和角色状态变更分开，便于验证事件覆盖顺序。 */
    @Resource
    private FencingDuelRoller fencingDuelRoller;

    /** 战场事件先作用于基础变化，各自处理回摆和增益后，再按双方同一时点的结果结算吸血。 */
    public String resolve(BotFencer player, BotFencer opponent) {
        BattleEvent event = fencingDuelRoller.event();
        boolean superHit = event == BattleEvent.SUPER_CRITICAL;
        boolean rage = player.hasEffect(Effect.RAGE) || opponent.hasEffect(Effect.RAGE);
        boolean critical = rage || fencingDuelRoller.criticalHit();
        int first = delta(player, superHit, critical);
        int second = delta(opponent, superHit, critical);
        String title = critical ? "暴击" : "本轮击剑";
        if (superHit)
            title =
                "超级暴击 · 增减 %d～%d cm".formatted(FencingDuelRoller.CRITICAL_MAX_CM + 1, FencingDuelRoller.SUPER_MAX_CM);
        if (rage)
            title += superHit ? " · 狂暴药剂已消耗" : " · 狂暴药剂已生效";
        switch (event) {
            case SWAP -> {
                int original = first;
                first = second;
                second = original;
                title += " · 反弹，双方交换本轮增减值";
            }
            case BOTH_LOSE -> {
                first = -Math.abs(first);
                second = -Math.abs(second);
                title += " · 两败俱伤，双方本轮都缩短";
            }
            case BOTH_GAIN -> {
                first = Math.abs(first);
                second = Math.abs(second);
                title += " · 幸运时刻，双方本轮都增长";
            }
            default -> {
            }
        }
        RoundSide challenger = settle(player, first, critical || superHit);
        RoundSide defender = settle(opponent, second, critical || superHit);
        int stolenByPlayer = challenger.stealFrom(defender);
        int stolenByOpponent = defender.stealFrom(challenger);
        int transfer = stolenByPlayer - stolenByOpponent;
        if (stolenByPlayer > 0 && stolenByOpponent > 0) {
            transfer = 0;
            title += " · 双方吸血抵消";
        }
        return title + "\n@本人 " + challenger.finish(transfer) + "\n@对手 " + defender.finish(-transfer);
    }

    /** 磁铁和诅咒只影响基础方向，同时生效时沿用原始的等概率抽签。 */
    private int delta(BotFencer side, boolean superHit, boolean critical) {
        int value = superHit
            ? fencingDuelRoller.signedDelta(FencingDuelRoller.CRITICAL_MAX_CM + 1, FencingDuelRoller.SUPER_MAX_CM)
            : fencingDuelRoller.lengthDelta(critical);
        boolean magnet = side.hasEffect(Effect.MAGNET);
        if (magnet == side.hasEffect(Effect.CURSE))
            return value;
        return fencingDuelRoller.luckyGain() == magnet ? Math.abs(value) : -Math.abs(value);
    }

    /** 回摆优先。个人暴击只能提升普通增长，免疫只在最终确实会因暴击缩短时消耗。 */
    private RoundSide settle(BotFencer side, int delta, boolean critical) {
        int before = side.getLengthCm();
        boolean reversal = before != 0 && fencingDuelRoller.reversal();
        String notice = "";
        if (reversal) {
            delta = -Integer.signum(before) * (Math.abs(delta) + FencingDuelRoller.COMEBACK_BONUS_CM);
            notice = (before < 0 ? " · 绝地反击，转为增长并额外 +%d cm" : " · 重心失衡，转为缩短并额外 -%d cm")
                .formatted(FencingDuelRoller.COMEBACK_BONUS_CM);
        }
        if (side.hasEffect(Effect.COMBO_RUSH)) {
            int round = Effect.COMBO_RUSH.getRounds() - side.remainingEffectCount(Effect.COMBO_RUSH) + 1;
            int chance = round * RUSH_STEP_PERCENT;
            boolean hit =
                !critical && !reversal && delta > 0 && before < LENGTH_LIMIT_CM && fencingDuelRoller.rushHit(chance);
            if (hit)
                delta = Math.abs(fencingDuelRoller.lengthDelta(true));
            notice += " · 急进猛突 " + chance + "%" + (hit ? " 触发个人暴击" : "");
            side.consumeEffect(Effect.COMBO_RUSH);
            notice += "，剩余 " + side.remainingEffectCount(Effect.COMBO_RUSH) + " 场";
        }
        side.consumeEffect(Effect.RAGE);
        if (side.hasEffect(Effect.MAGNET) && side.hasEffect(Effect.CURSE))
            notice += " · 磁铁与诅咒抵消";
        notice += spendRound(side, Effect.MAGNET) + spendRound(side, Effect.CURSE);
        int after = Math.clamp(before + delta, -LENGTH_LIMIT_CM, LENGTH_LIMIT_CM);
        if (critical && after < before && side.consumeEffect(Effect.CRIT_IMMUNITY)) {
            notice += " · 免疫暴击，抵挡 " + (before - after) + " cm";
            after = before;
        } else if (after != before + delta)
            notice += " · 已达长度边界";
        return new RoundSide(side, after, notice);
    }

    /** 有效对战才会进入此处，最后一场也提示效果已经用完。 */
    private static String spendRound(BotFencer side, Effect effect) {
        if (!side.consumeEffect(effect))
            return "";
        return " · " + effect.getLabel() + "剩余 " + side.remainingEffectCount(effect) + " 场";
    }

    /** 双方均算完后再写长度，避免先手的吸血成为后手吸血的触发条件。 */
    private record RoundSide(BotFencer player, int after, String notice) {
        /** 仅从本轮实际缩短的对手处转移，同时遵守双方的长度边界。 */
        private int stealFrom(RoundSide other) {
            if (!player.hasEffect(Effect.LIFE_STEAL) || other.after >= other.player.getLengthCm())
                return 0;
            return Math.min(LIFE_STEAL_CM, Math.min(LENGTH_LIMIT_CM - after, other.after + LENGTH_LIMIT_CM));
        }

        /** 仅展示最终净变化，同时点明吸血转移的方向。 */
        private String finish(int transfer) {
            int before = player.getLengthCm();
            int length = after + transfer;
            player.setLengthCm(length);
            String message = length + " cm（%+d）".formatted(length - before) + notice;
            if (transfer != 0)
                message += (transfer > 0 ? " · 吸血 " : " · 被吸血 ") + "%+d cm".formatted(transfer);
            return message + spendRound(player, Effect.LIFE_STEAL);
        }
    }
}
