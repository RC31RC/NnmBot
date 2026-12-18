package com.nnm.bot.core.channel.runtime;

import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.core.channel.constant.BotChannelErrorCode;
import com.nnm.bot.core.channel.model.BotChannelInstanceRecord;
import com.nnm.bot.core.channel.port.BotChannelInstanceProvider;
import com.nnm.bot.core.channel.topology.BotTopologyLoader;
import com.nnm.bot.core.channel.topology.BotTopologySnapshot;
import com.nnm.bot.core.config.ClusterProperties;
import com.nnm.bot.core.group.domain.BotGroup;
import com.nnm.bot.core.group.domain.BotGroupBot;
import com.nnm.bot.core.group.service.BotGroupBindingService;
import com.nnm.bot.core.group.service.BotGroupService;
import io.github.rdt.redisson.lease.RedisOwnerLeaseService.Lease;
import io.github.rdt.redisson.lease.RedisOwnerLeaseService;
import io.github.rdt.state.SharedStateStore;
import jakarta.annotation.Resource;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/** 按实际所有权规划拓扑变更，不直接修改绑定或连接。 */
@Component
public class BotConnectionPlacementCoordinator {
    @Resource
    private BotChannelInstanceProvider botChannelInstanceProvider;
    @Resource
    private BotGroupBindingService botGroupBindingService;
    @Resource
    private BotGroupService botGroupService;
    @Resource
    private RedisOwnerLeaseService redisOwnerLeaseService;
    @Resource
    private SharedStateStore sharedStateStore;
    @Resource
    private ClusterProperties clusterProperties;
    @Resource
    private BotTopologyLoader botTopologyLoader;

    /**
     * 预览绑定变更涉及的连接迁移。
     *
     * @param candidate 候选
     * @return 方案
     */
    public Plan preview(BotGroupBot candidate) {
        // 预检查和提交校验直接读取一致的数据库快照，不使用可能尚未刷新的 JVM 配置。
        BotTopologySnapshot current = botTopologyLoader.load();
        List<BotGroupBot> existing =
            current.bindings().values().stream().flatMap(List::stream).map(binding -> binding.entity()).toList();
        List<BotGroupBot> proposed = new ArrayList<>(existing.stream()
            .filter(binding -> candidate.getId() == null || !candidate.getId().equals(binding.getId())).toList());
        proposed.add(candidate);
        Set<Long> enabled = current.groups().values().stream().filter(group -> group.enabled()).map(group -> group.id())
            .collect(Collectors.toSet());
        Map<String, String> placement =
            BotTopologySnapshot.computeConnectionGroups(current.instances(), proposed, enabled);
        String revision = candidate.getGroupId() + ":" + candidate.getId() + ":" + candidate.getBotInstanceId() + ":"
            + candidate.getPlatform() + ":" + candidate.getScopeKey() + ":" + candidate.isEnabled();
        BotChannelInstanceRecord instance = current.instances().get(candidate.getBotInstanceId());
        List<String> touched = candidate.isEnabled() && enabled.contains(candidate.getGroupId()) && instance != null
            ? Stream.of(placement.get(instance.instanceId())).filter(Objects::nonNull).toList() : List.of();
        return planTopologyChange(revision, current, placement, touched);
    }

    /**
     * 预览启停群组涉及的连接迁移。
     *
     * @param groupId 群组标识
     * @param enabled 启用
     * @return 方案
     */
    public Plan previewGroup(long groupId, boolean enabled) {
        BotTopologySnapshot current = botTopologyLoader.load();
        Set<Long> enabledGroups = current.groups().values().stream().filter(group -> group.enabled())
            .map(group -> group.id()).collect(Collectors.toCollection(HashSet::new));
        List<BotGroupBot> bindings =
            current.bindings().values().stream().flatMap(List::stream).map(binding -> binding.entity()).toList();
        if (enabled)
            enabledGroups.add(groupId);
        else
            enabledGroups.remove(groupId);
        Map<String, String> placement =
            BotTopologySnapshot.computeConnectionGroups(current.instances(), bindings, enabledGroups);
        List<
            String> touched =
                enabled
                    ? current.bindings().getOrDefault(groupId, List.of()).stream().filter(binding -> binding.enabled())
                        .map(binding -> current.instances().get(binding.botInstanceId())).filter(Objects::nonNull)
                        .map(record -> placement.get(record.instanceId())).filter(Objects::nonNull).toList()
                    : List.of();
        return planTopologyChange("group:" + groupId + ":" + enabled, current, placement, touched);
    }

    /** 用同一份变更前快照比较连接分组，批量查询归属并为受影响的分组规划迁移。 */
    private Plan planTopologyChange(String revision, BotTopologySnapshot current, Map<String, String> placement,
        List<String> touched) {
        Map<String, String> previous = current.connectionGroups();
        List<BotChannelInstanceRecord> records = List.copyOf(current.instances().values());
        List<String> affected = Stream.concat(touched.stream(), placement.entrySet().stream()
            .filter(entry -> !Objects.equals(entry.getValue(), previous.get(entry.getKey()))).map(Map.Entry::getValue))
            .distinct().sorted().toList();
        Map<String, Lease> owners =
            redisOwnerLeaseService.findAll(records.stream().map(BotConnectionPlacementCoordinator::leaseName).toList());
        List<Transfer> transfers = affected.stream().map(component -> plan(component, placement, records, owners))
            .filter(transfer -> !transfer.moves().isEmpty()).toList();
        String token = UUID.nameUUIDFromBytes((revision + ":" + transfers).getBytes(StandardCharsets.UTF_8)).toString();
        return new Plan(token, transfers);
    }

    /**
     * 返回方案。
     *
     * @param component 组件
     * @param placement 放置
     * @param records 记录集合
     * @param currentOwners 当前{@code Owners}
     * @return 传输
     */
    private Transfer plan(String component, Map<String, String> placement, List<BotChannelInstanceRecord> records,
        Map<String, Lease> currentOwners) {
        List<String> members = members(component, placement);
        List<Owner> owners = records.stream().filter(record -> members.contains(record.instanceId()))
            .sorted(Comparator.comparing(BotChannelInstanceRecord::instanceId))
            .filter(record -> currentOwners.containsKey(leaseName(record)))
            .map(record -> new Owner(record.instanceId(), currentOwners.get(leaseName(record)))).toList();
        if (owners.stream().map(owner -> owner.lease().owner()).distinct().count() < 2) {
            return new Transfer(component, members, null, List.of(), owners);
        }
        String target = owners.stream().filter(owner -> component.equals(owner.instanceId())).findFirst()
            .orElse(owners.getFirst()).lease().owner();
        Lease targetIdentity = redisOwnerLeaseService.find("node:" + target)
            .orElseThrow(() -> new BusinessException(BotChannelErrorCode.CONNECTION_TARGET_LEASE_EXPIRED));
        List<Move> moves = owners.stream().filter(owner -> !target.equals(owner.lease().owner()))
            .map(owner -> new Move(owner.instanceId(), owner.lease().owner(), target)).toList();
        return new Transfer(component, members, targetIdentity, moves, owners);
    }

    /**
     * 生成可用于重新核对的连接放置计划。
     *
     * @param candidate 候选
     * @param confirmationToken 确认令牌
     * @return 方案
     */
    public Plan prepare(BotGroupBot candidate, String confirmationToken) {
        return confirmed(preview(candidate), confirmationToken);
    }

    /**
     * 准备组。
     *
     * @param groupId 群组标识
     * @param enabled 启用
     * @param confirmationToken 确认令牌
     * @return 方案
     */
    public Plan prepareGroup(long groupId, boolean enabled, String confirmationToken) {
        return confirmed(previewGroup(groupId, enabled), confirmationToken);
    }

    /**
     * 读取管理员对连接放置方案的确认状态。
     *
     * @param plan 方案
     * @param confirmationToken 确认令牌
     * @return 方案
     */
    private Plan confirmed(Plan plan, String confirmationToken) {
        BusinessAssert.isTrue(plan.transfers().isEmpty() || Objects.equals(plan.confirmationToken(), confirmationToken),
            BotChannelErrorCode.CONNECTION_MIGRATION_RECONFIRM_REQUIRED);
        return plan;
    }

    /**
     * 确认本次连接放置变更。
     *
     * @param plan 方案
     * @param bindingId 绑定标识
     */
    public void approve(Plan plan, long bindingId) {
        approve(plan, bindingId, null);
    }

    /**
     * 确认组。
     *
     * @param plan 方案
     * @param groupId 群组标识
     */
    public void approveGroup(Plan plan, long groupId) {
        approve(plan, null, groupId);
    }

    /**
     * 确认本次连接放置变更。
     *
     * @param plan 方案
     * @param bindingId 绑定标识
     * @param groupId 群组标识
     */
    private void approve(Plan plan, Long bindingId, Long groupId) {
        BusinessAssert.isTrue(
            plan.transfers().stream()
                .allMatch(transfer -> redisOwnerLeaseService.isHeld(transfer.targetIdentity())
                    && transfer.owners().stream().allMatch(owner -> redisOwnerLeaseService.isHeld(owner.lease()))),
            BotChannelErrorCode.CONNECTION_OWNER_CHANGED_DURING_SAVE);
        for (Transfer transfer : plan.transfers()) {
            // 触发变更及目标连通分量在提交后可见之前，迁移意图不生效。
            sharedStateStore.put(planKey(transfer.component()),
                new Approval(bindingId, groupId, transfer.members(), transfer.targetIdentity(), transfer.owners()),
                clusterProperties.taskRetention());
        }
    }

    /**
     * 返回已审核目标。
     *
     * @param component 组件
     * @param members 成员集合
     * @return 匹配到的结果，找不到时为空
     */
    public Optional<String> approvedTarget(String component, List<String> members) {
        Optional<Approval> entry = sharedStateStore.get(planKey(component), Approval.class);
        if (entry.isPresent()) {
            Approval approval = entry.get();
            if (approval.members().equals(members) && committed(approval)
                && redisOwnerLeaseService.isHeld(approval.targetIdentity())) {
                String target = approval.targetIdentity().owner();
                List<String> names = botChannelInstanceProvider.findAll().stream()
                    .filter(record -> members.contains(record.instanceId()))
                    .map(BotConnectionPlacementCoordinator::leaseName).toList();
                List<Lease> current = List.copyOf(redisOwnerLeaseService.findAll(names).values());
                boolean unchanged = current.stream().allMatch(lease -> target.equals(lease.owner())
                    || approval.owners().stream().anyMatch(owner -> owner.lease().equals(lease)));
                if (!unchanged)
                    return Optional.empty();
                if (!current.isEmpty() && current.stream().allMatch(lease -> target.equals(lease.owner()))) {
                    clearApproval(component);
                }
                return Optional.of(target);
            }
        }
        return Optional.empty();
    }

    /**
     * 检查{@code committed}是否满足条件。
     *
     * @param approval 审批
     * @return 检查通过时返回 true
     */
    private boolean committed(Approval approval) {
        return approval.bindingId() != null ? botGroupBindingService.bindingExists(approval.bindingId())
            : botGroupService.findGroup(approval.groupId()).map(BotGroup::isEnabled).orElse(false);
    }

    /**
     * 清除审批。
     *
     * @param component 组件
     */
    public void clearApproval(String component) {
        sharedStateStore.evict(planKey(component));
    }

    /**
     * 返回符合当前条件的成员集合。
     *
     * @param component 组件
     * @param placement 放置
     * @return 匹配到的字符串列表
     */
    public static List<String> members(String component, Map<String, String> placement) {
        return placement.entrySet().stream().filter(entry -> component.equals(entry.getValue())).map(Map.Entry::getKey)
            .sorted().toList();
    }

    /**
     * 返回租约名称。
     *
     * @param record 记录
     * @return 租约名称文本
     */
    public static String leaseName(BotChannelInstanceRecord record) {
        return "bot:" + record.platform() + ":" + record.botAccountId();
    }

    /**
     * 规划键。
     *
     * @param component 组件
     * @return 对应的方案键
     */
    private String planKey(String component) {
        return "bot-placement-approval:" + component;
    }

    public record Move(String instanceId, String fromNode, String toNode) {
    }

    public record Plan(String confirmationToken, List<Transfer> transfers) {
        /**
         * 返回符合当前条件的{@code moves}集合。
         *
         * @return 匹配到的{@code Move}列表
         */
        public List<Move> moves() {
            return transfers.stream().flatMap(transfer -> transfer.moves().stream()).toList();
        }
    }

    public record Transfer(String component, List<String> members, Lease targetIdentity, List<Move> moves,
        List<Owner> owners) {
    }

    public record Owner(String instanceId, Lease lease) {
    }

    public record Approval(Long bindingId, Long groupId, List<String> members, Lease targetIdentity,
        List<Owner> owners) {
    }
}
