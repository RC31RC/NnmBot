package com.nnm.bot.warframe.persistent.curated.pojo.dto.reference;

/** 融合配方审核及运行时共用的只读行投影。 */
public interface WarframeCommunityRivenSpliceDTO extends WarframeCommunityRowDTO {
    String getWeaponFamily();

    String getFirstAttribute();

    String getSecondAttribute();

    String getResultAttribute();
}
