package com.nnm.bot.admin.pojo.entity.bot.command;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** 一套供逻辑群组选用的命令图片模板。 */
@Getter
@Setter
@Entity
@Table(name = "bot_template_theme")
public class BotTemplateTheme {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 同一套主题在管理端显示的名称。 */
    @Column(nullable = false, length = 100)
    private String name;

    /** 主题风格或用途的简要说明。 */
    @Column(nullable = false, length = 255)
    private String description = "";
}
