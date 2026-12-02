package com.nnm.bot.warframe.persistent.curated.pojo.entity.reference;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** 以适用武器范围与无序词条对标识的一条裂罅融合配方。 */
@Getter
@Setter
@Entity
@Table(name = "wf_community_riven_splice")
public class WarframeCommunityRivenSplice extends WarframeCommunityRow {
    /** 配方适用全部、枪械或近战类裂罅。 */
    @Column(nullable = false, length = 20)
    private String weaponFamily;
    /** 字典序较小的官方词条代码。 */
    @Column(nullable = false, length = 100)
    private String firstAttribute;
    @Column(nullable = false, length = 100)
    private String secondAttribute;
    /** 合并后得到的官方词条代码。 */
    @Column(nullable = false, length = 100)
    private String resultAttribute;
}
