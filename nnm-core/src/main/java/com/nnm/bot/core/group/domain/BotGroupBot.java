package com.nnm.bot.core.group.domain;

import com.nnm.bot.core.channel.constant.BotPlatform;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** 授予一个机器人实例在已登记真实群聊中提供服务的绑定。 */
@Getter
@Setter
@Entity
@Table(name = "bot_group_bot")
public class BotGroupBot {

    /** 数据库主键。 */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 群聊标识从所属逻辑群组统一取得。 */
    @ManyToOne(optional = false)
    @JoinColumn(name = "group_id", nullable = false)
    private BotGroup group;

    /** 绑定的机器人实例主键。 */
    @Column(name = "bot_instance_id", nullable = false)
    private Long botInstanceId;

    /** 机器人所属平台，用于限制同群的 QQ 官方授权数。 */
    @Column(nullable = false, length = 32)
    private String platform;

    /** 是否启用该机器人在群组中的绑定。 */
    @Column(nullable = false)
    private boolean enabled = true;

    /** 数值越小越优先；能力不足或离线的实例不参与回复选择。 */
    @Column(name = "reply_priority", nullable = false)
    private int replyPriority = 100;

    /**
     * 获取群组标识。
     *
     * @return 群组标识
     */
    public Long getGroupId() {
        return group.getId();
    }

    /** @return 群组登记给本实例平台的真实群标识。 */
    public String getScopeKey() {
        return group.conversationKey(BotPlatform.valueOf(platform), botInstanceId);
    }
}
