package com.nnm.bot.warframe.persistent.curated.pojo.dto.reference;

/** 外部字段到已知目标的社区映射读取投影。 */
public interface WarframeCommunityReferenceMappingDTO extends WarframeCommunityRowDTO {
    /**
     * 读取映射作用域。
     *
     * @return 映射作用域文本
     */
    String getMappingScope();

    /**
     * 读取来源键。
     *
     * @return 对应的读取来源键
     */
    String getSourceKey();

    /**
     * 读取目标键。
     *
     * @return 对应的读取目标键
     */
    String getTargetKey();
}
