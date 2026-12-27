package com.nnm.bot.core.group.domain;

import com.nnm.bot.core.group.pojo.dto.FencingStockDTO;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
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
    private int luckyRounds;
    private boolean mirrorReady;
    private boolean rageReady;
    private boolean guardReady;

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
