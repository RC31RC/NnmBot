package com.nnm.bot.warframe.persistent.curated.service.watch.impl;

import org.springframework.core.task.AsyncTaskExecutor;
import java.util.concurrent.CompletableFuture;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.WarframeBountyDefinitionDetailsDTO;
import com.nnm.bot.warframe.persistent.official.service.rewards.WarframeBountyDefinitionService;
import com.nnm.bot.core.channel.constant.BotChannelCapability;
import com.nnm.bot.core.channel.constant.BotChannelStatus;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.channel.model.BotChannelInstanceMetadata;
import com.nnm.bot.core.channel.model.BotChannelInstanceRecord;
import com.nnm.bot.core.channel.model.BotChannelKey;
import com.nnm.bot.core.channel.model.BotChannelSnapshot;
import com.nnm.bot.core.messaging.exception.BotMessageQuotaExceededException;
import com.nnm.bot.core.channel.port.BotInstanceCommandCapability;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.core.channel.port.BotChannelInstanceIdentityResolver;
import com.nnm.bot.core.channel.port.BotChannelInstanceProvider;
import com.nnm.bot.core.channel.registry.BotChannelRegistry;
import com.nnm.bot.core.channel.runtime.BotChannelTargetSelector;
import com.nnm.bot.core.channel.runtime.ClusterBotRuntime;
import com.nnm.bot.core.group.domain.BotGroupBot;
import com.nnm.bot.core.group.domain.BotGroupMember;
import com.nnm.bot.core.group.service.BotGroupBindingService;
import com.nnm.bot.core.group.service.BotGroupMemberService;
import com.nnm.bot.core.messaging.model.RelatedCommand;
import com.nnm.bot.core.messaging.constant.BotMessageConstants.CommandDisplay;
import com.nnm.bot.core.messaging.model.BotProactiveTarget;
import com.nnm.bot.core.messaging.sender.BotProactiveMessageSenderRouter;
import com.nnm.bot.core.messaging.exception.BotMessageDiagnostics;
import com.nnm.bot.warframe.persistent.curated.cache.watch.WarframeSubscriptionEventMemory;
import com.nnm.bot.warframe.persistent.curated.config.watch.WarframeSubscriptionProperties;
import com.nnm.bot.warframe.runtime.constant.WarframeArbitrationEfficiencyGrade;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeSubscriptionTopic;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeGroupWatchRuleDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeBountyFilterDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeMissionFilterDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeSubscriptionSpecDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeSubscriptionCommandDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.vo.watch.WarframeSubscriptionUsageVO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeWatchMatchDTO;
import com.nnm.bot.warframe.persistent.curated.service.watch.WarframeGroupWatchRuleService;
import com.nnm.bot.warframe.persistent.curated.service.watch.WarframeSubscriptionNotificationImageProvider;
import com.nnm.bot.warframe.persistent.curated.service.watch.WarframeWorldStateWatchService;
import com.nnm.bot.warframe.runtime.constant.ArbitrationConstants.QueryType;
import com.nnm.bot.warframe.runtime.mapper.WarframeTimeDisplay;
import com.nnm.bot.warframe.runtime.mapper.worldstate.WarframeWorldStateProjector;
import com.nnm.bot.warframe.runtime.pojo.dto.arbitration.ArbitrationScheduleDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.arbitration.ArbitrationScheduleEntryDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.BountyCycleJobDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.SyndicateJobDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.SyndicateMissionDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.WarframeWeaponVendorVO.VendorVO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.WarframeWeaponVendorVO.WeaponVO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.WarframeWeaponVendorVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateCommandVO;
import com.nnm.bot.warframe.runtime.service.arbitration.WarframeArbitrationService;
import com.nnm.bot.warframe.runtime.service.vendor.WarframeVendorRotationService;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeReferenceProjectionEnrichmentService;
import jakarta.annotation.Resource;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map.Entry;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

/**
 * 在 WorldStateDTO 更新后批量检查群组成员的蹲任务规则。
 *
 * <p>
 * 本节点先在内存认领事件，再按群组聚合并选择在线机器人。发送失败保留本次认领，避免下一轮重复提醒。
 * </p>
 */
@Slf4j
@Service
public class WarframeWorldStateWatchServiceImpl implements WarframeWorldStateWatchService {
    /** 按本轮任务路径批量读取已采纳的赏金名称。 */
    @Resource
    private WarframeBountyDefinitionService warframeBountyDefinitionService;

    /** 同一条件的订阅、取消操作必须与本批任务、收件人一起交付，具体容量由目标渠道决定。 */
    private static final List<String> REMINDER_COMMANDS =
        List.of(WarframeCommandCodes.SUBSCRIBE, WarframeCommandCodes.UNSUBSCRIBE);
    /** 每批正文最多承载五组条件。 */
    private static final int CONDITIONS_PER_NOTICE = 5;
    private static final int MAX_LOG_VALUE_LENGTH = 160;
    @Resource
    private WarframeGroupWatchRuleService warframeGroupWatchRuleService;
    /** 在同一进程内防止重复处理已认领的事件。 */
    @Resource
    private WarframeSubscriptionEventMemory warframeSubscriptionEventMemory;
    @Resource
    private WarframeReferenceProjectionEnrichmentService warframeReferenceProjectionEnrichmentService;
    @Resource
    private BotGroupBindingService botGroupBindingService;
    @Resource
    private BotGroupMemberService botGroupMemberService;
    @Resource
    private BotChannelInstanceProvider botChannelInstanceProvider;
    @Resource
    private BotChannelInstanceIdentityResolver botChannelInstanceIdentityResolver;
    @Resource
    private BotChannelRegistry botChannelRegistry;
    @Resource
    private BotProactiveMessageSenderRouter botProactiveMessageSenderRouter;
    /** 为主动通知提供群主题的图片。 */
    @Resource
    private WarframeSubscriptionNotificationImageProvider warframeSubscriptionNotificationImageProvider;
    @Resource
    private ObjectProvider<ClusterBotRuntime> clusterBotRuntimeProvider;
    @Resource
    private BotChannelTargetSelector botChannelTargetSelector;
    /** 订阅插件也使用本服务，在实际推送时才读取注册表关联的权限策略。 */
    @Resource
    private ObjectProvider<BotInstanceCommandCapability> botInstanceCommandCapabilityProvider;
    @Resource
    private WarframeSubscriptionProperties warframeSubscriptionProperties;
    @Resource
    private WarframeArbitrationService warframeArbitrationService;
    /** 订阅与命令、世界数据共用同一套商人轮次。 */
    @Resource
    private WarframeVendorRotationService warframeVendorRotationService;
    @Resource
    private Clock warframeClock;
    /** 群与群之间受限并行，不占用刷新调度器。 */
    @Resource
    private AsyncTaskExecutor watchDeliveryExecutor;

    /**
     * 根据最新世界状态匹配订阅并向可路由的群组发送通知。
     *
     * @param current 最近成功发布的世界状态。
     */
    @Override
    public void notifyMatches(WorldStateDTO current) {
        if (current == null) {
            return;
        }
        warframeSubscriptionEventMemory.pruneExpired();
        List<WarframeGroupWatchRuleDTO> rules = warframeGroupWatchRuleService.findEnabledRules();
        if (rules.isEmpty()) {
            return;
        }
        Set<String> types = rules.stream().map(rule -> normalizeType(rule.getWatchType())).collect(Collectors.toSet());
        List<WatchCandidate> candidates = candidates(current, types);
        if (candidates.isEmpty()) {
            return;
        }
        Map<String, List<WatchCandidate>> byType =
            candidates.stream().collect(Collectors.groupingBy(candidate -> candidate.type().getType()));
        List<WatchCandidate> fissures = candidates.stream().filter(candidate -> candidate.type().isFissure()).toList();
        NotificationRoutes routes = notificationRoutes(rules);
        List<MatchedSubscription> notifications = new ArrayList<>();
        for (WarframeGroupWatchRuleDTO rule : rules) {
            try {
                boolean local = routes.local().contains(rule.getGroupId());
                // 远端可发送或状态未知时，保留认领机会给实际持有连接的实例。
                if (rule.isNotifyEnabled() && !local && !routes.unavailable().contains(rule.getGroupId()))
                    continue;
                String type = normalizeType(rule.getWatchType());
                List<WatchCandidate> relevant = "*".equals(type) || CharSequenceUtil.isBlank(type) ? candidates
                    : byType.getOrDefault(type, List.of());
                if (WarframeSubscriptionTopic.FISSURES.getType().equals(type)
                    && WarframeSubscriptionSpecDTO.FILTER.equals(rule.getWatchKey()))
                    relevant = fissures;
                List<WatchCandidate> matches = relevant.stream().filter(candidate -> matches(rule, candidate)).toList();
                if (CollUtil.isEmpty(matches)) {
                    continue;
                }
                Set<String> claimed = warframeSubscriptionEventMemory.claim(rule.getId(), matches.stream()
                    .map(candidate -> new WarframeWatchMatchDTO(candidate.stableKey(), candidate.expiry())).toList());
                matches = matches.stream().filter(candidate -> claimed.contains(candidate.stableKey())).toList();
                if (CollUtil.isEmpty(matches))
                    continue;
                log.info(
                    "Warframe watch rule matched: groupId={}, memberId={}, ruleId={}, "
                        + "notifyEnabled={}, watchType={}, watchKey={}, watchValue={}, matches={}",
                    rule.getGroupId(), rule.getMemberId(), rule.getId(), rule.isNotifyEnabled(), rule.getWatchType(),
                    rule.getWatchKey(), rule.getWatchValue(), matches.stream().map(WatchCandidate::summary).toList());
                if (rule.isNotifyEnabled() && local) {
                    notifications.add(new MatchedSubscription(rule, matches));
                } else if (rule.isNotifyEnabled()) {
                    log.info("Warframe watch notification skipped without retry: groupId={}, ruleId={}, events={}",
                        rule.getGroupId(), rule.getId(), claimed.size());
                }
            } catch (RuntimeException exception) {
                // 单条规则的数据问题不能阻断其他群组成员继续处理。
                log.warn("Warframe watch rule processing failed: ruleId={}", rule.getId(), exception);
            }
        }
        if (!notifications.isEmpty()) {
            Set<Long> activeRules = warframeGroupWatchRuleService.findActiveNotificationIds(
                notifications.stream().map(notification -> notification.rule().getId()).toList());
            Map<Long, GroupNotification> groups = new LinkedHashMap<>();
            for (MatchedSubscription notification : notifications) {
                WarframeGroupWatchRuleDTO rule = notification.rule();
                if (activeRules.contains(rule.getId())) {
                    groups.computeIfAbsent(rule.getGroupId(), GroupNotification::new).add(notification);
                }
            }
            sendNotifications(groups.values());
        }
    }

    /**
     * 判断数据是否符合指定匹配条件。
     *
     * @param rule 规则。
     * @param candidate 候选。
     * @return 满足数据是否符合指定匹配条件时为真，否则为假。
     */
    static boolean matches(WarframeGroupWatchRuleDTO rule, WatchCandidate candidate) {
        String requestedType = normalizeType(rule.getWatchType());
        WarframeSubscriptionTopic actualType = candidate.type();
        boolean allFissures = WarframeSubscriptionSpecDTO.FILTER.equals(rule.getWatchKey())
            && WarframeSubscriptionTopic.FISSURES.getType().equals(requestedType) && actualType.isFissure();
        if (!"*".equals(requestedType) && CharSequenceUtil.isNotBlank(requestedType)
            && !requestedType.equals(actualType.getType()) && !allFissures)
            return false;
        String expected = normalize(rule.getWatchValue());
        if (CharSequenceUtil.isBlank(expected))
            return false;
        if (WarframeSubscriptionSpecDTO.WEAPON_BONUS.equals(rule.getWatchKey())) {
            return matchesWeaponBonus(expected, candidate);
        }
        WarframeSubscriptionSpecDTO spec = new WarframeSubscriptionSpecDTO(requestedType, rule.getWatchKey(), expected);
        if (spec.hasGrade()) {
            // 必须在同一场仲裁上验证评级和星图条件。未评级时不能只按任务推送。
            String mission = spec.missionCondition();
            return matchesArbitrationGrade(spec.gradeCode(),
                WarframeSubscriptionSpecDTO.ARBITRATION_MIN_GRADE.equals(spec.key()), candidate)
                && (mission.isEmpty() || matchesFilter(mission, candidate));
        }
        if (WarframeSubscriptionSpecDTO.FILTER.equals(rule.getWatchKey())) {
            if ("*".equals(expected))
                return !Boolean.FALSE.equals(candidate.values().get("defaultMatch"));
            // 不把旧的多选条件自动放宽或改成另一种含义。成员仍能按编号移除。
            return !expected.contains("|") && !expected.contains("｜") && matchesFilter(expected, candidate);
        }
        if (CharSequenceUtil.isBlank(rule.getWatchKey()) || "*".equals(CharSequenceUtil.trim(rule.getWatchKey()))) {
            return normalize(candidate.values().toString()).contains(expected);
        }
        Object actual = valueByKey(candidate.values(), rule.getWatchKey());
        return actual != null && normalize(String.valueOf(actual)).contains(expected);
    }

    /**
     * 匹配单一仲裁评级或最低评级。无评级的节点只参与普通节点规则。
     *
     * @param requestedCode 规则中的评级编码
     * @param minimum 是否将更高评级一并纳入
     * @param candidate 当前通知候选
     * @return 已发布的战绩评级满足规则时为真
     */
    private static boolean matchesArbitrationGrade(String requestedCode, boolean minimum, WatchCandidate candidate) {
        if (candidate.type() != WarframeSubscriptionTopic.ARBITRATION
            || !(candidate.values().get(WarframeSubscriptionSpecDTO.ARBITRATION_GRADE) instanceof String currentCode))
            return false;
        WarframeArbitrationEfficiencyGrade requested = WarframeArbitrationEfficiencyGrade.find(requestedCode);
        WarframeArbitrationEfficiencyGrade current = WarframeArbitrationEfficiencyGrade.find(currentCode);
        return requested != null && current != null
            && (minimum ? current.stars() >= requested.stars() : current == requested);
    }

    /**
     * 判断是否匹配武器加成。
     *
     * @param filter 筛选条件
     * @param candidate 候选
     * @return 是否匹配武器加成
     */
    private static boolean matchesWeaponBonus(String filter, WatchCandidate candidate) {
        if (!(candidate.values().get(WarframeSubscriptionSpecDTO.WEAPON_BONUS) instanceof BigDecimal actual)) {
            return false;
        }
        String[] parts = filter.split("\\|", 2);
        if (!parts[0].matches("\\d{1,3}(?:\\.\\d{1,2})?") || actual.compareTo(new BigDecimal(parts[0])) < 0) {
            return false;
        }
        return parts.length == 1 || containsField(candidate, parts[1], "name", "weaponKey");
    }

    /**
     * 检查是否包含字段。
     *
     * @param candidate 候选
     * @param filter 筛选条件
     * @param keys 键集合
     * @return 检查通过时返回 true
     */
    private static boolean containsField(WatchCandidate candidate, String filter, String... keys) {
        for (String key : keys) {
            if (normalize(Objects.toString(candidate.values().get(key), "")).contains(filter)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 判断是否满足匹配筛选条件。
     *
     * @param filter 筛选。
     * @param candidate 候选。
     * @return 满足本方法说明的业务条件时返回真，否则返回假。
     */
    private static boolean matchesFilter(String filter, WatchCandidate candidate) {
        if (candidate.type() == WarframeSubscriptionTopic.INVASIONS) {
            String rewards = invasionRewards(candidate);
            for (String keyword : filter.split("&", -1)) {
                if (keyword.isBlank() || !rewards.contains(keyword))
                    return false;
            }
            return true;
        }
        if (candidate.type().isBounty()) {
            // 先固定一条任务，再匹配本组全部条件，不能跨档拼凑类型和目标。
            Map<String, Object> values = candidate.values();
            String mission = Objects.toString(values.get("missionType"), "");
            if (mission.isBlank() && !values.containsKey("jobType"))
                return false;
            return new WarframeBountyFilterDTO(mission, Objects.toString(values.get("nodeName"), ""),
                Objects.toString(values.get("title"), ""), Objects.toString(values.get("challengeDescription"), ""))
                .matchesGroup(filter);
        }
        WarframeMissionFilterDTO criteria = WarframeMissionFilterDTO.parse(filter, candidate.type().isFissure());
        Map<String, Object> values = candidate.values();
        if (criteria.mode() != null
            && !criteria.mode().matches(candidate.type(), Boolean.TRUE.equals(values.get("hard"))))
            return false;
        if (!criteria.tier().isEmpty() && !WarframeSubscriptionTopic.matchesTier(criteria.tier(),
            Objects.toString(values.get("tierKey"), Objects.toString(values.get("tier"), ""))))
            return false;
        String mission = Objects.toString(values.get("missionType"), Objects.toString(values.get("type"), ""));
        String planet = Objects.toString(values.get("systemName"), Objects.toString(values.get("planet"), ""));
        return criteria.matchesNode(mission, planet, Objects.toString(values.get("nodeName"), ""))
            || criteria.matchesNode(mission, Objects.toString(values.get("planet"), planet),
                Objects.toString(values.get("node"), ""));
    }

    /** 菜单和提醒使用相同的有效期、翻译和任务过滤，只展示能独立提交的条件。 */
    @Override
    public List<String> bountyFilters(WorldStateDTO current, WarframeSubscriptionTopic topic) {
        if (current == null || !topic.isBounty())
            return List.of();
        Set<String> filters = new LinkedHashSet<>();
        for (WatchCandidate candidate : candidates(current, Set.of(topic.getType()))) {
            // 组合按钮只来自同一档的真实任务和挑战，同时保留单条件入口。
            String mission = Objects.toString(candidate.values().get("missionType"), "").strip();
            String title = Objects.toString(candidate.values().get("title"), "").strip();
            if (!mission.isEmpty() && !title.isEmpty()) {
                String pair = mission + "&" + title;
                WarframeSubscriptionSpecDTO spec = WarframeSubscriptionSpecDTO.fromSelection(topic.getType(), pair);
                if (spec != null && spec.value().equals(normalize(pair)) && matchesFilter(spec.value(), candidate))
                    filters.add(pair);
            }
            for (String field : List.of("missionType", "nodeName", "title")) {
                String option = Objects.toString(candidate.values().get(field), "").strip();
                if (option.isBlank() || option.contains("/") || option.matches(".*[\\s|｜].*"))
                    continue;
                WarframeSubscriptionSpecDTO spec = WarframeSubscriptionSpecDTO.fromSelection(topic.getType(), option);
                if (spec != null && spec.value().equals(normalize(option)) && matchesFilter(spec.value(), candidate))
                    filters.add(option);
            }
        }
        return List.copyOf(filters);
    }

    /**
     * 按输入条件选择候选记录。
     *
     * @param state 已经解析的当前世界状态。
     * @param types 启用规则的类型。
     * @return 按当前条件筛选或转换后的数据集合。
     */
    private List<WatchCandidate> candidates(WorldStateDTO state, Set<String> types) {
        List<TypedProjection> projections = new ArrayList<>(projections(state));
        if (watches(types, WarframeSubscriptionTopic.STEEL_PATH)) {
            projections.add(new TypedProjection(WarframeSubscriptionTopic.STEEL_PATH, steelPath(state)));
        }
        Instant now = warframeClock.instant();
        Instant horizon = now.plus(warframeSubscriptionProperties.getAdvanceNotice());
        if (watches(types, WarframeSubscriptionTopic.ARBITRATION))
            addUpcomingArbitration(projections, now, horizon);
        // 给投影附加原始协议身份，再执行本地化；显示名或剩余分钟变化不改变事件身份。
        projections = projections.stream().filter(projection -> watches(types, projection.type()))
            .map(WarframeWorldStateWatchServiceImpl::withEventKeys).toList();
        List<WarframeWorldStateCommandVO> outputs =
            projections.isEmpty() ? List.of() : warframeReferenceProjectionEnrichmentService
                .enrichAll(projections.stream().map(TypedProjection::output).toList());
        List<WatchCandidate> result = new ArrayList<>();
        for (int index = 0; index < outputs.size(); index++) {
            add(result, projections.get(index).type(), outputs.get(index));
        }
        // 事件身份已按原始字段生成。仅补齐开放世界赏金的展示名，保留 jobType 供精确查找。
        List<String> jobTypes = result.stream().filter(candidate -> candidate.type().isBounty())
            .map(candidate -> Objects.toString(candidate.values().get("jobType"), ""))
            .filter(key -> key.startsWith("/")).distinct().toList();
        if (!jobTypes.isEmpty()) {
            Map<String, WarframeBountyDefinitionDetailsDTO> definitions =
                warframeBountyDefinitionService.findAll(jobTypes);
            for (WatchCandidate candidate : result) {
                Map<String, Object> fields = candidate.values();
                if (!(fields.get("jobType") instanceof String key) || !key.equals(fields.get("title")))
                    continue;
                WarframeBountyDefinitionDetailsDTO definition = definitions.get(key);
                if (definition != null && CharSequenceUtil.isNotBlank(definition.nameKey()))
                    fields.put("title", definition.nameKey());
            }
        }
        if (watches(types, WarframeSubscriptionTopic.CODA) || watches(types, WarframeSubscriptionTopic.TENET)) {
            addWeaponBonuses(result, types);
        }
        if (watches(types, WarframeSubscriptionTopic.CETUS_NIGHT) && state.cetusCycle() != null
            && state.cetusCycle().isDay() && state.cetusCycle().expiry() != null
            && state.cetusCycle().expiry().isAfter(now) && !state.cetusCycle().expiry().isAfter(horizon)) {
            result.add(new WatchCandidate(WarframeSubscriptionTopic.CETUS_NIGHT,
                Map.of("node", "夜灵平原", "missionType", "夜晚即将开始", "expiryInstant", state.cetusCycle().expiry().toString(),
                    "eventKey", sha256("cetus-night:" + state.cetusCycle().expiry()))));
        }
        return result.stream().filter(candidate -> eligible(candidate, now)).map(this::applyDefaultInvasionFilter)
            .toList();
    }

    /**
     * 按提前提醒的时间窗口添加已采纳仲裁排期。排期不可用时其他主题继续匹配。
     *
     * @param projections 已收集的通知投影
     * @param now 本轮检查时间
     * @param horizon 提前提醒的最晚开始时间
     */
    private void addUpcomingArbitration(List<TypedProjection> projections, Instant now, Instant horizon) {
        // PHP 可能完全不下发仲裁，直接从仲裁查询获取节点和同一批战绩评级。
        try {
            ArbitrationScheduleDTO schedule = warframeArbitrationService.query(QueryType.UPCOMING);
            if (schedule == null)
                return;
            List<Map<String, Object>> rows = schedule.entries().stream()
                .filter(entry -> entry.activation() != null && !entry.activation().isAfter(horizon)
                    && entry.expiry() != null && entry.expiry().isAfter(now))
                .map(WarframeWorldStateWatchServiceImpl::arbitrationNotificationRow).toList();
            projections.add(new TypedProjection(WarframeSubscriptionTopic.ARBITRATION,
                new WarframeWorldStateCommandVO("仲裁", Map.of("items", rows))));
        } catch (RuntimeException exception) {
            log.warn("Approved arbitration schedule unavailable for subscription matching", exception);
        }
    }

    /**
     * @param entry 已在提醒窗口内的仲裁排期
     * @return 供通知匹配的身份、节点及可选精华评级
     */
    private static Map<String, Object> arbitrationNotificationRow(ArbitrationScheduleEntryDTO entry) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", entry.id());
        row.put("node", entry.node());
        row.put("missionType", entry.missionType());
        row.put("planet", entry.planet());
        row.put("faction", entry.enemy());
        row.put("activationInstant", entry.activation().toString());
        row.put("expiryInstant", entry.expiry().toString());
        row.put(WarframeSubscriptionSpecDTO.ARBITRATION_GRADE, entry.efficiencyGrade());
        row.put("essenceAmount", entry.essenceAmount());
        row.put("upperQuartileAmount", entry.upperQuartileAmount());
        row.put("sampleCount", entry.sampleCount());
        return row;
    }

    /**
     * 检查{@code watches}是否满足条件。
     *
     * @param types {@code types}
     * @param type 类型
     * @return 检查通过时返回 true
     */
    private static boolean watches(Set<String> types, WarframeSubscriptionTopic type) {
        return types.contains(type.getType()) || types.contains("*") || types.contains("")
            || (type.isFissure() && types.contains(WarframeSubscriptionTopic.FISSURES.getType()));
    }

    /**
     * 返回钢铁之路。
     *
     * @param state 状态
     * @return Warframe世界状态命令
     */
    private WarframeWorldStateCommandVO steelPath(WorldStateDTO state) {
        WarframeWorldStateCommandVO projection = warframeVendorRotationService.steelPath(state);
        List<?> items = (List<?>)projection.data().get("items");
        // 只提醒已确认的本周轮换；未确认候选及每周固定商品不产生提醒。
        List<?> current = items.stream().filter(item -> item instanceof Map<?, ?> row
            && (row.get("offeringStatus") == null || "本周轮换".equals(row.get("offeringStatus")))).toList();
        return new WarframeWorldStateCommandVO(projection.text(), Map.of("items", current));
    }

    /**
     * 判断是否满足符合条件条件。
     *
     * @param candidate 候选。
     * @param now 本次操作使用的当前时间。
     * @return 满足本方法说明的业务条件时返回真，否则返回假。
     */
    private boolean eligible(WatchCandidate candidate, Instant now) {
        if (candidate.expiry() != null && !candidate.expiry().isAfter(now))
            return false;
        if (candidate.type() == WarframeSubscriptionTopic.VOID_TRADER
            && !Boolean.TRUE.equals(candidate.values().get("active")))
            return false;
        return candidate.type() != WarframeSubscriptionTopic.INVASIONS
            || !Boolean.TRUE.equals(candidate.values().get("completed"));
    }

    /**
     * 应用默认入侵筛选条件。
     *
     * @param candidate 候选
     * @return 订阅候选
     */
    private WatchCandidate applyDefaultInvasionFilter(WatchCandidate candidate) {
        if (candidate.type() != WarframeSubscriptionTopic.INVASIONS) {
            return candidate;
        }
        String rewards = invasionRewards(candidate);
        boolean special = warframeSubscriptionProperties.getSpecialInvasionRewards().stream()
            .map(WarframeWorldStateWatchServiceImpl::normalize).anyMatch(rewards::contains);
        Map<String, Object> fields = new LinkedHashMap<>(candidate.values());
        fields.put("defaultMatch", special);
        return new WatchCandidate(candidate.type(), fields);
    }

    /**
     * 返回入侵{@code Rewards}。
     *
     * @param candidate 候选
     * @return 入侵{@code Rewards}文本
     */
    private static String invasionRewards(WatchCandidate candidate) {
        return normalize(Objects.toString(candidate.values().get("attackerRewards"), "") + " "
            + Objects.toString(candidate.values().get("defenderRewards"), "") + " "
            + Objects.toString(candidate.values().get("attackerReward"), "") + " "
            + Objects.toString(candidate.values().get("defenderReward"), ""));
    }

    /** 只使用当轮已有实测值，轮次和武器共同标识一次达标事件。 */
    private void addWeaponBonuses(List<WatchCandidate> result, Set<String> types) {
        try {
            WarframeWeaponVendorVO weapons = warframeVendorRotationService.weapons();
            for (VendorVO vendor : weapons.vendors()) {
                WarframeSubscriptionTopic type = WarframeSubscriptionTopic.find(vendor.code());
                if (type == null || !watches(types, type)) {
                    continue;
                }
                for (WeaponVO weapon : vendor.weapons()) {
                    if (weapon.bonusPercent() == null) {
                        continue;
                    }
                    String name = CharSequenceUtil.blankToDefault(weapon.name(), weapon.key());
                    result.add(new WatchCandidate(type,
                        Map.of("weaponKey", weapon.key(), "name", name, WarframeSubscriptionSpecDTO.WEAPON_BONUS,
                            weapon.bonusPercent(), "expiryInstant", vendor.expiry().toString(), "eventKey",
                            sha256(type.getType() + ":" + vendor.round() + ":" + weapon.key()))));
                }
            }
        } catch (RuntimeException exception) {
            log.warn("Weapon vendor observations unavailable for subscription matching", exception);
        }
    }

    /**
     * 附带事件键集。
     *
     * @param projection 投影。
     * @return 类型化投影对象。
     */
    private static TypedProjection withEventKeys(TypedProjection projection) {
        Object value = projection.output().data().get("items");
        if (!(value instanceof List<?> rows))
            return projection;
        List<Map<String, Object>> items = new ArrayList<>();
        for (Object row : rows) {
            if (!(row instanceof Map<?, ?> source))
                continue;
            Map<String, Object> fields = new LinkedHashMap<>();
            source.forEach((key, entry) -> fields.put(String.valueOf(key), entry));
            Map<String, Object> identity = new TreeMap<>();
            for (String key : List.of("id", "node", "location", "item", "reward", "title", "type", "missionType",
                "activationInstant", "expiryInstant", "hard", "voidStorm", "tier", "challenge", "jobType",
                "minEnemyLevel", "maxEnemyLevel", "attackerRewards", "defenderRewards")) {
                if (fields.containsKey(key))
                    identity.put(key, fields.get(key));
            }
            if (projection.type() == WarframeSubscriptionTopic.STEEL_PATH
                && CharSequenceUtil.isNotBlank(Objects.toString(fields.get("expiryInstant"), ""))) {
                // 同一轮可能先由 Vendor 计算，随后从快照取得同一商品。两者共用周次身份。
                identity = Map.of("expiryInstant", fields.get("expiryInstant"));
            }
            fields.put("eventKey", sha256(projection.type().getType() + ":" + identity));
            items.add(fields);
        }
        Map<String, Object> data = new LinkedHashMap<>(projection.output().data());
        data.put("items", items);
        return new TypedProjection(projection.type(), new WarframeWorldStateCommandVO(projection.output().text(), data,
            projection.output().unresolvedReferences()));
    }

    /** 只有确认全群无可用渠道时，才将本次事件记为跳过。 */
    private NotificationRoutes notificationRoutes(List<WarframeGroupWatchRuleDTO> rules) {
        Set<Long> groupIds = rules.stream().filter(WarframeGroupWatchRuleDTO::isNotifyEnabled)
            .map(WarframeGroupWatchRuleDTO::getGroupId).collect(Collectors.toSet());
        if (groupIds.isEmpty()) {
            return new NotificationRoutes(Set.of(), Set.of());
        }
        Map<Long, BotChannelInstanceRecord> instances = loadInstancesByDatabaseId();
        Map<Long, List<BotGroupBot>> bindings = botGroupBindingService.enabledBindings(groupIds).stream()
            .collect(Collectors.groupingBy(BotGroupBot::getGroupId));
        Set<Long> local = new LinkedHashSet<>();
        Map<Long, List<BotChannelKey>> nonLocal = new LinkedHashMap<>();
        for (long groupId : groupIds) {
            List<BotGroupBot> groupBindings = bindings.getOrDefault(groupId, List.of());
            if (!availableChannels(groupBindings, instances).isEmpty()) {
                local.add(groupId);
                continue;
            }
            List<BotChannelKey> keys = groupBindings.stream().map(binding -> {
                BotChannelInstanceRecord instance = instances.get(binding.getBotInstanceId());
                return instance != null && instance.platform().name().equals(binding.getPlatform())
                    && CharSequenceUtil.isNotBlank(binding.getScopeKey()) ? instance : null;
            }).filter(Objects::nonNull).filter(instance -> authorized(instance.platform(), instance.botAccountId()))
                .filter(instance -> instance.platform().capabilities().contains(BotChannelCapability.TEXT_MESSAGE))
                .map(instance -> new BotChannelKey(instance.platform(), instance.botAccountId())).distinct().toList();
            nonLocal.put(groupId, keys);
        }
        List<BotChannelKey> externalKeys = nonLocal.values().stream().flatMap(List::stream).distinct().toList();
        Map<BotChannelKey, BotChannelSnapshot> shared =
            externalKeys.isEmpty() ? Map.of() : clusterBotRuntimeProvider.getObject().snapshots(externalKeys);
        Set<Long> unavailable = nonLocal.entrySet().stream()
            .filter(entry -> entry.getValue().stream().allMatch(key -> knownUnavailable(shared.get(key))))
            .map(Entry::getKey).collect(Collectors.toSet());
        return new NotificationRoutes(local, unavailable);
    }

    /**
     * 检查{@code knownUnavailable}是否满足条件。
     *
     * @param status 状态
     * @return 检查通过时返回 true
     */
    private static boolean knownUnavailable(BotChannelSnapshot status) {
        if (status == null) {
            return false;
        }
        return switch (status.status()) {
            case DISABLED, STOPPED, START_FAILED, STOPPING, DISCONNECTED, ERROR -> true;
            case CONNECTING, CONNECTED -> false;
        };
    }

    /**
     * 为各群组选择可用机器人并发送通知，单个群组失败不阻断其他群组。
     *
     * @param notifications 通知集合。
     */
    private void sendNotifications(Collection<GroupNotification> notifications) {
        if (CollUtil.isEmpty(notifications)) {
            return;
        }
        Set<Long> groupIds =
            notifications.stream().map(GroupNotification::groupId).collect(Collectors.toCollection(LinkedHashSet::new));
        Set<Long> memberIds = notifications.stream().flatMap(notification -> notification.memberIds().stream())
            .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<Long, BotGroupMember> members = botGroupMemberService.enabledMembers(memberIds).stream()
            .collect(Collectors.toMap(BotGroupMember::getId, Function.identity()));
        Map<Long, List<BotGroupBot>> bindingsByGroup = botGroupBindingService.enabledBindings(groupIds).stream()
            .collect(Collectors.groupingBy(BotGroupBot::getGroupId, LinkedHashMap::new, Collectors.toList()));
        Map<Long, BotChannelInstanceRecord> instances = loadInstancesByDatabaseId();

        List<CompletableFuture<Void>> deliveries = new ArrayList<>();
        for (GroupNotification notification : notifications) {
            try {
                List<Long> activeMembers = notification.memberIds().stream().filter(id -> {
                    BotGroupMember member = members.get(id);
                    return member != null && Objects.equals(member.getGroupId(), notification.groupId());
                }).toList();
                if (activeMembers.isEmpty()) {
                    continue;
                }
                List<BotProactiveTarget> channels =
                    availableChannels(bindingsByGroup.getOrDefault(notification.groupId(), List.of()), instances);
                if (channels.isEmpty()) {
                    log.warn("订阅提醒无可用且已授权的渠道 groupId={}", notification.groupId());
                    continue;
                }
                List<MatchedSubscription> subscriptions = notification.subscriptions(activeMembers);
                deliveries.add(watchDeliveryExecutor.submitCompletable(() -> {
                    try {
                        Instant now = warframeClock.instant();
                        sendMatches(channels, notification.groupId(), subscriptions, members, now);
                    } catch (RuntimeException failure) {
                        log.warn("订阅推送失败，保留本次认领 groupId={} 渠道={} 原因={}", notification.groupId(),
                            channels.getFirst().platform(), BotMessageDiagnostics.reason(failure), failure);
                    }
                }));
            } catch (RuntimeException exception) {
                log.warn("Warframe watch notification failed and will not be retried: groupId={}",
                    notification.groupId(), exception);
            }
        }
        CompletableFuture.allOf(deliveries.toArray(CompletableFuture[]::new)).join();
    }

    /** 先过滤失效事件，再按原始条件合并不同成员。每批保留事件与条件的对应关系。 */
    private void sendMatches(List<BotProactiveTarget> channels, long groupId, List<MatchedSubscription> subscriptions,
        Map<Long, BotGroupMember> members, Instant now) {
        BotProactiveTarget target = channels.getFirst();
        Map<ReminderAction, Set<Long>> recipients = new LinkedHashMap<>();
        Map<ReminderAction, Map<String, WatchCandidate>> grouped = new LinkedHashMap<>();
        for (MatchedSubscription subscription : subscriptions) {
            WarframeGroupWatchRuleDTO rule = subscription.rule();
            ReminderAction action = new ReminderAction(WarframeSubscriptionUsageVO.ruleLabel(rule),
                WarframeSubscriptionCommandDTO.commandArguments(rule));
            for (WatchCandidate candidate : subscription.matches()) {
                Instant expiry = candidate.expiry();
                if (expiry != null && !expiry.isAfter(now))
                    continue;
                recipients.computeIfAbsent(action, ignored -> new LinkedHashSet<>()).add(rule.getMemberId());
                grouped.computeIfAbsent(action, ignored -> new LinkedHashMap<>()).putIfAbsent(candidate.stableKey(),
                    candidate);
            }
        }
        List<ReminderAction> actions = List.copyOf(grouped.keySet());
        if (actions.isEmpty())
            return;
        int batchSize =
            botProactiveMessageSenderRouter.cardBatchSize(target, REMINDER_COMMANDS.size(), CONDITIONS_PER_NOTICE);
        for (int first = 0; first < actions.size(); first += batchSize) {
            List<ReminderAction> page = actions.subList(first, Math.min(first + batchSize, actions.size()));
            Map<String, WatchCandidate> unique = new LinkedHashMap<>();
            page.forEach(action -> unique.putAll(grouped.get(action)));
            List<Map<String, Object>> rows = new ArrayList<>();
            unique.forEach((key, candidate) -> {
                List<String> conditions = new ArrayList<>();
                for (int index = 0; index < page.size(); index++) {
                    ReminderAction action = page.get(index);
                    if (grouped.get(action).containsKey(key))
                        conditions.add(action.condition());
                }
                rows.add(candidate.displayRow(now, String.join("；", conditions)));
            });
            // 只为本批条件计算收件人，跨渠道时由同一个成员记录重新取得 QQ 号。
            List<Long> memberIds =
                page.stream().flatMap(action -> recipients.getOrDefault(action, Set.of()).stream()).distinct().toList();
            try {
                try {
                    sendBatch(target, groupId, rows, page, memberIds, members);
                } catch (BotMessageQuotaExceededException quota) {
                    if (target.platform() != BotPlatform.QQ_OFFICIAL)
                        throw quota;
                    target = channels.stream().filter(channel -> channel.platform() == BotPlatform.ONEBOT).findFirst()
                        .orElseThrow(() -> quota);
                    log.warn("订阅本批被明确限流，改由同群 OneBot 投递 groupId={} 原因={}", groupId, BotMessageDiagnostics.reason(quota));
                    // 后续批次也走 OneBot，已收到回执的前序批次不重放。
                    sendBatch(target, groupId, rows, page, memberIds, members);
                }
            } catch (RuntimeException failure) {
                // 复用命令回复的脱敏诊断，区分平台业务码与 HTTP 状态，保留认领防止重复投递。
                log.warn("订阅批次推送失败，保留本次认领 groupId={} 渠道={} first={} 原因={}", groupId, target.platform(), first,
                    BotMessageDiagnostics.reason(failure), failure);
            }
        }
    }

    /** 出站前复查群绑定、连接归属和订阅授权，禁止跨平台复用用户标识。 */
    private void sendBatch(BotProactiveTarget target, long groupId, List<Map<String, Object>> rows,
        List<ReminderAction> actions, List<Long> memberIds, Map<Long, BotGroupMember> members) {
        BotChannelKey key = new BotChannelKey(target.platform(), target.botAccountId());
        if (!botChannelTargetSelector.isGroupTargetAvailable(groupId, key, target.conversationId())
            || !authorized(target.platform(), target.botAccountId())) {
            log.warn("订阅投递目标已失效 groupId={} 渠道={}", groupId, target.platform());
            return;
        }
        List<String> mentions = memberIds.stream().map(members::get).filter(Objects::nonNull)
            .filter(member -> Objects.equals(member.getGroupId(), groupId) && member.isEnabled())
            .map(member -> target.platform() == BotPlatform.ONEBOT ? member.getQqId() : member.getMemberOpenid())
            .filter(CharSequenceUtil::isNotBlank).distinct().toList();
        BotProactiveTarget recipient =
            new BotProactiveTarget(target.platform(), target.botAccountId(), target.conversationId(), mentions, false);
        // 保留同一批任务和收件人，渠道仅解析自己可以展示的内容。
        botProactiveMessageSenderRouter.sendCard(recipient,
            () -> warframeSubscriptionNotificationImageProvider.render(groupId, rows),
            () -> rows.stream().map(WatchCandidate::messageLine).collect(Collectors.joining("\n")),
            () -> reminderCommands(actions));
    }

    /** 同一条件下的成员共用一对命令，声明不携带成员身份和个人订阅编号。 */
    private record ReminderAction(String condition, String arguments) {
    }

    /** 只声明可精确还原的条件。目标启用状态、触发词和实际展示交由公共消息链处理。 */
    private static List<RelatedCommand> reminderCommands(List<ReminderAction> actions) {
        List<RelatedCommand> commands = new ArrayList<>(actions.size() * REMINDER_COMMANDS.size());
        for (ReminderAction action : actions) {
            if (action.arguments() == null)
                continue;
            for (String code : REMINDER_COMMANDS)
                RelatedCommand.query(code, action.condition(), CommandDisplay.MENU_WITH_TRIGGER, action.arguments())
                    .ifPresent(commands::add);
        }
        return commands;
    }

    /**
     * 加载实例按数据库标识。
     *
     * @return 以本方法约定的业务键组织的数据映射。
     */
    private Map<Long, BotChannelInstanceRecord> loadInstancesByDatabaseId() {
        Map<Long, BotChannelInstanceRecord> result = new LinkedHashMap<>();
        for (BotChannelInstanceRecord instance : botChannelInstanceProvider.findAll()) {
            if (!instance.enabled()) {
                continue;
            }
            botChannelInstanceIdentityResolver.resolveId(instance.platform(), instance.botAccountId())
                .ifPresent(id -> result.put(id, instance));
        }
        return result;
    }

    /**
     * 选择能够处理当前通知的机器人通道。
     *
     * @param bindings 绑定集合。
     * @param instances 实例。
     * @return 匹配的业务结果；没有有效数据时为空。
     */
    private List<BotProactiveTarget> availableChannels(List<BotGroupBot> bindings,
        Map<Long, BotChannelInstanceRecord> instances) {
        return botChannelTargetSelector
            .targetsWithRequiredCapabilities(bindings, instances, Set.of(BotChannelCapability.TEXT_MESSAGE)).stream()
            .map(target -> new SelectedChannel(target.binding(), target.instance(), target.instance().platform()))
            .filter(this::connected)
            .filter(channel -> authorized(channel.platform(), channel.instance().botAccountId()))
            .map(channel -> new BotProactiveTarget(channel.platform(), channel.instance().botAccountId(),
                channel.binding().getScopeKey(), List.of(), false))
            .toList();
    }

    /** 订阅推送不重新执行订阅命令，只判断候选实例的业务权限。 */
    private boolean authorized(BotPlatform platform, String account) {
        BotInstanceCommandCapability policy = botInstanceCommandCapabilityProvider.getIfAvailable();
        return policy != null && policy.canHandle(platform, account, WarframeCommandCodes.SUBSCRIBE);
    }

    /**
     * 判断是否满足连接条件。
     *
     * @param channel 通道。
     * @return 满足本方法说明的业务条件时返回真，否则返回假。
     */
    private boolean connected(SelectedChannel channel) {
        BotChannelKey key = new BotChannelKey(channel.platform(), channel.instance().botAccountId());
        ClusterBotRuntime cluster = clusterBotRuntimeProvider.getObject();
        if (!cluster.isLocalOwner(key))
            return false;
        return botChannelRegistry.find(key).map(snapshot -> snapshot.status() == BotChannelStatus.CONNECTED)
            .orElse(false);
    }

    /**
     * 组织当前世界状态各业务分区的展示投影。
     *
     * @param state 已经解析的当前世界状态。
     * @return 按当前条件筛选或转换后的数据集合。
     */
    private static List<TypedProjection> projections(WorldStateDTO state) {
        return List.of(new TypedProjection(WarframeSubscriptionTopic.ALERTS, WarframeWorldStateProjector.alerts(state)),
            new TypedProjection(WarframeSubscriptionTopic.SORTIES, WarframeWorldStateProjector.sorties(state, false)),
            new TypedProjection(WarframeSubscriptionTopic.ARCHON_HUNTS,
                WarframeWorldStateProjector.sorties(state, true)),
            new TypedProjection(WarframeSubscriptionTopic.VOID_TRADER, WarframeWorldStateProjector.voidTrader(state)),
            new TypedProjection(WarframeSubscriptionTopic.DAILY_DEALS, WarframeWorldStateProjector.dailyDeals(state)),
            new TypedProjection(WarframeSubscriptionTopic.EVENTS, WarframeWorldStateProjector.events(state)),
            new TypedProjection(WarframeSubscriptionTopic.CAVIA, bountyJobs(state, "EntratiLabSyndicate", false, true)),
            new TypedProjection(WarframeSubscriptionTopic.HOLDFASTS,
                bountyJobs(state, "ZarimanSyndicate", false, true)),
            new TypedProjection(WarframeSubscriptionTopic.HEX_BOUNTIES, bountyJobs(state, "HexSyndicate", false, true)),
            new TypedProjection(WarframeSubscriptionTopic.HEX_CACHES, bountyJobs(state, "HexSyndicate", true)),
            new TypedProjection(WarframeSubscriptionTopic.INVASIONS, WarframeWorldStateProjector.invasions(state)),
            new TypedProjection(WarframeSubscriptionTopic.FISSURES,
                WarframeWorldStateProjector.fissures(state, mission -> !mission.hard() && !mission.voidStorm(),
                    "fissures")),
            new TypedProjection(WarframeSubscriptionTopic.STEEL_FISSURES,
                WarframeWorldStateProjector.fissures(state, mission -> mission.hard() && !mission.voidStorm(),
                    "steel-fissures")),
            new TypedProjection(WarframeSubscriptionTopic.VOID_STORMS,
                WarframeWorldStateProjector.fissures(state, WorldStateDTO.ActiveMissionDTO::voidStorm, "void-storms")),
            new TypedProjection(WarframeSubscriptionTopic.CYCLES, WarframeWorldStateProjector.cycles(state)),
            new TypedProjection(WarframeSubscriptionTopic.NIGHTWAVE, WarframeWorldStateProjector.nightwave(state)),
            new TypedProjection(WarframeSubscriptionTopic.ARCHIMEDEAS,
                WarframeWorldStateProjector.archimedeas(state, "科研", conquest -> true)),
            new TypedProjection(WarframeSubscriptionTopic.DEEP_ARCHIMEDEAS,
                WarframeWorldStateProjector.archimedeas(state, "深层科研",
                    conquest -> "CTLAB".equals(normalize(conquest.typeKey())))),
            new TypedProjection(WarframeSubscriptionTopic.HEX_ARCHIMEDEAS,
                WarframeWorldStateProjector.archimedeas(state, "时光科研",
                    conquest -> "CTHEX".equals(normalize(conquest.typeKey())))),
            new TypedProjection(WarframeSubscriptionTopic.DESCENTS, WarframeWorldStateProjector.descents(state)),
            new TypedProjection(WarframeSubscriptionTopic.GLOBAL_UPGRADES,
                WarframeWorldStateProjector.globalUpgrades(state)),
            new TypedProjection(WarframeSubscriptionTopic.FLASH_SALES, WarframeWorldStateProjector.flashSales(state)),
            new TypedProjection(WarframeSubscriptionTopic.PERSISTENT_ENEMIES,
                WarframeWorldStateProjector.persistentEnemies(state)),
            new TypedProjection(WarframeSubscriptionTopic.OSTRONS, openWorldJobs(state, "地球赏金", "CetusSyndicate")),
            new TypedProjection(WarframeSubscriptionTopic.SOLARIS, openWorldJobs(state, "金星赏金", "SolarisSyndicate")),
            new TypedProjection(WarframeSubscriptionTopic.ENTRATI, openWorldJobs(state, "火卫赏金", "EntratiSyndicate")));
    }

    /**
     * oracle 行序表达赏金档次，只按最高档判断“高级”，不把静态奖励池位置冒充当前等级。
     *
     * @param state 已经解析的当前世界状态。
     * @param syndicate 集团。
     * @param caches 缓存。
     * @return 当前命令的标题、状态及展示条目。
     */
    static WarframeWorldStateCommandVO bountyJobs(WorldStateDTO state, String syndicate, boolean caches) {
        return bountyJobs(state, syndicate, caches, false);
    }

    /**
     * 返回赏金{@code Jobs}。
     *
     * @param state 状态
     * @param syndicate 集团
     * @param caches {@code caches}
     * @param includeExplicitFilters 是否{@code includeExplicitFilters}
     * @return Warframe世界状态命令
     */
    private static WarframeWorldStateCommandVO bountyJobs(WorldStateDTO state, String syndicate, boolean caches,
        boolean includeExplicitFilters) {
        List<Map<String, Object>> items = new ArrayList<>();
        for (SyndicateMissionDTO mission : state.syndicateMissions()) {
            if (!syndicate.equals(mission.syndicate()))
                continue;
            for (BountyCycleJobDTO bountyCycleJob : mission.supplementalJobs()) {
                boolean matches = caches
                    ? bountyCycleJob.missionTypeKey() != null && bountyCycleJob.challenge() != null
                        && bountyCycleJob.challenge().endsWith("/VaniaSafeCracker")
                    : "MT_EXTERMINATION".equals(bountyCycleJob.missionTypeKey()) && bountyCycleJob.tier() > 0
                        && bountyCycleJob.tier() == bountyCycleJob.totalTiers();
                // 未解析的节点和挑战不能凭文字相似度触发订阅。
                if ((!matches && !includeExplicitFilters) || bountyCycleJob.nodeName() == null
                    || bountyCycleJob.challengeName() == null)
                    continue;
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", mission.id());
                row.put("node", bountyCycleJob.node());
                row.put("nodeName", bountyCycleJob.nodeName());
                row.put("missionType", bountyCycleJob.missionType());
                row.put("challenge", bountyCycleJob.challenge());
                row.put("title", bountyCycleJob.challengeName());
                if (bountyCycleJob.challengeDescription() != null)
                    row.put("challengeDescription", bountyCycleJob.challengeDescription());
                row.put("tier", bountyCycleJob.tier());
                row.put("defaultMatch", matches);
                row.put("activationInstant", mission.activation() == null ? "" : mission.activation().toString());
                row.put("expiryInstant", mission.expiry() == null ? "" : mission.expiry().toString());
                items.add(row);
            }
        }
        return new WarframeWorldStateCommandVO(syndicate, Map.of("items", items));
    }

    /** 开放地形使用当前官方集团轮次的各档任务，允许按具体任务订阅。 */
    private static WarframeWorldStateCommandVO openWorldJobs(WorldStateDTO state, String title, String syndicate) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (SyndicateMissionDTO mission : state.syndicateMissions()) {
            if (!syndicate.equals(mission.syndicate())) {
                continue;
            }
            for (SyndicateJobDTO syndicateJob : mission.jobs()) {
                Instant expiry = syndicateJob.expiry() == null ? mission.expiry() : syndicateJob.expiry();
                if (expiry == null) {
                    continue;
                }
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", mission.id());
                row.put("node", mission.node());
                row.put("jobType", syndicateJob.jobType());
                row.put("title", CharSequenceUtil.blankToDefault(syndicateJob.type(), syndicateJob.jobType()));
                rows.add(row);
            }
        }
        return new WarframeWorldStateCommandVO(title, Map.of("items", rows));
    }

    /**
     * 加入一条数据并维护当前容器。
     *
     * @param result 当前正在组装的业务结果。
     * @param type 目标业务类型。
     * @param warframeWorldStateCommand 需要补全或转换的输出数据。
     */
    private static void add(List<WatchCandidate> result, WarframeSubscriptionTopic type,
        WarframeWorldStateCommandVO warframeWorldStateCommand) {
        Object value = warframeWorldStateCommand.data().get("items");
        if (!(value instanceof List<?> items)) {
            return;
        }
        for (Object item : items) {
            if (!(item instanceof Map<?, ?> source)) {
                continue;
            }
            Map<String, Object> values = new LinkedHashMap<>();
            source.forEach((key, entry) -> values.put(String.valueOf(key), entry));
            result.add(new WatchCandidate(type, values));
        }
    }

    /**
     * 规范化输入，消除查询或比较时的格式差异。
     *
     * @param value 待校验或规范化的文本。
     * @return 规范化后的文本，供比较或查找使用。
     */
    private static String normalize(String value) {
        return CharSequenceUtil.trim(CharSequenceUtil.emptyIfNull(value)).toLowerCase(Locale.ROOT);
    }

    /**
     * 规范化外部类型标识，便于同一业务规则比较。
     *
     * @param value 待校验或规范化的文本。
     * @return 规范化外部类型标识，便于同一业务规则比较对应的文本。
     */
    static String normalizeType(String value) {
        String normalized = normalize(value);
        WarframeSubscriptionTopic topic = WarframeSubscriptionTopic.find(normalized);
        return topic == null ? normalized : topic.getType();
    }

    /**
     * 规则字段允许使用管理端常见的 snake_case、camelCase 或中文名称。 WorldStateDTO 投影统一使用 camelCase，因此这里做一次只读的规范化查找。
     *
     * @param values 待处理的值集合。
     * @param requestedKey 请求的键。
     * @return 按当前字段合同转换的值，保留允许的缺省状态。
     */
    private static Object valueByKey(Map<String, Object> values, String requestedKey) {
        String normalizedRequestedKey = normalizeKey(requestedKey);
        for (Entry<String, Object> entry : values.entrySet()) {
            if (normalizeKey(entry.getKey()).equals(normalizedRequestedKey)) {
                return entry.getValue();
            }
        }
        return null;
    }

    /**
     * 规范化业务键，消除首尾空白和大小写差异。
     *
     * @param value 待校验或规范化的文本。
     * @return 规范化业务键，消除首尾空白和大小写差异对应的文本。
     */
    private static String normalizeKey(String value) {
        String normalized = normalize(value);
        return switch (normalized) {
            case "任务类型" -> "missiontype";
            case "节点" -> "node";
            case "奖励" -> "reward";
            case "地点" -> "location";
            default -> normalized.replaceAll("[\\s_-]+", "");
        };
    }

    /**
     * 计算内容的 SHA-256 摘要。
     *
     * @param value 待校验或规范化的文本。
     * @return 输入内容的 SHA-256 十六进制摘要。
     */
    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    record WatchCandidate(WarframeSubscriptionTopic type, Map<String, Object> values) {

        /**
         * 读取上游显式提供的稳定业务键。
         *
         * @return 上游提供的稳定业务键；缺省时为空。
         */
        String stableKey() {
            if (values.get("eventKey") instanceof String key)
                return key;
            for (String key : List.of("id", "node", "title", "name", "item", "missionType", "type", "location")) {
                Object value = values.get(key);
                if (value != null && CharSequenceUtil.isNotBlank(String.valueOf(value))) {
                    return sha256(type.getType() + ":" + key + ":" + value + ":"
                        + Objects.toString(values.get("expiryInstant"), ""));
                }
            }
            return type.getType() + ":" + sha256(values.toString());
        }

        /**
         * 读取当前任务或事件的有效期结束时间。
         *
         * @return 时间点对象。
         */
        private Instant expiry() {
            Object value = values.get("expiryInstant");
            return value instanceof String text && CharSequenceUtil.isNotBlank(text) ? Instant.parse(text) : null;
        }

        /**
         * 生成当前业务数据的简要说明。
         *
         * @return 当前业务数据的简要说明对应的文本。
         */
        private String summary() {
            String value = values.toString();
            return value.length() <= MAX_LOG_VALUE_LENGTH ? value : value.substring(0, MAX_LOG_VALUE_LENGTH) + "...";
        }

        /** @return 同时供主动图片和文字回退使用的事件标题、名称和可读字段。 */
        private Map<String, Object> displayRow(Instant now, String conditions) {
            Map<String, Object> fields = new LinkedHashMap<>();
            for (Entry<String, String> field : List.of(Map.entry("missionType", "任务"), Map.entry("planet", "星球"),
                Map.entry("faction", "阵营"), Map.entry("tier", type.isFissure() ? "遗物纪元" : "档位"),
                Map.entry("location", "地点"), Map.entry("item", "物品"), Map.entry("reward", "奖励"),
                Map.entry("title", "目标"), Map.entry("name", "名称"), Map.entry("attackerRewards", "进攻方奖励"),
                Map.entry("defenderRewards", "防守方奖励"), Map.entry("minEnemyLevel", "最低等级"),
                Map.entry("maxEnemyLevel", "最高等级"))) {
                Object value = values.get(field.getKey());
                if (value != null && CharSequenceUtil.isNotBlank(String.valueOf(value)))
                    fields.put(field.getValue(), value);
            }
            // 目标说明可能是命中依据，仅显示标题时用户无法核对本档为何触发。
            if (type.isBounty() && values.get("challengeDescription") instanceof String description
                && !description.isBlank() && !description.equals(fields.get("目标")) && !description.startsWith("/"))
                fields.merge("目标", description, (title, detail) -> title + " · " + detail);
            if (type.isFissure()) {
                Object systemName = values.get("systemName");
                if (systemName != null)
                    fields.putIfAbsent("星球", systemName);
                Object baseFaction = values.get("baseFaction");
                if (baseFaction != null && !fields.containsKey("阵营"))
                    fields.put("节点阵营", baseFaction);
            }
            if (values.get("activationInstant") instanceof String instant && CharSequenceUtil.isNotBlank(instant)) {
                Instant activation = Instant.parse(instant);
                fields.put("开始", WarframeTimeDisplay.format(activation));
                if (activation.isAfter(now))
                    fields.put("开始提示", WarframeTimeDisplay.commandCountdown(now, activation) + "后开始");
            }
            Instant expiry = expiry();
            if (expiry != null)
                fields.put("截止", WarframeTimeDisplay.format(expiry));
            if (values.get("remaining") instanceof String remaining && CharSequenceUtil.isNotBlank(remaining))
                fields.put("剩余", remaining);
            if (values.get(WarframeSubscriptionSpecDTO.WEAPON_BONUS) instanceof BigDecimal percent)
                fields.put("武器加成", percent.stripTrailingZeros().toPlainString() + "%");
            if (type == WarframeSubscriptionTopic.ARBITRATION) {
                Object grade = values.get(WarframeSubscriptionSpecDTO.ARBITRATION_GRADE);
                WarframeArbitrationEfficiencyGrade rating =
                    grade instanceof String code ? WarframeArbitrationEfficiencyGrade.find(code) : null;
                if (rating != null)
                    fields.put("评级", rating.label());
                if (values.get("essenceAmount") instanceof Number amount)
                    fields.put("社区估值", amount + " 精华/小时（社区估值）");
                if (values.get("upperQuartileAmount") instanceof Number upperQuartile)
                    fields.put("高效收益", upperQuartile + " 精华/小时");
                if (values.get("sampleCount") instanceof Number samples)
                    fields.put("样本", samples + " 场");
            }
            Object node = values.getOrDefault("nodeName", values.get("node"));
            String event = CharSequenceUtil.blankToDefault(Objects.toString(node, ""), type.getNotificationLabel());
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("topic", type.getNotificationLabel());
            row.put("topicCode", type.getType());
            row.put("event", event);
            fields.put("订阅条件", conditions);
            row.put("details", fields);
            if (type == WarframeSubscriptionTopic.ARBITRATION && values.get("essenceAmount") instanceof Number amount)
                row.put("essenceAmount", amount);
            return row;
        }

        /**
         * @param row 已规范化的通知展示数据
         * @return 包含同样信息的纯文字通知行
         */
        private static String messageLine(Map<String, Object> row) {
            Map<?, ?> details = (Map<?, ?>)row.get("details");
            String text = details.entrySet().stream().map(field -> field.getKey() + " " + field.getValue())
                .collect(Collectors.joining(" / "));
            String topic = row.get("topic").toString();
            String event = row.get("event").toString();
            String label = topic.equals(event) ? topic : topic + " · " + event;
            return "- " + label + (text.isEmpty() ? "" : "：" + text);
        }
    }

    private record TypedProjection(WarframeSubscriptionTopic type, WarframeWorldStateCommandVO output) {
    }

    record MatchedSubscription(WarframeGroupWatchRuleDTO rule, List<WatchCandidate> matches) {
    }

    private record NotificationRoutes(Set<Long> local, Set<Long> unavailable) {
    }

    private record SelectedChannel(BotGroupBot binding, BotChannelInstanceMetadata instance, BotPlatform platform) {
    }

    private static final class GroupNotification {

        private final long groupId;
        private final Map<Long, List<MatchedSubscription>> matchesByMember = new LinkedHashMap<>();

        /**
         * 构造分组通知，并保存初始化参数。
         *
         * @param groupId 订阅所属群组的本地主键。
         */
        private GroupNotification(long groupId) {
            this.groupId = groupId;
        }

        /** 保留认领时的规则快照，发送时无需再次逐项查询。 */
        private void add(MatchedSubscription subscription) {
            matchesByMember.computeIfAbsent(subscription.rule().getMemberId(), ignored -> new ArrayList<>())
                .add(subscription);
        }

        /**
         * 读取本批通知所属群组的本地主键。
         *
         * @return 当前操作计算或读取的数值。
         */
        private long groupId() {
            return groupId;
        }

        /**
         * 读取本批通知需要提醒的群成员主键集合。
         *
         * @return 按当前条件筛选或转换后的数据集合。
         */
        private Set<Long> memberIds() {
            return matchesByMember.keySet();
        }

        /** 只汇集发送时仍启用成员的规则及其已认领事件。 */
        private List<MatchedSubscription> subscriptions(List<Long> activeMembers) {
            return activeMembers.stream().flatMap(id -> matchesByMember.get(id).stream()).toList();
        }
    }
}
