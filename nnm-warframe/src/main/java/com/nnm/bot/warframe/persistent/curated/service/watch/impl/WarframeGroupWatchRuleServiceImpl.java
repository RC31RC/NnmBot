package com.nnm.bot.warframe.persistent.curated.service.watch.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.core.group.service.BotGroupMemberService;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeWatchErrorCode;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeGroupWatchRuleDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.entity.watch.WarframeGroupWatchRule;
import com.nnm.bot.warframe.persistent.curated.repository.watch.WarframeGroupWatchRuleRepository;
import com.nnm.bot.warframe.persistent.curated.service.watch.WarframeGroupWatchRuleService;
import jakarta.annotation.Resource;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 管理群成员订阅规则的持久化及查询。 */
@Service
public class WarframeGroupWatchRuleServiceImpl implements WarframeGroupWatchRuleService {

    @Resource
    private WarframeGroupWatchRuleRepository warframeGroupWatchRuleRepository;

    /** 与删群、删成员及成员合并共用成员行锁，保持规则归属有效。 */
    @Resource
    private BotGroupMemberService botGroupMemberService;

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
    @Override
    @Transactional
    public WarframeGroupWatchRuleDTO create(long groupId, long memberId, String watchType, String watchKey,
        String watchValue) {
        lockMember(groupId, memberId);
        String normalizedType = watchType == null ? "" : CharSequenceUtil.trim(watchType);
        String normalizedKey = watchKey == null ? "" : CharSequenceUtil.trim(watchKey);
        String normalizedValue = watchValue == null ? "" : CharSequenceUtil.trim(watchValue);
        return WarframeGroupWatchRuleDTO.from(
            warframeGroupWatchRuleRepository.findFirstByGroupIdAndMemberIdAndWatchTypeAndWatchKeyAndWatchValue(groupId,
                memberId, normalizedType, normalizedKey, normalizedValue).map(this::reenable).orElseGet(() -> {
                    WarframeGroupWatchRule rule = new WarframeGroupWatchRule();
                    rule.setGroupId(groupId);
                    rule.setMemberId(memberId);
                    rule.setWatchType(normalizedType);
                    rule.setWatchKey(normalizedKey);
                    rule.setWatchValue(normalizedValue);
                    return warframeGroupWatchRuleRepository.save(rule);
                }));
    }

    /**
     * 重新启用已有订阅规则，并显式保存当前状态。
     *
     * @param rule 规则。
     * @return 游戏资料分组订阅监控规则对象。
     */
    private WarframeGroupWatchRule reenable(WarframeGroupWatchRule rule) {
        if (!rule.isEnabled() || !rule.isNotifyEnabled()) {
            rule.setEnabled(true);
            rule.setNotifyEnabled(true);
            return warframeGroupWatchRuleRepository.save(rule);
        }
        return rule;
    }

    /** 按规则主键取消，按钮翻页或列表变化都不会改变目标。 */
    @Override
    @Transactional
    public Optional<WarframeGroupWatchRuleDTO> disableOwnedRule(long groupId, long memberId, long ruleId) {
        lockMember(groupId, memberId);
        return warframeGroupWatchRuleRepository.findByIdAndGroupIdAndMemberId(ruleId, groupId, memberId)
            .filter(WarframeGroupWatchRule::isEnabled).map(rule -> {
                rule.setEnabled(false);
                return WarframeGroupWatchRuleDTO.from(rule);
            });
    }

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
    @Override
    @Transactional
    public boolean disable(long groupId, long memberId, String watchType, String watchKey, String watchValue) {
        lockMember(groupId, memberId);
        String normalizedType = watchType == null ? "" : CharSequenceUtil.trim(watchType);
        String normalizedKey = watchKey == null ? "*" : CharSequenceUtil.trim(watchKey);
        String normalizedValue = watchValue == null ? "" : CharSequenceUtil.trim(watchValue);
        List<WarframeGroupWatchRule> rules = "*".equals(normalizedKey)
            ? warframeGroupWatchRuleRepository.findAllByGroupIdAndMemberIdAndWatchTypeAndWatchValueAndEnabledTrue(
                groupId, memberId, normalizedType, normalizedValue)
            : warframeGroupWatchRuleRepository
                .findAllByGroupIdAndMemberIdAndWatchTypeAndWatchKeyAndWatchValueAndEnabledTrue(groupId, memberId,
                    normalizedType, normalizedKey, normalizedValue);
        if (CollUtil.isEmpty(rules)) {
            return false;
        }
        rules.forEach(rule -> rule.setEnabled(false));
        warframeGroupWatchRuleRepository.saveAll(rules);
        return true;
    }

    /**
     * 锁定成员。
     *
     * @param groupId 群组标识
     * @param memberId 群成员标识
     */
    private void lockMember(long groupId, long memberId) {
        botGroupMemberService.lockMemberId(memberId, groupId)
            .orElseThrow(() -> new BusinessException(WarframeWatchErrorCode.MEMBER_NOT_FOUND));
    }

    /**
     * 查询当前启用的订阅规则。
     *
     * @return 按当前条件筛选或转换后的数据集合。
     */
    @Override
    @Transactional(readOnly = true)
    public List<WarframeGroupWatchRuleDTO> findEnabledRules() {
        return warframeGroupWatchRuleRepository.findActiveMemberRules().stream().map(WarframeGroupWatchRuleDTO::from)
            .toList();
    }

    /**
     * 查找有效通知标识集合。
     *
     * @param ids 标识集合
     * @return 匹配到的长整数集合
     */
    @Override
    @Transactional(readOnly = true)
    public Set<Long> findActiveNotificationIds(Collection<Long> ids) {
        return ids.isEmpty() ? Set.of() : warframeGroupWatchRuleRepository.findActiveNotificationIds(ids);
    }

    /**
     * 查询当前启用的订阅规则。
     *
     * @param groupId 订阅所属群组的本地主键。
     * @return 按当前条件筛选或转换后的数据集合。
     */
    @Override
    @Transactional(readOnly = true)
    public List<WarframeGroupWatchRuleDTO> findEnabledRules(long groupId) {
        return warframeGroupWatchRuleRepository.findAllProjectedByGroupIdAndEnabledTrue(groupId);
    }

    /**
     * 查询当前启用的订阅规则。
     *
     * @param groupId 订阅所属群组的本地主键。
     * @param memberId 订阅所属群成员的本地主键。
     * @return 按当前条件筛选或转换后的数据集合。
     */
    @Override
    @Transactional(readOnly = true)
    public List<WarframeGroupWatchRuleDTO> findEnabledRules(long groupId, long memberId) {
        return warframeGroupWatchRuleRepository.findAllProjectedByGroupIdAndMemberIdAndEnabledTrue(groupId, memberId);
    }

    /** 在群或成员删除事务中同步完成清理，失败时整体回滚。 */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void deleteGroupRules(long groupId) {
        warframeGroupWatchRuleRepository.deleteAllByGroupId(groupId);
        warframeGroupWatchRuleRepository.flush();
    }

    /** 在群或成员删除事务中同步完成清理，失败时整体回滚。 */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void deleteMemberRules(long groupId, long memberId) {
        warframeGroupWatchRuleRepository.deleteAllByGroupIdAndMemberId(groupId, memberId);
        warframeGroupWatchRuleRepository.flush();
    }
}
