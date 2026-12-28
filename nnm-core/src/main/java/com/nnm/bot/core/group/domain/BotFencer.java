package com.nnm.bot.core.group.domain;

import com.nnm.bot.core.group.constant.FencingConstants.Effect;
import com.nnm.bot.core.group.pojo.dto.FencingEffectDTO;
import com.nnm.bot.core.group.pojo.dto.FencingStockDTO;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** 群内自愿参与的击剑角色。成员身份由群成员表解析，角色主键仅供内部关联。 */
@Entity
@Table(name = "bot_fencer")
@Getter
@Setter
public class BotFencer {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private long groupId;
    private long memberId;
    private boolean active;
    private int lengthCm;
    private Instant readyAt;
    private Instant protectedUntil;
    private Long ownerId;
    private Instant ownedUntil;
    /** 最近的成功消息摘要用于去重，不保存对战内容。 */
    @Column(nullable = false, length = 1055)
    private String recentActions = "";
    /** 仅保存未用完的道具批次，按购买顺序消费。 */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private List<FencingStockDTO> inventory = new ArrayList<>();
    /** 已生效的状态按效果编码区分，同类道具共享状态，与尚未使用的库存分开。 */
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private Map<Effect, FencingEffectDTO> effects = new EnumMap<>(Effect.class);

    /** 有效状态不重复装备，也不刷新剩余场数。调用方只在成功后扣减库存。 */
    public boolean activateEffect(Effect effect) {
        FencingEffectDTO initial;
        if (effect.getRounds() > 0)
            initial = new FencingEffectDTO(effect.getRounds(), null);
        else
            initial = switch (effect) {
                case MIRROR, RAGE, GUARD, CRIT_IMMUNITY -> new FencingEffectDTO(null, 1);
                default -> throw new IllegalArgumentException("该道具没有可装备的持续效果");
            };
        return effects.putIfAbsent(effect, initial) == null;
    }

    /** 检查触发条件时保留余量，实际结算再消耗。 */
    public boolean hasEffect(Effect effect) {
        return effects.containsKey(effect);
    }

    /** 未装备或已耗尽时返回零。 */
    public int remainingEffectCount(Effect effect) {
        FencingEffectDTO state = effects.get(effect);
        return state == null ? 0 : state.remaining();
    }

    /** 仅在满足触发条件后调用，返回是否实际消耗。最后一次触发直接移除键。 */
    public boolean consumeEffect(Effect effect) {
        if (!hasEffect(effect))
            return false;
        effects.computeIfPresent(effect, (key, state) -> state.consumeOne());
        return true;
    }

    /** 合并群成员身份时取同种效果的较大余量，单次装备不叠加。 */
    public void mergeEffectsFrom(BotFencer source) {
        source.effects.forEach((effect, incoming) -> effects.merge(effect, incoming,
            (held, added) -> held.remaining() >= added.remaining() ? held : added));
    }

    /** 同编号的最新一批规格一致时叠加，保留旧批次的使用顺序。 */
    public void store(FencingStockDTO incoming) {
        for (int i = inventory.size() - 1; i >= 0; i--) {
            FencingStockDTO held = inventory.get(i);
            if (held.itemId() != incoming.itemId())
                continue;
            if (held.withQuantity(incoming.quantity()).equals(incoming)) {
                inventory.set(i, held.withQuantity(Math.addExact(held.quantity(), incoming.quantity())));
                return;
            }
            break;
        }
        inventory.add(incoming);
    }

    /** 成功使用后扣除库存，最后一件直接移除该批次。 */
    public void consume(FencingStockDTO item) {
        int index = inventory.indexOf(item);
        if (item.quantity() == 1)
            inventory.remove(index);
        else
            inventory.set(index, item.withQuantity(item.quantity() - 1));
    }

    /** 按时点判断契约，过期无需轮询清理。 */
    public boolean bound(Instant now) {
        return ownedUntil != null && ownedUntil.isAfter(now);
    }

    /** 解契令生效或归属角色被删除时清空关系。正常到期按时间判断。 */
    public void release() {
        ownerId = null;
        ownedUntil = null;
    }
}
