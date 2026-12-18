package com.nnm.bot.warframe.persistent.curated.service.watch;

import com.nnm.bot.warframe.persistent.curated.pojo.vo.watch.WarframeMemberSubscriptionVO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeSubscriptionUpdateDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeSubscriptionCreateDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.vo.watch.WarframeSubscriptionTopicVO;
import java.util.List;

/** 面向后台管理群成员的世界事件订阅。 */
public interface WarframeSubscriptionManagementService {

    /** @return 管理端可配置的主题和筛选约束。 */
    List<WarframeSubscriptionTopicVO> topics();

    /**
     * 添加主题订阅，重复条件沿用已有规则与投递记录。
     *
     * @param groupId 逻辑群组主键。
     * @param memberId 当前群成员主键。
     * @param warframeSubscriptionCreateDTO 主题与筛选条件。
     */
    void create(long groupId, long memberId, WarframeSubscriptionCreateDTO warframeSubscriptionCreateDTO);

    /**
     * 查询并返回当前条件下的业务列表。
     *
     * @param groupId 订阅所属群组的本地主键。
     * @param memberId 订阅所属群成员的本地主键。
     * @return 按当前条件筛选或转换后的数据集合。
     */
    List<WarframeMemberSubscriptionVO> list(long groupId, long memberId);

    /**
     * 校验权限与输入后更新成员订阅规则。
     *
     * @param groupId 订阅所属群组的本地主键。
     * @param memberId 订阅所属群成员的本地主键。
     * @param ruleId 规则标识。
     * @param warframeSubscriptionUpdateDTO 本次新增、修改或执行操作使用的已接收参数。
     */
    void update(long groupId, long memberId, long ruleId, WarframeSubscriptionUpdateDTO warframeSubscriptionUpdateDTO);

    /**
     * 校验权限后删除成员订阅规则，并维护关联资源。
     *
     * @param groupId 订阅所属群组的本地主键。
     * @param memberId 订阅所属群成员的本地主键。
     * @param ruleId 规则标识。
     */
    void delete(long groupId, long memberId, long ruleId);
}
