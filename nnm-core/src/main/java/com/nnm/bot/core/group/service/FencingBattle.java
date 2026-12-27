package com.nnm.bot.core.group.service;

import com.nnm.bot.core.group.constant.FencingConstants.BattleEvent;
import com.nnm.bot.core.group.domain.BotFencer;
import com.nnm.bot.core.group.provider.FencingDuelRoller;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

/** 已获准的回合只修改双方当前状态，调用方负责事务、冷却、奖励和消息投递。 */
@Component
public class FencingBattle {
    public static final int LENGTH_LIMIT_CM = 100;

    /** 随机判定和角色状态变更分开，便于验证事件覆盖顺序。 */
    @Resource
    private FencingDuelRoller fencingDuelRoller;

    /** 先确定幅度和方向，再处理战场事件，最后独立判定正负双方的对称回摆。 */
    public String resolve(BotFencer player, BotFencer opponent) {
        BattleEvent event = fencingDuelRoller.event();
        boolean superHit = event == BattleEvent.SUPER_CRITICAL;
        boolean rage = player.isRageReady() || opponent.isRageReady();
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
        return title + "\n@本人 " + settle(player, first) + "\n@对手 " + settle(opponent, second);
    }

    /** 磁铁只影响战场事件发生前的基础方向，此时尚未消耗次数。 */
    private int delta(BotFencer side, boolean superHit, boolean critical) {
        int value = superHit
            ? fencingDuelRoller.signedDelta(FencingDuelRoller.CRITICAL_MAX_CM + 1, FencingDuelRoller.SUPER_MAX_CM)
            : fencingDuelRoller.lengthDelta(critical);
        if (side.getLuckyRounds() == 0)
            return value;
        return fencingDuelRoller.luckyGain() ? Math.abs(value) : -Math.abs(value);
    }

    /** 负长度反击、正长度失衡采用镜像规则，零点不偏向任一方向。 */
    private String settle(BotFencer side, int delta) {
        int before = side.getLengthCm();
        boolean reversal = before != 0 && fencingDuelRoller.reversal();
        int change =
            reversal ? -Integer.signum(before) * (Math.abs(delta) + FencingDuelRoller.COMEBACK_BONUS_CM) : delta;
        int after = Math.clamp(before + change, -LENGTH_LIMIT_CM, LENGTH_LIMIT_CM);
        side.setLengthCm(after);
        side.setRageReady(false);
        String notice = "";
        if (reversal)
            notice = (before < 0 ? " · 绝地反击，转为增长并额外 +%d cm" : " · 重心失衡，转为缩短并额外 -%d cm")
                .formatted(FencingDuelRoller.COMEBACK_BONUS_CM);
        // 结算时再扣除这一场磁铁，最后一场也会告知使用者效果已结束。
        if (side.getLuckyRounds() > 0) {
            side.setLuckyRounds(side.getLuckyRounds() - 1);
            notice += " · 幸运磁铁剩余 " + side.getLuckyRounds() + " 场";
        }
        if (after != before + change)
            notice += " · 已达长度边界";
        return after + " cm（%+d）".formatted(after - before) + notice;
    }
}
