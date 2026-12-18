package com.nnm.bot.warframe.persistent.curated.service.watch;

import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeGroupWatchRuleDTO;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** 管理群成员所配置的订阅规则。 */
public interface WarframeGroupWatchRuleService {
    /** 仅停用本群当前成员拥有的指定规则，已取消或他人的规则返回空。 */
    Optional<WarframeGroupWatchRuleDTO> disableOwnedRule(long groupId, long memberId, long ruleId);

    /**
     * 创建新的业务记录。
     *
     * @param groupId 订阅所属群组的本地主键。
     * @param memberId 订阅所属群成员的本地主键。
     * @param watchType 订阅监控类型。
     * @param watchKey 订阅监控键。
     * @param watchValue 订阅监控值。
     * @return 游戏资料分组订阅监控规则对象。
     */
    WarframeGroupWatchRuleDTO create(long groupId, long memberId, String watchType, String watchKey, String watchValue);

    /**
     * 判断是否满足停用条件。
     *
     * @param groupId 订阅所属群组的本地主键。
     * @param memberId 订阅所属群成员的本地主键。
     * @param watchType 订阅监控类型。
     * @param watchKey 订阅监控键。
     * @param watchValue 订阅监控值。
     * @return 满足本方法说明的业务条件时返回真，否则返回假。
     */
    boolean disable(long groupId, long memberId, String watchType, String watchKey, String watchValue);

    /**
     * 查询当前启用的订阅规则。
     *
     * @return 按当前条件筛选或转换后的数据集合。
     */
    List<WarframeGroupWatchRuleDTO> findEnabledRules();

    /**
     * 投递前复核本轮已经匹配的订阅开关。
     *
     * @param ids 本轮匹配的规则主键。
     * @return 仍启用且允许通知的规则主键。
     */
    Set<Long> findActiveNotificationIds(Collection<Long> ids);

    /**
     * 查询当前启用的订阅规则。
     *
     * @param groupId 订阅所属群组的本地主键。
     * @return 按当前条件筛选或转换后的数据集合。
     */
    List<WarframeGroupWatchRuleDTO> findEnabledRules(long groupId);

    /**
     * 查询当前启用的订阅规则。
     *
     * @param groupId 订阅所属群组的本地主键。
     * @param memberId 订阅所属群成员的本地主键。
     * @return 按当前条件筛选或转换后的数据集合。
     */
    List<WarframeGroupWatchRuleDTO> findEnabledRules(long groupId, long memberId);

    /** 群组删除前清理其全部订阅规则。 */
    void deleteGroupRules(long groupId);

    /** 成员删除前清理其全部订阅规则。 */
    void deleteMemberRules(long groupId, long memberId);
}
