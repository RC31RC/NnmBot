package com.nnm.bot.core.group.domain;

import com.nnm.bot.core.group.constant.FencingConstants.Effect;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.Setter;

/** 可用金币购买的商店道具。 */
@Entity
@Table(name = "bot_fencing_item")
@Getter
@Setter
public class BotFencingItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(length = 24)
    private String name;
    @Column(length = 16)
    private String icon;
    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private Effect effect;
    private int tier;
    private int price;
    private boolean enabled;
    @Version
    private long version;
}
