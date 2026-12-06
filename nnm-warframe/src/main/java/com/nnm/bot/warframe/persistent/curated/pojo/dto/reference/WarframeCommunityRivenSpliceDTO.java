package com.nnm.bot.warframe.persistent.curated.pojo.dto.reference;

/** 融合配方审核及运行时共用的只读行投影。 */
public interface WarframeCommunityRivenSpliceDTO extends WarframeCommunityRowDTO {
    /**
     * 读取武器武器族。
     *
     * @return 武器武器族文本
     */
    String getWeaponFamily();

    /**
     * 读取第一项词条。
     *
     * @return 第一项词条文本
     */
    String getFirstAttribute();

    /**
     * 读取{@code second}词条。
     *
     * @return {@code Second}词条文本
     */
    String getSecondAttribute();

    /**
     * 读取结果词条。
     *
     * @return 结果词条文本
     */
    String getResultAttribute();
}
