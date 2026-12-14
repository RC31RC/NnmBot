package com.nnm.bot.warframe.persistent.official.pojo.entity.upgrades;

import com.nnm.bot.warframe.persistent.official.pojo.entity.support.OfficialChildRow;
import jakarta.persistence.Column;
import jakarta.persistence.ConstraintMode;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** 源 UPGRADE mergeOptions/items 的固定业务列；由生成器和契约测试共同维护。 */
@Getter
@Setter
@Entity
@Table(name = "wf_official_upgrade_mergeoptions_items")
public class OfficialUpgradeMergeOptionsItems extends OfficialChildRow {
    /** 本表记录是否缺失、为空或属于特定 JSON 类型。 */
    @Column(name = "root_state")
    private Short rootState;

    /** 配方的第一条来源词条代码是否缺失、为空或属于特定 JSON 类型。 */
    @Column(name = "primaryingredient_state")
    private Short primaryIngredientState;

    /** 配方的第一条来源词条代码。 */
    @Column(name = "primaryingredient", columnDefinition = "TEXT")
    private String primaryIngredient;

    /** 配方生成的复合词条代码是否缺失、为空或属于特定 JSON 类型。 */
    @Column(name = "resulttag_state")
    private Short resultTagState;

    /** 配方生成的复合词条代码。 */
    @Column(name = "resulttag", columnDefinition = "TEXT")
    private String resultTag;

    /** 配方的第二条来源词条代码是否缺失、为空或属于特定 JSON 类型。 */
    @Column(name = "secondaryingredient_state")
    private Short secondaryIngredientState;

    /** 配方的第二条来源词条代码。 */
    @Column(name = "secondaryingredient", columnDefinition = "TEXT")
    private String secondaryIngredient;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "bkey", nullable = false, foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    private OfficialUpgradeRoot parent;
}
