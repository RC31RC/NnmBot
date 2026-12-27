package com.nnm.bot.core.group.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 逻辑群组成员，不要求先成为后台系统用户。 */
@Getter
@Setter
@Entity
@Table(name = "bot_group_member")
public class BotGroupMember {
    /** 数据库主键。 */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 逻辑群组主键。 */
    @Column(name = "group_id", nullable = false)
    private Long groupId;

    /** OneBot 侧的 QQ 号，也是逻辑成员的主要跨渠道关联键。 */
    @Column(name = "qq_id", length = 32)
    private String qqId;

    /** QQ 官方机器人提供的群成员 OpenID。 */
    @Column(name = "member_openid", length = 160)
    private String memberOpenid;

    /** QQ 号和 OpenID 的关联时间。 */
    @Column(name = "qq_bound_at")
    private LocalDateTime qqBoundAt;

    /** 是否允许该成员参与群组功能；OneBot 离群事件会自动停用。 */
    @Column(nullable = false)
    private boolean enabled = true;

    /** 群内游戏金币，与积分独立结算。未领取角色也能通过签到积累。 */
    @Column(nullable = false)
    private long coins;

    /** 当前可用积分余额。 */
    @Column(nullable = false)
    private long points;

    /** 累计获得积分。 */
    @Column(name = "total_earned", nullable = false)
    private long totalEarned;

    /** 累计消耗积分。 */
    @Column(name = "total_spent", nullable = false)
    private long totalSpent;

    /** 累计已结算的签到次数，角色合并时累加。 */
    @Column(nullable = false)
    private long signInDays;

    /** 签到按北京时间自然日去重，不受近期操作窗口淘汰影响。 */
    private LocalDate lastSignIn;

    /** 仅供近期扣费、发奖和调整去重。 */
    @Column(nullable = false, length = 1055)
    private String recentPointKeys = "";

    /** 乐观锁版本号，避免并发积分更新覆盖。 */
    @Version
    @Column(nullable = false)
    private int version;

    /** @return 当前 QQ 号和 OpenID 已经建立关联时为真 */
    public boolean hasQqBinding() {
        return qqBoundAt != null && qqId != null && memberOpenid != null;
    }
}
