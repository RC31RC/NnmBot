package com.nnm.bot.warframe.persistent.curated.service.watch.impl;

import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.core.group.domain.BotGroupMember;
import com.nnm.bot.core.group.service.BotGroupMemberService;
import com.nnm.bot.core.group.service.BotGroupService;
import com.nnm.bot.core.group.service.CanonicalMemberResolver;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeSubscriptionTopic;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeWatchErrorCode;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeGroupWatchRuleDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeSubscriptionCreateDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeSubscriptionSpecDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeSubscriptionUpdateDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.entity.watch.WarframeGroupWatchRule;
import com.nnm.bot.warframe.persistent.curated.pojo.vo.watch.WarframeMemberSubscriptionVO;
import com.nnm.bot.warframe.persistent.curated.pojo.vo.watch.WarframeSubscriptionTopicVO;
import com.nnm.bot.warframe.persistent.curated.repository.watch.WarframeGroupWatchRuleRepository;
import com.nnm.bot.warframe.persistent.curated.service.watch.WarframeGroupWatchRuleService;
import com.nnm.bot.warframe.persistent.curated.service.watch.WarframeSubscriptionManagementService;
import jakarta.annotation.Resource;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WarframeSubscriptionManagementServiceImpl implements WarframeSubscriptionManagementService {
    @Resource
    private BotGroupService botGroupService;
    @Resource
    private BotGroupMemberService botGroupMemberService;
    @Resource
    private CanonicalMemberResolver canonicalMemberResolver;
    @Resource
    private WarframeGroupWatchRuleRepository warframeGroupWatchRuleRepository;
    /** 与机器人命令共用订阅创建和重复条件校验。 */
    @Resource
    private WarframeGroupWatchRuleService warframeGroupWatchRuleService;

    /**
     * 返回符合当前条件的{@code topics}集合。
     *
     * @return 匹配到的Warframe订阅{@code Topic}VO列表
     */
    @Override
    public List<WarframeSubscriptionTopicVO> topics() {
        return WarframeSubscriptionTopic
            .configurableTopics().stream().map(topic -> new WarframeSubscriptionTopicVO(topic.getType(),
                topic.getLabel(), topic.isFilterable(), topic.isWebOnly(), topic.isBounty(), topic.getDefaultBonus()))
            .toList();
    }

    /**
     * 创建Warframe订阅管理。
     *
     * @param groupId 群组标识
     * @param memberId 群成员标识
     * @param warframeSubscriptionCreate Warframe订阅创建
     */
    @Override
    @Transactional
    public void create(long groupId, long memberId, WarframeSubscriptionCreateDTO warframeSubscriptionCreate) {
        WarframeSubscriptionSpecDTO spec =
            BusinessAssert.notNull(WarframeSubscriptionSpecDTO.fromSelection(warframeSubscriptionCreate.type(),
                warframeSubscriptionCreate.condition()), WarframeWatchErrorCode.SUBSCRIPTION_CONDITION_INVALID);
        long canonicalId = requireMember(groupId, memberId, true);
        warframeGroupWatchRuleService.create(groupId, canonicalId, spec.type(), spec.key(), spec.value());
    }

    /**
     * 查询并返回当前条件下的业务列表。
     *
     * @param groupId 订阅所属群组的本地主键。
     * @param memberId 订阅所属群成员的本地主键。
     * @return 按当前条件筛选或转换后的数据集合。
     */
    @Override
    public List<WarframeMemberSubscriptionVO> list(long groupId, long memberId) {
        long canonicalId = requireMember(groupId, memberId, false);
        return warframeGroupWatchRuleRepository.findAllProjectedByGroupIdAndMemberId(groupId, canonicalId).stream()
            .sorted(Comparator.comparing(WarframeGroupWatchRuleDTO::getId))
            .map(rule -> new WarframeMemberSubscriptionVO(rule.getId(), rule.getWatchType(), rule.getWatchKey(),
                rule.getWatchValue(), rule.isEnabled(), rule.isNotifyEnabled(), rule.getCreatedAt(),
                rule.getUpdatedAt()))
            .toList();
    }

    /**
     * 校验权限与输入后更新成员订阅规则。
     *
     * @param groupId 订阅所属群组的本地主键。
     * @param memberId 订阅所属群成员的本地主键。
     * @param ruleId 规则标识。
     * @param warframeSubscriptionUpdate 本次新增、修改或执行操作使用的已接收参数。
     */
    @Override
    @Transactional
    public void update(long groupId, long memberId, long ruleId,
        WarframeSubscriptionUpdateDTO warframeSubscriptionUpdate) {
        long canonicalId = requireMember(groupId, memberId, true);
        WarframeGroupWatchRule rule = requireRule(groupId, canonicalId, ruleId);
        rule.setEnabled(warframeSubscriptionUpdate.enabled());
        rule.setNotifyEnabled(warframeSubscriptionUpdate.notifyEnabled());
        warframeGroupWatchRuleRepository.save(rule);
    }

    /**
     * 校验权限后删除成员订阅规则，并维护关联资源。
     *
     * @param groupId 订阅所属群组的本地主键。
     * @param memberId 订阅所属群成员的本地主键。
     * @param ruleId 规则标识。
     */
    @Override
    @Transactional
    public void delete(long groupId, long memberId, long ruleId) {
        long canonicalId = requireMember(groupId, memberId, true);
        warframeGroupWatchRuleRepository.delete(requireRule(groupId, canonicalId, ruleId));
    }

    /**
     * 校验当前作用域成员并读取其业务上下文。
     *
     * @param groupId 订阅所属群组的本地主键。
     * @param memberId 订阅所属群成员的本地主键。
     * @param forWrite 对应写入。
     * @return 当前操作计算或读取的数值。
     */
    private long requireMember(long groupId, long memberId, boolean forWrite) {
        BusinessAssert.isTrue(botGroupService.groupExists(groupId), WarframeWatchErrorCode.GROUP_NOT_FOUND);
        long canonicalId = canonicalMemberResolver.resolve(groupId, memberId);
        BotGroupMember member = (forWrite ? botGroupMemberService.lockMember(canonicalId, groupId)
            : botGroupMemberService.findMember(canonicalId).filter(value -> value.getGroupId().equals(groupId)))
            .orElse(null);
        BusinessAssert.notNull(member, WarframeWatchErrorCode.MEMBER_NOT_FOUND);
        return canonicalId;
    }

    /**
     * 校验并读取当前作用域有权访问的订阅规则。
     *
     * @param groupId 订阅所属群组的本地主键。
     * @param memberId 订阅所属群成员的本地主键。
     * @param ruleId 规则标识。
     * @return 游戏资料分组订阅监控规则对象。
     */
    private WarframeGroupWatchRule requireRule(long groupId, long memberId, long ruleId) {
        WarframeGroupWatchRule rule = warframeGroupWatchRuleRepository.findFirstById(ruleId)
            .filter(value -> value.getGroupId().equals(groupId) && value.getMemberId().equals(memberId)).orElse(null);
        return BusinessAssert.notNull(rule, WarframeWatchErrorCode.SUBSCRIPTION_NOT_FOUND);
    }
}
