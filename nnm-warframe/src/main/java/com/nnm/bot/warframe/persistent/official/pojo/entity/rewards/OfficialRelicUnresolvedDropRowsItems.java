package com.nnm.bot.warframe.persistent.official.pojo.entity.rewards;

import com.nnm.bot.warframe.persistent.official.pojo.entity.support.OfficialChildRow;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.ConstraintMode;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.util.List;
import java.util.ArrayList;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;

/** 源 RELIC unresolvedDropRows/items 的固定业务列；由生成器和契约测试共同维护。 */
@Getter
@Setter
@Entity
@Table(name = "wf_official_relic_unresolveddroprows_items")
public class OfficialRelicUnresolvedDropRowsItems extends OfficialChildRow {
    /** 本表记录是否缺失、为空或属于特定 JSON 类型。 */
    @Column(name = "root_state")
    private Short rootState;

    /** 可能对应的遗物官方标识列表是否缺失、为空或属于特定 JSON 类型。 */
    @Column(name = "candidaterelicids_state")
    private Short candidateRelicIdsState;

    /** 分类是否缺失、为空或属于特定 JSON 类型。 */
    @Column(name = "category_state")
    private Short categoryState;

    /** 分类。 */
    @Column(name = "category", columnDefinition = "TEXT")
    private String category;

    /** 几率解析状态是否缺失、为空或属于特定 JSON 类型。 */
    @Column(name = "chanceresolution_state")
    private Short chanceResolutionState;

    /** 几率解析状态。 */
    @Column(name = "chanceresolution", columnDefinition = "TEXT")
    private String chanceResolution;

    /** 掉落几率百分比是否缺失、为空或属于特定 JSON 类型。 */
    @Column(name = "dropchancepercent_state")
    private Short dropChancePercentState;

    /** 掉落几率百分比。 */
    @Column(name = "dropchancepercent", columnDefinition = "NUMERIC")
    private BigDecimal dropChancePercent;

    /** 分组列表是否缺失、为空或属于特定 JSON 类型。 */
    @Column(name = "groups_state")
    private Short groupsState;

    /** 物品的图标状态是否缺失、为空或属于特定 JSON 类型。 */
    @Column(name = "item_iconstatus_state")
    private Short itemIconStatusState;

    /** 物品的图标状态。 */
    @Column(name = "item_iconstatus", columnDefinition = "TEXT")
    private String itemIconStatus;

    /** 物品的图标地址是否缺失、为空或属于特定 JSON 类型。 */
    @Column(name = "item_iconurl_state")
    private Short itemIconUrlState;

    /** 物品的图标地址。 */
    @Column(name = "item_iconurl", columnDefinition = "TEXT")
    private String itemIconUrl;

    /** 物品的物品数量是否缺失、为空或属于特定 JSON 类型。 */
    @Column(name = "item_itemcount_state")
    private Short itemItemCountState;

    /** 物品的物品数量。 */
    @Column(name = "item_itemcount", columnDefinition = "NUMERIC")
    private BigDecimal itemItemCount;

    /** 物品的名称是否缺失、为空或属于特定 JSON 类型。 */
    @Column(name = "item_name_state")
    private Short itemNameState;

    /** 物品的名称。 */
    @Column(name = "item_name", columnDefinition = "TEXT")
    private String itemName;

    /** 物品的英文名称是否缺失、为空或属于特定 JSON 类型。 */
    @Column(name = "item_nameen_state")
    private Short itemNameEnState;

    /** 物品的英文名称。 */
    @Column(name = "item_nameen", columnDefinition = "TEXT")
    private String itemNameEn;

    /** 物品的中文名称是否缺失、为空或属于特定 JSON 类型。 */
    @Column(name = "item_namezh_state")
    private Short itemNameZhState;

    /** 物品的中文名称。 */
    @Column(name = "item_namezh", columnDefinition = "TEXT")
    private String itemNameZh;

    /** 物品的解析状态是否缺失、为空或属于特定 JSON 类型。 */
    @Column(name = "item_resolution_state")
    private Short itemResolutionState;

    /** 物品的解析状态。 */
    @Column(name = "item_resolution", columnDefinition = "TEXT")
    private String itemResolution;

    /** 物品的唯一标识是否缺失、为空或属于特定 JSON 类型。 */
    @Column(name = "item_uniquename_state")
    private Short itemUniqueNameState;

    /** 物品的唯一标识。 */
    @Column(name = "item_uniquename", columnDefinition = "TEXT")
    private String itemUniqueName;

    /** 概率是否缺失、为空或属于特定 JSON 类型。 */
    @Column(name = "probability_state")
    private Short probabilityState;

    /** 概率。 */
    @Column(name = "probability", columnDefinition = "NUMERIC")
    private BigDecimal probability;

    /** 稀有度是否缺失、为空或属于特定 JSON 类型。 */
    @Column(name = "rarity_state")
    private Short rarityState;

    /** 稀有度。 */
    @Column(name = "rarity", columnDefinition = "TEXT")
    private String rarity;

    /** 精炼等级是否缺失、为空或属于特定 JSON 类型。 */
    @Column(name = "refinement_state")
    private Short refinementState;

    /** 精炼等级。 */
    @Column(name = "refinement", columnDefinition = "TEXT")
    private String refinement;

    /** 解析状态是否缺失、为空或属于特定 JSON 类型。 */
    @Column(name = "resolution_state")
    private Short resolutionState;

    /** 解析状态。 */
    @Column(name = "resolution", columnDefinition = "TEXT")
    private String resolution;

    /** 来源信息是否缺失、为空或属于特定 JSON 类型。 */
    @Column(name = "source_state")
    private Short sourceState;

    /** 来源信息。 */
    @Column(name = "source", columnDefinition = "TEXT")
    private String source;

    /** 官方掉落表的原始概率文本是否缺失、为空或属于特定 JSON 类型。 */
    @Column(name = "sourcechancetext_state")
    private Short sourceChanceTextState;

    /** 官方掉落表的原始概率文本。 */
    @Column(name = "sourcechancetext", columnDefinition = "TEXT")
    private String sourceChanceText;

    /** 官方掉落表中的遗物原名是否缺失、为空或属于特定 JSON 类型。 */
    @Column(name = "sourcerelicname_state")
    private Short sourceRelicNameState;

    /** 官方掉落表中的遗物原名。 */
    @Column(name = "sourcerelicname", columnDefinition = "TEXT")
    private String sourceRelicName;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "bkey", nullable = false, foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    private OfficialRelicRoot parent;

    @OneToMany(mappedBy = "parent", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<
        OfficialRelicUnresolvedDropRowsItemsCandidateRelicIdsItems> officialRelicUnresolvedDropRowsItemsCandidateRelicIdsItemsRows =
            new ArrayList<>();

    @OneToMany(mappedBy = "parent", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<OfficialRelicUnresolvedDropRowsItemsGroupsItems> officialRelicUnresolvedDropRowsItemsGroupsItemsRows =
        new ArrayList<>();
}
