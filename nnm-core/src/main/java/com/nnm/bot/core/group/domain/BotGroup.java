package com.nnm.bot.core.group.domain;

import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.plugin.constant.CommandTemplateConstants;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

/** 一个真实 QQ 群在本系统中的成员、积分和订阅边界。 */
@Getter
@Setter
@Entity
@Table(name = "bot_group")
public class BotGroup {

    /** 数据库主键。 */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @JdbcTypeCode(SqlTypes.INTEGER)
    private Long id;

    /** 群组显示名称。 */
    @Column(nullable = false, length = 160)
    private String name;

    /** 群组用途说明。 */
    @Column(length = 255)
    private String description;

    /** 用于该逻辑群组命令图片的模板主题。 */
    @Column(name = "template_theme_id", nullable = false)
    private long templateThemeId = CommandTemplateConstants.DEFAULT_THEME_ID;

    /** 真实 QQ 群的数字群号，供 OneBot 实例共享。 */
    @Column(name = "onebot_group_id", length = 160)
    private String oneBotGroupId;

    /** 同一真实群在指定 QQ 官方机器人下的群 OpenID。 */
    @Column(name = "qq_official_group_openid", length = 160)
    private String qqOfficialGroupOpenid;

    /** 群 OpenID 的命名空间所属实例，配置此字段不授予该实例处理权限。 */
    @Column(name = "qq_official_bot_instance_id")
    private Long qqOfficialBotInstanceId;

    /** 是否启用该逻辑群组。 */
    @Column(nullable = false)
    private boolean enabled = true;

    /** 创建时间。 */
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    /** 最后更新时间。 */
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    /** 清空现有 QQ 官方群标识及其归属实例。 */
    public void clearOfficialConversation() {
        qqOfficialGroupOpenid = null;
        qqOfficialBotInstanceId = null;
    }

    /**
     * 返回指定实例可用于识别此真实群的渠道标识。
     *
     * @param platform 实例接入平台。
     * @param instanceId 实例主键。
     * @return 适用的群标识，未配置或 OpenID 属于其他实例时为 null。
     */
    public String conversationKey(BotPlatform platform, Long instanceId) {
        return switch (platform) {
            case ONEBOT -> oneBotGroupId;
            case QQ_OFFICIAL -> instanceId.equals(qqOfficialBotInstanceId) ? qqOfficialGroupOpenid : null;
        };
    }

    /** 在新记录首次持久化前初始化创建与修改时间。 */
    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        createdAt = now;
        updatedAt = now;
    }

    /** 在记录更新前写入最近修改时间。 */
    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
