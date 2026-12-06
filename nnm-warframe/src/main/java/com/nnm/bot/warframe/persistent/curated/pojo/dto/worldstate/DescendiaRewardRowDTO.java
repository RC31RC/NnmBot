package com.nnm.bot.warframe.persistent.curated.pojo.dto.worldstate;

import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityRowDTO;

/** 数据库人工维护楼层奖池的非受管读取投影。 */
public interface DescendiaRewardRowDTO extends WarframeCommunityRowDTO {

    /**
     * 读取楼层数值。
     *
     * @return 楼层数值
     */
    Integer getFloorNumber();

    /**
     * 读取{@code difficulty}。
     *
     * @return {@code Difficulty}文本
     */
    String getDifficulty();

    /**
     * 读取标签。
     *
     * @return 标签文本
     */
    String getLabel();

    /**
     * 读取官方池键。
     *
     * @return 对应的读取官方池键
     */
    String getOfficialPoolKey();

    /**
     * 读取预期池名称。
     *
     * @return 预期池名称文本
     */
    String getExpectedPoolName();

    /**
     * 读取条目数量覆盖。
     *
     * @return 条目数量覆盖
     */
    Integer getItemCountOverride();

    /**
     * 读取备注。
     *
     * @return 备注文本
     */
    String getNote();

    /**
     * 判断{@code guaranteed}是否成立。
     *
     * @return {@code guaranteed}是否成立
     */
    boolean isGuaranteed();

    /**
     * 读取来源 URL。
     *
     * @return 构造或解析后的地址
     */
    String getSourceUrl();
}
