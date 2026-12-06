package com.nnm.bot.admin.pojo.entity.bot.command;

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

import java.time.LocalDateTime;

/** 一份主题下可分配给命令回复场景的 HTML。 */
@Getter
@Setter
@Entity
@Table(name = "bot_command_template")
public class BotCommandTemplate {

    /** 数据库主键。 */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 模板所属主题。 */
    @Column(name = "theme_id", nullable = false)
    private long themeId;

    /** 主题内唯一的模板编码。 */
    @Column(name = "template_code", nullable = false, length = 80)
    private String templateCode;

    /** 模板显示名称。 */
    @Column(nullable = false, length = 100)
    private String name;

    /** 所属命令主键，使用应用层逻辑关联，不建立数据库外键。 */
    @Column(name = "command_id")
    private Long commandId;

    /** 插件声明的模板场景。未分配的历史草稿为空，不能参与渲染。 */
    @Column(length = 48)
    private String scene;

    /** 使用 Thymeleaf 表达式的完整 HTML 内容。 */
    @Column(name = "html_content", nullable = false, columnDefinition = "TEXT")
    private String htmlContent;

    /** 是否允许命令引用该模板。 */
    @Column(nullable = false)
    private boolean enabled = true;

    /** 创建时间。 */
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    /** 最后更新时间。 */
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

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
