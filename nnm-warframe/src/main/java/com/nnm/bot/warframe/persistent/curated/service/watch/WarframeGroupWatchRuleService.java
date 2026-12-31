package com.nnm.bot.warframe.persistent.curated.service.watch;

import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeGroupWatchRuleDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeSubscriptionCreationDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeSubscriptionSpecDTO;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** 管理群成员所配置的订阅规则。 */
public interface WarframeGroupWatchRuleService {
    /**
     * 在同一成员锁内新增规则或返回已存在的有效规则，供命令区分写入和重复请求。
     *
     * @param groupId 订阅所属群组的本地主键。
     * @param memberId 订阅所属群成员的本地主键。
     * @param watchType 订阅监控类型。
     * @param watchKey 订阅监控键。
     * @param watchValue 订阅监控值。
     * @return 有效规则及本次是否新增。
     */
    WarframeSubscriptionCreationDTO create(long groupId, long memberId, String watchType, String watchKey,
        String watchValue);

    /** 按本群当前成员与完整订阅条件删除，未命中或已禁用时返回 false。 */
    boolean cancel(long groupId, long memberId, WarframeSubscriptionSpecDTO spec);

    /** 按本群本人订阅编号删除并返回被删除的条件；不区分越权、未找到和已取消。 */
    Optional<WarframeGroupWatchRuleDTO> cancelById(long groupId, long memberId, long ruleId);

    /** 读取所有参与后台匹配的规则。 */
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
