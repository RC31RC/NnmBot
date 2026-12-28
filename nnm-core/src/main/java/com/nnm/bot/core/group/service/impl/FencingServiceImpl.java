package com.nnm.bot.core.group.service.impl;

import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.core.group.cache.GroupMemberNameCache;
import com.nnm.bot.core.group.constant.FencingConstants.Action;
import com.nnm.bot.core.group.constant.FencingConstants.Effect;
import com.nnm.bot.core.group.constant.FencingConstants.FencingErrorCode;
import com.nnm.bot.core.group.domain.BotFencer;
import com.nnm.bot.core.group.domain.BotFencingItem;
import com.nnm.bot.core.group.domain.BotGroup;
import com.nnm.bot.core.group.domain.BotGroupMember;
import com.nnm.bot.core.group.domain.RecentOperationKeys;
import com.nnm.bot.core.group.event.BotGroupDeletingEvent;
import com.nnm.bot.core.group.event.BotGroupMemberDeletingEvent;
import com.nnm.bot.core.group.pojo.dto.FencingItemDTO;
import com.nnm.bot.core.group.pojo.dto.FencingMoveDTO;
import com.nnm.bot.core.group.pojo.dto.FencingOutcomeDTO;
import com.nnm.bot.core.group.pojo.dto.FencingParticipantDTO;
import com.nnm.bot.core.group.pojo.dto.FencingRankDTO;
import com.nnm.bot.core.group.pojo.dto.FencingStockDTO;
import com.nnm.bot.core.group.pojo.vo.FencingCardVO.GuideVO;
import com.nnm.bot.core.group.pojo.vo.FencingCardVO.ItemVO;
import com.nnm.bot.core.group.pojo.vo.FencingCardVO.ItemsVO;
import com.nnm.bot.core.group.pojo.vo.FencingCardVO.RankVO;
import com.nnm.bot.core.group.pojo.vo.FencingCardVO.RankingVO;
import com.nnm.bot.core.group.pojo.vo.FencingCardVO.RuleVO;
import com.nnm.bot.core.group.port.BotGroupMemberMergeHandler;
import com.nnm.bot.core.group.provider.FencingDuelRoller;
import com.nnm.bot.core.group.repository.BotFencerRepository;
import com.nnm.bot.core.group.repository.BotFencingItemRepository;
import com.nnm.bot.core.group.service.BotGroupCommandContext;
import com.nnm.bot.core.group.service.BotGroupCommandContextResolver;
import com.nnm.bot.core.group.service.BotGroupMemberIdentityResolver;
import com.nnm.bot.core.group.service.FencingBattle;
import com.nnm.bot.core.group.service.FencingService;
import com.nnm.bot.core.messaging.model.BotMemberMention;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import jakarta.annotation.Resource;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.nnm.bot.core.group.constant.FencingConstants.LIFE_STEAL_CM;
import static com.nnm.bot.core.group.constant.FencingConstants.RUSH_STEP_PERCENT;
import static com.nnm.bot.core.group.constant.GroupPointConstants.SIGN_IN_COINS;
import static com.nnm.bot.core.group.service.FencingBattle.LENGTH_LIMIT_CM;

/** 群内回合制游戏。对战和消费在同一个短事务中完成，不使用常驻任务或跨群锁。 */
@Service
public class FencingServiceImpl implements FencingService, BotGroupMemberMergeHandler {
    private static final Duration COOLDOWN = Duration.ofSeconds(30);
    private static final Duration CONTRACT = Duration.ofHours(24);
    private static final int RANK_LIMIT = 10;
    private static final int DUEL_COINS = 3;
    private static final int HIDDEN_COINS = 5;
    private static final int DROP_COINS = 10;
    private static final int ADRENALINE_MAX_COINS = 5;
    private static final int BOUNTY_GAP_CM = 15;
    private static final int BOUNTY_COINS = 4;
    private static final int SIPHON_CM = 6;
    private static final int LENGTH_STEP_CM = 20;
    private static final int DROP_PRICE_LIMIT = 15;
    private static final Pattern PLAYER_LABEL = Pattern.compile("@(?:本人|对手|玩家|成员)");
    private static final String JOIN_TERMS = "领取即参与本群对战，负长度时可被收服，契约可被巩固。仅能使用解契令或等到期解除。";
    private static final GuideVO GUIDE = new GuideVO(
        List.of(new RuleVO("领取牛子", "加入本群对战，初始长度 0 cm"),
            new RuleVO("@成员",
                "双方各自增减 1～%d cm，冷却 %d 秒".formatted(FencingDuelRoller.NORMAL_MAX_CM, COOLDOWN.toSeconds())),
            new RuleVO("查看", "查看长度、金币和关系，可加 @成员 查看对方"), new RuleVO("排行", "本群正负各前 10 名，榜单不提醒上榜玩家"),
            new RuleVO("商店", "查看在售道具、效果和金币余额"), new RuleVO("购买 1", "用金币购买 1 号道具，购买后存入背包"),
            new RuleVO("背包", "查看已持有道具的编号、效果和数量"), new RuleVO("使用 1 @成员", "同号先买先用，收服失败也消耗一件"),
            new RuleVO("使用 3", "不加 @ 时对自己使用，保护和解契道具只能自用"),
            new RuleVO("契约", "最多持有 3 份，初始 %d 小时，可续至剩余 48 小时".formatted(CONTRACT.toHours()))),
        List.of(new RuleVO("长度范围", "−%d～+%d cm，达到边界后只结算实际变化".formatted(LENGTH_LIMIT_CM, LENGTH_LIMIT_CM)),
            new RuleVO("暴击 · %d%%".formatted(FencingDuelRoller.CRITICAL_PERCENT),
                "双方各自增减 %d～%d cm，任一方使用狂暴药剂时必定触发"
                    .formatted(FencingDuelRoller.NORMAL_MAX_CM + 1, FencingDuelRoller.CRITICAL_MAX_CM)),
            new RuleVO("战场事件", "以下四种事件每轮至多出现一种，反击和奖励独立判定"),
            new RuleVO("超级暴击 · %d%%".formatted(FencingDuelRoller.SUPER_PERCENT),
                "覆盖普通和暴击幅度，双方各自增减 %d～%d cm".formatted(FencingDuelRoller.CRITICAL_MAX_CM + 1,
                    FencingDuelRoller.SUPER_MAX_CM)),
            new RuleVO("反弹 · %d%%".formatted(FencingDuelRoller.SWAP_PERCENT), "双方交换本轮增减值，包括方向和数值大小"),
            new RuleVO("两败俱伤 · %d%%".formatted(FencingDuelRoller.BOTH_LOSE_PERCENT), "双方本轮都缩短，各自的变化幅度不变"),
            new RuleVO("幸运时刻 · %d%%".formatted(FencingDuelRoller.BOTH_GAIN_PERCENT), "双方本轮都增长，各自的变化幅度不变"),
            new RuleVO("绝地反击 · %d%%".formatted(FencingDuelRoller.COMEBACK_PERCENT),
                "开战时为负的玩家独立判定，本轮转为增长并额外 +%d cm".formatted(FencingDuelRoller.COMEBACK_BONUS_CM)),
            new RuleVO("重心失衡 · %d%%".formatted(FencingDuelRoller.COMEBACK_PERCENT),
                "开战时为正的玩家独立判定，本轮转为缩短并额外 -%d cm".formatted(FencingDuelRoller.COMEBACK_BONUS_CM)),
            new RuleVO("参战奖励", "有效对战双方各得 %d 金币，每日首次签到另得 %d 金币".formatted(DUEL_COINS, SIGN_IN_COINS)),
            new RuleVO("越级挑战", "对方比自己长至少 %d cm，发起者额外 +%d 金币".formatted(BOUNTY_GAP_CM, BOUNTY_COINS)),
            new RuleVO("隐藏攻击 · %d%%".formatted(FencingDuelRoller.HIDDEN_PERCENT),
                "挑战负长度玩家可得 %d 金币，每日不限次数，可与暴击叠加".formatted(HIDDEN_COINS)),
            new RuleVO("意外掉落 · %d%%".formatted(FencingDuelRoller.DROP_PERCENT),
                "发起者 +%d 金币，有货时另送一件不超过 %d 金币的非宝箱道具".formatted(DROP_COINS, DROP_PRICE_LIMIT)),
            new RuleVO("道具场数", "发起和应战都计一场，同种效果不能叠加，冷却或保护拦截不扣场数"),
            new RuleVO("效果抵消", "磁铁与诅咒同时生效时基础增长概率为 50%，双方同时吸血时不转移长度"),
            new RuleVO("保护期", "不能参与对战，免受收服、巩固、诅咒和他人用药，已有契约仍有效")),
        JOIN_TERMS);

    /** 群消息及渠道身份解析。 */
    @Resource
    private BotGroupCommandContextResolver botGroupCommandContextResolver;
    @Resource
    private BotGroupMemberIdentityResolver botGroupMemberIdentityResolver;
    /** 群内名片仅用于本机展示，不参与成员身份关联。 */
    @Resource
    private GroupMemberNameCache groupMemberNameCache;
    /** 持久化角色和道具目录。 */
    @Resource
    private BotFencerRepository botFencerRepository;
    @Resource
    private BotFencingItemRepository botFencingItemRepository;
    /** 决定场上事件和双方的长度变化。 */
    @Resource
    private FencingBattle fencingBattle;
    /** 对战随机结果只在双方通过参战检查后生成。 */
    @Resource
    private FencingDuelRoller fencingDuelRoller;
    /** 群锁串行化游戏，成员行锁再与并发签到、管理调整同步。 */
    @Resource
    private EntityManager entityManager;

    /** 仅在变更时锁定本群，获取锁后再读取双方和价格，避免多个实例同时结算同一回合。 */
    @Override
    @Transactional
    public FencingOutcomeDTO play(BotMessageContext context, FencingMoveDTO move, String trigger) {
        BotGroupCommandContext group = botGroupCommandContextResolver.resolve(context).orElse(null);
        if (group == null || !context.isGroupMessage())
            return reject("请在已配置的群里使用击剑");
        if (move.action() == Action.INVALID)
            return reject("请核对参数，目标只能选一位群成员。发送「" + trigger + "」查看规则");
        if (move.action() == Action.HELP)
            return guide(trigger);
        long groupId = group.group().getId();
        if (move.action().changesPlayer())
            botGroupMemberIdentityResolver.lockForIdentityWrite(groupId);
        BotGroupMember member = botGroupMemberIdentityResolver.requireMember(groupId, context);
        if (move.action() == Action.RANK)
            return ranking(group.group(), member.getId());
        if (move.action() == Action.SHOP)
            return shop(member.getCoins(), trigger);
        BotFencer player = botFencerRepository.findByGroupIdAndMemberId(groupId, member.getId()).orElse(null);
        if (move.action() == Action.JOIN && player == null) {
            player = new BotFencer();
            player.setGroupId(groupId);
            player.setMemberId(member.getId());
            player = botFencerRepository.save(player);
        }
        if (player == null || !player.isActive() && move.action() != Action.JOIN)
            return reject("发送「" + trigger + " 领取牛子」加入。" + JOIN_TERMS);
        Instant now = Instant.now();
        if (move.action() == Action.BAG)
            return bag(player, trigger);
        boolean targeted = move.mentionedId() != null;
        BotFencer target = targeted ? opponent(player, move, context) : null;
        if (targeted && target == null)
            return reject("请 @ 本群其他已领取的玩家");
        if (move.action() == Action.LIST)
            return profile(player, null, now, Action.LIST);
        if (move.action() == Action.PROFILE)
            return profile(target == null ? player : target, target == null ? member.getCoins() : null, now,
                Action.PROFILE);
        String event =
            context.messageId() == null || context.messageId().isBlank() ? context.invocationId() : context.messageId();
        String identity = context.platform() + ":" + groupId + ":" + member.getId() + ":" + event;
        String key = UUID.nameUUIDFromBytes(identity.getBytes(StandardCharsets.UTF_8)).toString();
        if (RecentOperationKeys.contains(player.getRecentActions(), key))
            return reject("本消息已结算");
        FencingOutcomeDTO outcome = resolve(move, player, target, member, now, trigger);
        if (outcome.successful())
            player.setRecentActions(RecentOperationKeys.add(player.getRecentActions(), key));
        return outcome;
    }

    /** 本人操作无需读取对手。涉及目标时统一校验群、身份和参与状态。 */
    private FencingOutcomeDTO resolve(FencingMoveDTO move, BotFencer player, BotFencer target, BotGroupMember member,
        Instant now, String trigger) {
        switch (move.action()) {
            case JOIN -> {
                if (player.isActive())
                    return reject("已领取，当前长度 " + player.getLengthCm() + " cm");
                player.setActive(true);
                return profile(player, member.getCoins(), now, Action.JOIN);
            }
            case BUY -> {
                return buy(player, member, move.itemId(), trigger);
            }
            case USE -> {
                return use(player, target, move.itemId(), now, trigger);
            }
            case DUEL -> {
                if (target == null)
                    return reject("请 @ 本群其他已领取的玩家");
                return duel(player, target, member, now);
            }
            default -> throw new IllegalStateException("非结算操作进入击剑结算");
        }
    }

    /** 群锁持续到事务提交，双方冷却、长度与本轮奖励一同生效或回滚。 */
    private FencingOutcomeDTO duel(BotFencer player, BotFencer target, BotGroupMember member, Instant now) {
        for (BotFencer side : List.of(player, target)) {
            if (protectedNow(side, now))
                return playerReply(false, player.getGroupId(), "@玩家 处于保护期", List.of(side.getId()));
            if (side.getReadyAt() != null && side.getReadyAt().isAfter(now))
                return playerReply(false, player.getGroupId(), "@玩家 冷却中，剩余 " + remaining(side.getReadyAt(), now),
                    List.of(side.getId()));
        }
        // 只对已通过冷却和保护检查的回合结算。与成员合并相同，始终按主键顺序锁定。
        BotGroupMember opponent = entityManager.getReference(BotGroupMember.class, target.getMemberId());
        boolean first = member.getId() < opponent.getId();
        entityManager.refresh(first ? member : opponent, LockModeType.PESSIMISTIC_WRITE);
        entityManager.refresh(first ? opponent : member, LockModeType.PESSIMISTIC_WRITE);
        if (!member.isEnabled() || !opponent.isEnabled() || !member.getGroupId().equals(opponent.getGroupId()))
            return reject("成员已不可用，本轮未结算");
        // 隐藏攻击和越级挑战看开战时的长度，逆境回能在双方伤害和吸血全部结算后取净损失。
        int playerBefore = player.getLengthCm();
        int targetBefore = target.getLengthCm();
        boolean hidden = targetBefore < 0 && fencingDuelRoller.hiddenAttack();
        boolean bounty = targetBefore - playerBefore >= BOUNTY_GAP_CM;
        boolean dropped = fencingDuelRoller.drop();
        long income =
            DUEL_COINS + (hidden ? HIDDEN_COINS : 0) + (bounty ? BOUNTY_COINS : 0) + (dropped ? DROP_COINS : 0);
        String message = fencingBattle.resolve(player, target) + "\n参战 · 双方各 +%d 金币".formatted(DUEL_COINS);
        if (hidden)
            message += "\n隐藏攻击 · 发起者 +%d 金币".formatted(HIDDEN_COINS);
        if (bounty)
            message += "\n越级挑战 · 发起者 +%d 金币".formatted(BOUNTY_COINS);
        player.setReadyAt(now.plus(COOLDOWN));
        target.setReadyAt(now.plus(COOLDOWN));
        if (dropped) {
            message += "\n意外掉落 · 发起者 +%d 金币".formatted(DROP_COINS);
            BotFencingItem drop = randomItem(true);
            if (drop != null) {
                store(player, drop);
                message += "，另获 " + drop.getIcon() + drop.getName() + " ×1，已入背包";
            } else {
                message += "，暂无可掉落道具";
            }
        }
        // 双倍只作用于本人的本轮金币，不能重复抽取掉落或影响签到和积分。
        message += awardBattleCoins(player, member, playerBefore, income, "发起者");
        message += awardBattleCoins(target, opponent, targetBefore, DUEL_COINS, "应战者");
        return playerReply(true, player.getGroupId(), message, List.of(player.getId(), target.getId()));
    }

    /** 逆境回能每净损失 1 cm 补 1 金币，再合并个人奖励翻倍。双方按各自的装备独立结算。 */
    private static String awardBattleCoins(BotFencer player, BotGroupMember member, int before, long income,
        String role) {
        String notice = "";
        if (player.consumeEffect(Effect.ADRENALINE)) {
            int bonus = Math.clamp(before - player.getLengthCm(), 0, ADRENALINE_MAX_COINS);
            income += bonus;
            String reward = bonus == 0 ? "未缩短" : " +%d 金币".formatted(bonus);
            notice += "\n逆境回能 · %s%s，剩余 %d 场".formatted(role, reward, player.remainingEffectCount(Effect.ADRENALINE));
        }
        if (player.consumeEffect(Effect.DOUBLE_COINS)) {
            notice += "\n双倍金币 · %s额外 +%d 金币，剩余 %d 场".formatted(role, income,
                player.remainingEffectCount(Effect.DOUBLE_COINS));
            income = Math.multiplyExact(income, 2);
        }
        member.setCoins(Math.addExact(member.getCoins(), income));
        return notice;
    }

    /** 宝箱不能再开出宝箱。普通掉落仅抽取在售、价格不高于 15 金币的道具。 */
    private BotFencingItem randomItem(boolean ordinaryOnly) {
        List<BotFencingItem> pool = botFencingItemRepository.findByEnabledTrueOrderById().stream()
            .filter(item -> item.getEffect() != Effect.CHEST && (!ordinaryOnly || item.getPrice() <= DROP_PRICE_LIMIT))
            .toList();
        return pool.isEmpty() ? null : pool.get(ThreadLocalRandom.current().nextInt(pool.size()));
    }

    /** 购买、开箱和掉落统一保存入包时的道具效果。 */
    private static void store(BotFencer player, BotFencingItem item) {
        player.store(
            new FencingStockDTO(item.getId(), item.getName(), item.getIcon(), item.getEffect(), item.getTier(), 1));
    }

    /** 文字与图片共享同一份规则，避免参数更新后两处说明不一致。 */
    private static FencingOutcomeDTO guide(String trigger) {
        GuideVO guide = new GuideVO(
            GUIDE.commands().stream().map(rule -> new RuleVO(trigger + " " + rule.label(), rule.detail())).toList(),
            GUIDE.events(), GUIDE.terms());
        StringBuilder text = new StringBuilder("击剑 · 自愿参与的群内游戏");
        for (List<RuleVO> section : List.of(guide.commands(), guide.events()))
            for (RuleVO rule : section)
                text.append("\n").append(rule.label()).append(" · ").append(rule.detail());
        return new FencingOutcomeDTO(true, text.append("\n").append(guide.terms()).toString(), List.of(), guide);
    }

    /** 两次限量查询得到本群正负榜。图片与文字均不包含渠道提及对象或平台标识。 */
    private FencingOutcomeDTO ranking(BotGroup group, long viewerId) {
        long groupId = group.getId();
        PageRequest page = PageRequest.of(0, RANK_LIMIT);
        List<RankVO> positive = rankRows(group, viewerId, botFencerRepository.longest(groupId, page));
        List<RankVO> negative = rankRows(group, viewerId, botFencerRepository.shortest(groupId, page));
        RankingVO ranking = new RankingVO(positive, negative, "优先显示群名片 · 暂无昵称时显示 QQ 尾号");
        StringBuilder text = new StringBuilder("击剑排行 · 正榜 TOP " + RANK_LIMIT);
        appendRanking(text, positive);
        text.append("\n\n负榜 TOP ").append(RANK_LIMIT);
        appendRanking(text, negative);
        return new FencingOutcomeDTO(true, text.append("\n").append(ranking.hint()).toString(), List.of(), ranking);
    }

    /** 只传展示名和本人标记给模板，不能用同名、改名或昵称中的提及串定位玩家。 */
    private List<RankVO> rankRows(BotGroup group, long viewerId, List<FencingRankDTO> rows) {
        return rows.stream().map(row -> {
            boolean self = row.memberId() == viewerId;
            String name = rankName(group, row);
            return new RankVO(name, "%+d cm".formatted(row.lengthCm()), self);
        }).toList();
    }

    /** 本机未命中时只展示尾号，不暴露完整账号或官方 OpenID。 */
    private String rankName(BotGroup group, FencingRankDTO row) {
        String name = groupMemberNameCache.findName(group, row.qqId(), row.memberOpenid());
        if (name != null)
            return name;
        String qqId = row.qqId();
        return qqId != null && qqId.length() > 4 ? "尾号 " + qqId.substring(qqId.length() - 4) : "昵称未同步";
    }

    /** 无渲染能力时也保留名次、本人标记和带符号长度。 */
    private static void appendRanking(StringBuilder text, List<RankVO> rows) {
        if (rows.isEmpty())
            text.append("\n暂无上榜玩家");
        int place = 0;
        for (RankVO row : rows)
            text.append("\n").append(++place).append(". ")
                .append(row.name().replace('@', '＠').replace('[', '［').replace('<', '＜'))
                .append(row.self() ? "（我）" : "").append("  ").append(row.length());
    }

    /** 金币扣款、入包及角色消息摘要同事务，重复投递不会重复入包。 */
    private FencingOutcomeDTO buy(BotFencer player, BotGroupMember member, long itemId, String trigger) {
        BotFencingItem item = botFencingItemRepository.findById(itemId).filter(BotFencingItem::isEnabled).orElse(null);
        if (item == null)
            return reject("道具不存在或已下架，发送「" + trigger + " 商店」查看编号");
        entityManager.refresh(member, LockModeType.PESSIMISTIC_WRITE);
        if (!member.isEnabled())
            return reject("成员已不可用，本次未扣款");
        if (member.getCoins() < item.getPrice())
            return reject("金币不足，需要 " + item.getPrice() + " 金币，可通过签到或击剑获得");
        member.setCoins(member.getCoins() - item.getPrice());
        store(player, item);
        String hint = item.getEffect().requiresTarget() ? " @成员" : "";
        if (item.getEffect() == Effect.SHRINK || item.getEffect() == Effect.GROW)
            hint = "（默认自己，可 @成员）";
        return ok("已入背包 · " + item.getIcon() + item.getName() + " ×1 · 消耗 " + item.getPrice() + " 金币 · 余额 "
            + member.getCoins() + " 金币\n" + trigger + " 使用 " + itemId + hint);
    }

    /** 先验证目标和效果，只有实际生效或已投掷收服概率才消耗道具。 */
    private FencingOutcomeDTO use(BotFencer player, BotFencer target, long itemId, Instant now, String trigger) {
        FencingStockDTO item =
            player.getInventory().stream().filter(stock -> stock.itemId() == itemId).findFirst().orElse(null);
        if (item == null)
            return reject("背包没有该道具，请先购买");
        Effect effect = item.effect();
        boolean requiresTarget = effect.requiresTarget();
        if (requiresTarget && target == null)
            return reject("请指定道具目标，例如「" + trigger + " 使用 " + itemId + " @成员」");
        if (!requiresTarget && effect != Effect.SHRINK && effect != Effect.GROW && target != null)
            return reject("此道具仅限本人使用，请移除目标");
        if (target != null && protectedNow(target, now))
            return reject("目标处于保护期，道具已保留");
        String result;
        BotFencer recipient = target == null ? player : target;
        // 重复施加诅咒等无效操作须先拒绝，避免扣除对手的护盾或本人的库存。
        if (effect == Effect.CURSE && target.hasEffect(effect))
            return reject("目标的诅咒仍生效，道具已保留");
        if (effect == Effect.CURSE && protectedNow(player, now))
            return reject("保护期内无法施加诅咒，道具已保留");
        if (effect == Effect.CAPTURE) {
            if (target.getLengthCm() >= 0 || target.bound(now) || player.bound(now)
                || !contracts(target, now).isEmpty())
                return reject("目标须为负长度，双方均自由且不能嵌套契约");
            if (contracts(player, now).size() >= 3)
                return reject("契约已满，最多 3 人");
        }
        if (effect == Effect.EXTEND && (!target.bound(now) || !player.getId().equals(target.getOwnerId())))
            return reject("仅可巩固自己的有效契约");
        if (effect == Effect.EXTEND
            && target.getOwnedUntil().plus(Duration.ofHours(item.tier())).isAfter(now.plus(CONTRACT.multipliedBy(2))))
            return reject("续约后剩余时间会超过 48 小时，道具已保留");
        if (effect == Effect.SIPHON && (target.getLengthCm() <= player.getLengthCm() || protectedNow(player, now)))
            return reject("仅可在未受保护时向比自己长的玩家使用，道具已保留");
        if (target != null && effect == Effect.SHRINK && target.getLengthCm() == -LENGTH_LIMIT_CM)
            return reject("长度已到边界，道具已保留");
        // 先通过目标与效果校验再扣减。反射镜拦截后直接结算，保留同一目标的护盾。
        if (target != null && effect == Effect.SHRINK && target.consumeEffect(Effect.MIRROR)) {
            player.consume(item);
            int before = player.getLengthCm();
            player.setLengthCm(Math.max(-LENGTH_LIMIT_CM, before - LENGTH_STEP_CM));
            return playerReply(true, player.getGroupId(),
                "@对手 触发反射镜 · @本人 " + before + " cm → " + player.getLengthCm() + " cm · 消耗 " + item.name(),
                List.of(target.getId(), player.getId()));
        }
        if (target != null && (requiresTarget || effect == Effect.SHRINK) && target.consumeEffect(Effect.GUARD)) {
            player.consume(item);
            return playerReply(true, player.getGroupId(), "@成员 的一次性护盾抵挡了 " + item.name() + "，双方道具均已消耗",
                List.of(target.getId()));
        }
        switch (effect) {
            case HASTE -> {
                if (player.getReadyAt() == null || !player.getReadyAt().isAfter(now) || protectedNow(player, now))
                    return reject("仅在对战冷却中且未受保护时可用，道具已保留");
                player.setReadyAt(null);
                result = "本人对战冷却已解除，对手冷却不变";
            }
            case SIPHON -> {
                int transfer = Math.min(SIPHON_CM, target.getLengthCm() - player.getLengthCm());
                player.setLengthCm(player.getLengthCm() + transfer);
                target.setLengthCm(target.getLengthCm() - transfer);
                result = "@成员 -" + transfer + " cm，本人 +" + transfer + " cm";
            }
            case MAGNET, MIRROR, RAGE, GUARD, LIFE_STEAL, DOUBLE_COINS, CRIT_IMMUNITY, COMBO_RUSH, ADRENALINE,
                CURSE -> {
                if (!recipient.activateEffect(effect))
                    return reject(effect.getLabel() + "仍生效，道具已保留");
                result = description(effect, item.tier());
            }
            case CHEST -> {
                BotFencingItem gift = randomItem(false);
                if (gift == null)
                    return reject("暂无可开出的道具，宝箱已保留");
                store(player, gift);
                result = "宝箱开出 " + gift.getIcon() + gift.getName() + " ×1";
            }
            case GROW, SHRINK, DICE -> {
                int before = recipient.getLengthCm();
                int delta = effect == Effect.GROW ? LENGTH_STEP_CM : -LENGTH_STEP_CM;
                if (effect == Effect.DICE)
                    delta = fencingDuelRoller.signedDelta(1, 30);
                int after = Math.clamp(before + delta, -LENGTH_LIMIT_CM, LENGTH_LIMIT_CM);
                if (before == after && effect != Effect.DICE)
                    return reject("长度已到边界，道具已保留");
                recipient.setLengthCm(after);
                result = "@玩家 " + before + " cm → " + after + " cm（%+d）".formatted(after - before);
            }
            case CAPTURE -> {
                result = capture(player, target, item.tier(), now);
            }
            case EXTEND -> {
                Instant end = target.getOwnedUntil().plus(Duration.ofHours(item.tier()));
                target.setOwnedUntil(end);
                result = "与 @成员 的契约延长 " + item.tier() + " 小时";
            }
            case RELEASE, SHIELD -> {
                if (effect == Effect.RELEASE && !player.bound(now))
                    return reject("当前没有需要解除的契约");
                if (effect == Effect.SHIELD && protectedNow(player, now))
                    return reject("保护仍有效，道具已保留");
                if (effect == Effect.RELEASE)
                    player.release();
                Instant until = now.plus(Duration.ofHours(item.tier()));
                if (!protectedNow(player, now) || player.getProtectedUntil().isBefore(until))
                    player.setProtectedUntil(until);
                result =
                    (effect == Effect.RELEASE ? "已解除契约 · " : "") + "保护剩余 " + remaining(player.getProtectedUntil(), now);
            }
            default -> throw new IllegalStateException("未实现的击剑道具效果");
        }
        player.consume(item);
        String message = result + " · 消耗 " + item.icon() + item.name() + " ×1";
        if (requiresTarget || effect == Effect.GROW || effect == Effect.SHRINK || effect == Effect.DICE)
            return playerReply(true, player.getGroupId(), message, List.of(recipient.getId()));
        return ok(message);
    }

    /** 每级增加十个百分点，每负一厘米增加两点，最多九成。 */
    private static String capture(BotFencer player, BotFencer target, int tier, Instant now) {
        int chance = Math.min(90, 15 + tier * 10 - target.getLengthCm() * 2);
        if (ThreadLocalRandom.current().nextInt(100) >= chance)
            return "收服 @成员 失败 · 成功率 " + chance + "%";
        target.setOwnerId(player.getId());
        target.setOwnedUntil(now.plus(CONTRACT));
        return "收服 @成员 成功 · 成功率 " + chance + "% · 24 小时后自动解除";
    }

    /** 商店直接读取在售规格，变价和上下架不影响已持有的物品。 */
    private FencingOutcomeDTO shop(long balance, String trigger) {
        List<
            ItemVO> items =
                botFencingItemRepository
                    .findByEnabledTrueOrderById().stream().map(item -> new ItemVO(item.getId(), item.getIcon(),
                        item.getName(), description(item.getEffect(), item.getTier()), item.getPrice() + " 金币"))
                    .toList();
        return itemCard("击剑商店", new ItemsVO("余额 " + balance + " 金币", items, trigger + " 购买 道具号 · 购买后存入背包"));
    }

    /** 按实际持有规格列出可使用道具。 */
    private static FencingOutcomeDTO bag(BotFencer player, String trigger) {
        List<ItemVO> items = player.getInventory().stream().map(item -> new ItemVO(item.itemId(), item.icon(),
            item.name(), description(item.effect(), item.tier()), "×" + item.quantity())).toList();
        long count = player.getInventory().stream().mapToLong(FencingStockDTO::quantity).sum();
        return itemCard("我的背包", new ItemsVO("共 " + count + " 件", items,
            items.isEmpty() ? "背包为空，发送「" + trigger + " 商店」选购" : trigger + " 使用 道具号 [@成员] · 同号先买先用"));
    }

    /** 回退文字与卡片使用同一批数据，避免再次读取道具或余额。 */
    private static FencingOutcomeDTO itemCard(String title, ItemsVO card) {
        StringBuilder text = new StringBuilder(title).append(" · ").append(card.summary());
        for (ItemVO item : card.items())
            text.append("\n#").append(item.itemId()).append(' ').append(item.icon()).append(item.name()).append(' ')
                .append(item.amount()).append(" · ").append(item.detail());
        return new FencingOutcomeDTO(true, text.append("\n").append(card.hint()).toString(), List.of(), card);
    }

    /** 在售和已入包的道具使用相同的效果说明。 */
    private static String description(Effect effect, int tier) {
        return switch (effect) {
            case HASTE -> "立即清除本人对战冷却";
            case SIPHON -> "从更长的对手转移最多 " + SIPHON_CM + " cm 给自己";
            case MAGNET -> "接下来 %d 场基础增长概率 %d%%".formatted(effect.getRounds(), FencingDuelRoller.MAGNET_PERCENT);
            case CURSE ->
                "@成员 接下来 %d 场基础增长概率降至 %d%%".formatted(effect.getRounds(), 100 - FencingDuelRoller.MAGNET_PERCENT);
            case LIFE_STEAL -> "%d 场内对手缩短时吸取最多 %d cm".formatted(effect.getRounds(), LIFE_STEAL_CM);
            case DOUBLE_COINS -> "接下来 " + effect.getRounds() + " 场本人对战金币翻倍";
            case CRIT_IMMUNITY -> "抵挡一次暴击或超级暴击造成的缩短";
            case COMBO_RUSH -> "%d 场内普通增长转暴击，概率 %d%%→%d%%".formatted(effect.getRounds(), RUSH_STEP_PERCENT,
                effect.getRounds() * RUSH_STEP_PERCENT);
            case ADRENALINE -> "%d 场内每净减 1 cm 得 1 金币，每场最多 %d 枚".formatted(effect.getRounds(), ADRENALINE_MAX_COINS);
            case MIRROR -> "反射一次他人的缩短药水";
            case DICE -> "随机增减 1～30 cm";
            case RAGE -> "下一场必定暴击";
            case GUARD -> "挡一次收服、巩固、缩短、虹吸或诅咒";
            case CHEST -> "随机获得一件非宝箱在售道具";
            case SHRINK -> "长度 −" + LENGTH_STEP_CM + " cm · 自己或 @成员";
            case GROW -> "长度 +" + LENGTH_STEP_CM + " cm · 自己或 @成员";
            case CAPTURE -> "收服 " + (15 + 10 * tier) + "% 起，每负 1 cm 加 2%，最高 90%";
            case SHIELD -> "保护 " + tier + " 小时";
            case RELEASE -> "解契并保护 " + tier + " 小时";
            case EXTEND -> "巩固契约 +" + tier + " 小时";
        };
    }

    /** 仅供群成员删除和身份合并使用，避免留下指向已删除角色的契约。 */
    private void removeFencer(BotFencer player) {
        botFencerRepository.findByGroupIdAndOwnerId(player.getGroupId(), player.getId()).forEach(BotFencer::release);
        botFencerRepository.delete(player);
    }

    /** 删除群时随群事务清理。 */
    @EventListener
    public void onGroupDeleted(BotGroupDeletingEvent event) {
        botFencerRepository.deleteAllByGroupId(event.groupId());
    }

    /** 成员被删除时解除其关系。 */
    @EventListener
    public void onMemberDeleted(BotGroupMemberDeletingEvent event) {
        botFencerRepository.findByGroupIdAndMemberId(event.groupId(), event.memberId()).ifPresent(player -> {
            removeFencer(player);
        });
    }

    /** 合并身份时保留主角色，只有来源角色时整体迁移，层级关系不叠加。 */
    @Override
    public void mergeReferences(long groupId, long sourceMemberId, long targetMemberId) {
        botFencerRepository.findByGroupIdAndMemberId(groupId, sourceMemberId).ifPresent(source -> {
            BotFencer target = botFencerRepository.findByGroupIdAndMemberId(groupId, targetMemberId).orElse(null);
            if (target == null)
                source.setMemberId(targetMemberId);
            else {
                source.getInventory().forEach(target::store);
                target
                    .setRecentActions(RecentOperationKeys.merge(target.getRecentActions(), source.getRecentActions()));
                target.mergeEffectsFrom(source);
                removeFencer(source);
            }
        });
    }

    /** 返回本群内可参与的另一名玩家。 */
    private BotFencer opponent(BotFencer player, FencingMoveDTO move, BotMessageContext context) {
        return botGroupMemberIdentityResolver
            .findByPlatformIdentity(player.getGroupId(), context.platform(), move.mentionedId())
            .filter(member -> member.isEnabled() && member.getId() != player.getMemberId())
            .flatMap(member -> botFencerRepository.findByGroupIdAndMemberId(player.getGroupId(), member.getId()))
            .filter(BotFencer::isActive).orElse(null);
    }

    /** 最多返回三份有效契约。 */
    private List<BotFencer> contracts(BotFencer player, Instant now) {
        return botFencerRepository.findByGroupIdAndOwnerIdAndOwnedUntilAfterOrderById(player.getGroupId(),
            player.getId(), now);
    }

    /** 使用当前时点计算有效保护。 */
    private static boolean protectedNow(BotFencer player, Instant now) {
        return player.getProtectedUntil() != null && player.getProtectedUntil().isAfter(now);
    }

    /** 按展示顺序登记关系双方。只有查自己或领取时传入余额和保护状态。 */
    private FencingOutcomeDTO profile(BotFencer player, Long coins, Instant now, Action action) {
        List<Long> ids = new ArrayList<>();
        ids.add(player.getId());
        StringBuilder state = new StringBuilder();
        if (action == Action.JOIN)
            state.append("领取成功 · ");
        if (action == Action.LIST)
            state.append("本群契约 · ");
        state.append("@玩家 · ").append(player.getLengthCm()).append(" cm");
        if (player.bound(now)) {
            ids.add(player.getOwnerId());
            state.append(" · 契约成员\n持有人 @成员 · 剩余 ").append(remaining(player.getOwnedUntil(), now));
        } else {
            List<BotFencer> roster = contracts(player, now);
            if (roster.isEmpty())
                state.append(action == Action.LIST ? " · 暂无生效契约" : " · 自由");
            else
                state.append(" · 持有 ").append(roster.size()).append(" 份契约");
            for (BotFencer row : roster) {
                ids.add(row.getId());
                state.append("\n契约成员 @成员 · ").append(row.getLengthCm()).append(" cm · 剩余 ")
                    .append(remaining(row.getOwnedUntil(), now));
            }
        }
        if (coins != null) {
            state.append("\n余额 ").append(coins).append(" 金币");
            for (Effect effect : Effect.values()) {
                if (!player.hasEffect(effect))
                    continue;
                state.append(" · ").append(effect.getLabel());
                if (effect.getRounds() > 0)
                    state.append("剩余 ").append(player.remainingEffectCount(effect)).append(" 场");
            }
            if (protectedNow(player, now))
                state.append(" · 保护 ").append(remaining(player.getProtectedUntil(), now));
        }
        if (action == Action.JOIN)
            state.append("\n").append(JOIN_TERMS);
        return playerReply(true, player.getGroupId(), state.toString(), ids);
    }

    /** 群内一次批量读取，按原位置绑定角色。缺失身份只保留称谓，不输出数据库编号或平台账号。 */
    private FencingOutcomeDTO playerReply(boolean success, long groupId, String message, List<Long> ids) {
        Map<Long, FencingParticipantDTO> participants = botFencerRepository.participants(groupId, ids).stream()
            .collect(Collectors.toMap(FencingParticipantDTO::playerId, Function.identity()));
        List<BotMemberMention> mentions = new ArrayList<>();
        Matcher labels = PLAYER_LABEL.matcher(message);
        for (Long id : ids) {
            if (!labels.find())
                throw new IllegalStateException("击剑回复缺少玩家位置");
            FencingParticipantDTO member = participants.get(id);
            if (member != null)
                mentions.add(new BotMemberMention(labels.start(), labels.end(), member.qqId(), member.memberOpenid()));
        }
        return new FencingOutcomeDTO(success, message, List.copyOf(mentions), null);
    }

    /** 时间向上取整，避免显示零秒但操作仍被拒绝。 */
    private static String remaining(Instant end, Instant now) {
        long seconds = Duration.between(now, end).plusNanos(999_999_999).toSeconds();
        return seconds < 60 ? seconds + " 秒" : (seconds + 59) / 60 + " 分钟";
    }

    /** 有效的群游戏操作。 */
    private static FencingOutcomeDTO ok(String message) {
        return new FencingOutcomeDTO(true, message, List.of(), null);
    }

    /** 不满足游戏条件时不计费。 */
    private static FencingOutcomeDTO reject(String message) {
        return new FencingOutcomeDTO(false, message, List.of(), null);
    }

    /** {@inheritDoc} */
    @Override
    public List<FencingItemDTO> items() {
        return botFencingItemRepository.findAll(Sort.by("id")).stream().map(FencingServiceImpl::itemView).toList();
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public FencingItemDTO save(FencingItemDTO item) {
        BusinessAssert
            .isTrue(
                item != null && item.name() != null && !item.name().isBlank() && item.name().length() <= 24
                    && item.icon() != null && item.icon().length() <= 16 && item.icon().matches("\\X")
                    && item.icon().codePoints().anyMatch(code -> Character.getType(code) == Character.OTHER_SYMBOL)
                    && item.name().chars().noneMatch(Character::isISOControl) && item.effect() != null
                    && item.tier() >= 1 && item.tier() <= 5 && item.price() >= 1 && item.price() <= 1_000_000,
                FencingErrorCode.INVALID_ITEM);
        BotFencingItem stored = item.id() == null ? new BotFencingItem() : botFencingItemRepository.findById(item.id())
            .orElseThrow(() -> new BusinessException(FencingErrorCode.MISSING_ITEM));
        BusinessAssert.isTrue(stored.getVersion() == item.version(), FencingErrorCode.STALE_ITEM);
        stored.setName(item.name().strip());
        stored.setIcon(item.icon());
        stored.setTier(item.tier());
        stored.setPrice(item.price());
        stored.setEffect(item.effect());
        stored.setEnabled(item.enabled());
        return itemView(botFencingItemRepository.saveAndFlush(stored));
    }

    /** 商店实体仅在服务内读取。 */
    private static FencingItemDTO itemView(BotFencingItem item) {
        return new FencingItemDTO(item.getId(), item.getName(), item.getIcon(), item.getEffect(), item.getTier(),
            item.getPrice(), item.isEnabled(), item.getVersion());
    }
}
