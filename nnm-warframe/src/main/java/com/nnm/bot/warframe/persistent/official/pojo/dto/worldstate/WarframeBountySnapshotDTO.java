package com.nnm.bot.warframe.persistent.official.pojo.dto.worldstate;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.text.CharSequenceUtil;
import java.util.List;
import java.util.Map;

/** 已采纳的赏金节点、挑战和候选池。 */
public record WarframeBountySnapshotDTO(Map<String, ReferenceDTO> nodes, Map<String, ReferenceDTO> challenges,
    Map<String, List<BountyPoolDTO>> pools) {
    /**
     * 检查星图和挑战是否足以支撑动态数据补全。
     *
     * @return 满足本方法说明的业务条件时返回真，否则返回假。
     */
    public boolean available() {
        return CollUtil.isNotEmpty(nodes) && CollUtil.isNotEmpty(challenges);
    }

    /**
     * 解析动态引用所需的官方静态字段。
     *
     * @param key 原始引用键
     * @param nameZh 中文名称
     * @param nameEn 英文名称
     * @param descriptionZh 中文说明
     * @param missionType 已翻译任务类型
     * @param systemName 所属星球或区域
     * @param missionTypeKey 任务类型原始代码
     */
    public record ReferenceDTO(String key, String nameZh, String nameEn, String descriptionZh, String missionType,
        String systemName, String missionTypeKey) {
        /**
         * 优先返回中文名称，缺少时使用英文名称。
         *
         * @return 展示名称对应的文本。
         */
        public String displayName() {
            return CharSequenceUtil.isBlank(nameZh) ? nameEn : nameZh;
        }
    }

    /**
     * 一个静态候选奖励池，不代表本轮必然奖励。
     *
     * @param id 奖励池标识
     * @param name 奖励池名称
     * @param sourceName 供业务关联使用的掉落表原始标题
     * @param rewards 候选奖励名称
     * @param minLevel 静态定义的最低敌人等级；未知时为空
     * @param maxLevel 静态定义的最高敌人等级；未知时为空
     */
    public record BountyPoolDTO(String id, String name, String sourceName, List<WarframeBountyPoolRewardDTO> rewards,
        Integer minLevel, Integer maxLevel) {
    }
}
