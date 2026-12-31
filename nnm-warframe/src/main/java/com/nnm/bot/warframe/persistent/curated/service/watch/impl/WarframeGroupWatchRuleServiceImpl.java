package com.nnm.bot.warframe.persistent.curated.service.watch.impl;

import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.core.group.service.BotGroupMemberService;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeWatchErrorCode;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeGroupWatchRuleDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeSubscriptionCreationDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeSubscriptionSpecDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.entity.watch.WarframeGroupWatchRule;
import com.nnm.bot.warframe.persistent.curated.repository.watch.WarframeGroupWatchRuleRepository;
import com.nnm.bot.warframe.persistent.curated.service.watch.WarframeGroupWatchRuleService;
import com.nnm.bot.warframe.persistent.curated.service.watch.WarframeSubscriptionValidationService;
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

    /** 写入边界复核目录，覆盖管理端和普通命令，也防止确认期间静态资料变化。 */
    @Resource
    private WarframeSubscriptionValidationService warframeSubscriptionValidationService;
    @Resource
    private WarframeGroupWatchRuleRepository warframeGroupWatchRuleRepository;

    /** 与删群、删成员及成员合并共用成员行锁，保持规则归属有效。 */
    @Resource
    private BotGroupMemberService botGroupMemberService;

    /** 成员锁串行化重复请求，已存在的规则保留管理员设置的两个开关。 */
    @Override
    @Transactional
    public WarframeSubscriptionCreationDTO create(long groupId, long memberId, String watchType, String watchKey,
        String watchValue) {
        warframeSubscriptionValidationService
            .validate(new WarframeSubscriptionSpecDTO(watchType, watchKey, watchValue));
        lockMember(groupId, memberId);
        String type = watchType.strip();
        String key = watchKey.strip();
        String value = watchValue.strip();
        Optional<WarframeGroupWatchRule> existing = warframeGroupWatchRuleRepository
            .findFirstByGroupIdAndMemberIdAndWatchTypeAndWatchKeyAndWatchValue(groupId, memberId, type, key, value);
        if (existing.isPresent()) {
            WarframeGroupWatchRule rule = existing.get();
            BusinessAssert.isTrue(rule.isEnabled(), WarframeWatchErrorCode.SUBSCRIPTION_DISABLED);
            return new WarframeSubscriptionCreationDTO(WarframeGroupWatchRuleDTO.from(rule), false);
        }
        WarframeGroupWatchRule created = new WarframeGroupWatchRule();
        created.setGroupId(groupId);
        created.setMemberId(memberId);
        created.setWatchType(type);
        created.setWatchKey(key);
        created.setWatchValue(value);
        return new WarframeSubscriptionCreationDTO(
            WarframeGroupWatchRuleDTO.from(warframeGroupWatchRuleRepository.save(created)), true);
    }

    /** 只删除当前成员的完整匹配项。星号也作为具体规则值，不能扩大为同主题批量删除。 */
    @Override
    @Transactional
    public boolean cancel(long groupId, long memberId, WarframeSubscriptionSpecDTO spec) {
        lockMember(groupId, memberId);
        Optional<WarframeGroupWatchRule> owned =
            warframeGroupWatchRuleRepository.findFirstByGroupIdAndMemberIdAndWatchTypeAndWatchKeyAndWatchValue(groupId,
                memberId, spec.type(), spec.key(), spec.value()).filter(WarframeGroupWatchRule::isEnabled);
        owned.ifPresent(warframeGroupWatchRuleRepository::delete);
        return owned.isPresent();
    }

    /** 先锁定当前成员，再按归属查单条。使用同一事务取得回执，避免额外查询或删除重订的新规则。 */
    @Override
    @Transactional
    public Optional<WarframeGroupWatchRuleDTO> cancelById(long groupId, long memberId, long ruleId) {
        lockMember(groupId, memberId);
        return warframeGroupWatchRuleRepository.findByGroupIdAndMemberIdAndIdAndEnabledTrue(groupId, memberId, ruleId)
            .map(rule -> {
                WarframeGroupWatchRuleDTO cancelled = WarframeGroupWatchRuleDTO.from(rule);
                warframeGroupWatchRuleRepository.delete(rule);
                return cancelled;
            });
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
