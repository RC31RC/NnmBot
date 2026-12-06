package com.nnm.bot.warframe.persistent.curated.service.watch.impl;

import cn.hutool.core.text.CharSequenceUtil;

import cn.hutool.core.collection.CollUtil;
import com.nnm.bot.warframe.runtime.pojo.dto.arbitration.ArbitrationScheduleDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.BountyCycleJobDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.SyndicateMissionDTO;
import java.util.Map.Entry;
import com.nnm.bot.core.channel.model.BotChannelInstanceMetadata;
import com.nnm.bot.core.channel.model.BotChannelInstanceRecord;
import com.nnm.bot.core.channel.model.BotChannelKey;
import com.nnm.bot.core.channel.model.BotChannelTarget;
import com.nnm.bot.core.channel.model.BotChannelSnapshot;
import com.nnm.bot.core.channel.port.BotChannelInstanceIdentityResolver;
import com.nnm.bot.core.channel.port.BotChannelInstanceProvider;
import com.nnm.bot.core.channel.registry.BotChannelRegistry;
import com.nnm.bot.core.channel.runtime.BotChannelTargetSelector;
import com.nnm.bot.core.channel.runtime.ClusterBotRuntime;
import com.nnm.bot.core.channel.constant.BotChannelCapability;
import com.nnm.bot.core.channel.constant.BotChannelStatus;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.group.domain.BotGroupBot;
import com.nnm.bot.core.group.domain.BotGroupMember;
import com.nnm.bot.core.group.repository.BotGroupBotRepository;
import com.nnm.bot.core.group.repository.BotGroupMemberRepository;
import com.nnm.bot.core.messaging.model.BotProactiveGroupMessage;
import com.nnm.bot.core.messaging.sender.BotProactiveMessageSenderRouter;
import com.nnm.bot.warframe.persistent.curated.service.watch.WarframeWorldStateWatchService;
import com.nnm.bot.warframe.persistent.curated.config.watch.WarframeSubscriptionProperties;
import com.nnm.bot.warframe.runtime.constant.ArbitrationConstants.QueryType;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeWatchMatchDTO;
import com.nnm.bot.warframe.persistent.curated.cache.watch.WarframeSubscriptionEventMemory;
import com.nnm.bot.warframe.runtime.service.arbitration.WarframeArbitrationService;
import com.nnm.bot.warframe.runtime.mapper.worldstate.WarframeWorldStateProjector;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeGroupWatchRuleDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateCommandVO;
import com.nnm.bot.warframe.persistent.curated.service.watch.WarframeGroupWatchRuleService;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeReferenceProjectionEnrichmentService;
import com.nnm.bot.warframe.runtime.service.vendor.WarframeVendorRotationService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeSubscriptionTopic;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeSubscriptionSpecDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.SyndicateJobDTO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.WarframeWeaponVendorVO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.WarframeWeaponVendorVO.VendorVO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.WarframeWeaponVendorVO.WeaponVO;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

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

    private static final int MAX_LOG_VALUE_LENGTH = 160;
    @Resource
    private WarframeGroupWatchRuleService ruleService;
    /** 在同一进程内防止重复处理已认领的事件。 */
    @Resource
    private WarframeSubscriptionEventMemory eventMemory;
    @Resource
    private WarframeReferenceProjectionEnrichmentService projectionEnricher;
    @Resource
    private BotGroupBotRepository groupBotRepository;
    @Resource
    private BotGroupMemberRepository groupMemberRepository;
    @Resource
    private BotChannelInstanceProvider instanceProvider;
    @Resource
    private BotChannelInstanceIdentityResolver instanceIdentityResolver;
    @Resource
    private BotChannelRegistry channelRegistry;
    @Resource
    private BotProactiveMessageSenderRouter messageSenderRouter;
    @Resource
    private ObjectProvider<ClusterBotRuntime> clusterProvider;
    @Resource
    private BotChannelTargetSelector targetSelector;
    @Resource
    private WarframeSubscriptionProperties subscriptionProperties;
    @Resource
    private WarframeArbitrationService arbitrationService;
    /** 订阅与命令、世界数据共用同一套商人轮次。 */
    @Resource
    private WarframeVendorRotationService vendorRotations;
    @Resource
    private Clock warframeClock;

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
        eventMemory.pruneExpired();
        List<WarframeGroupWatchRuleDTO> rules = ruleService.findEnabledRules();
        if (rules.isEmpty()) {
            return;
        }
        Set<String> types = rules.stream().map(rule -> normalizeType(rule.getWatchType())).collect(Collectors.toSet());
        List<WatchCandidate> candidates = candidates(current, types);
        if (candidates.isEmpty()) {
            return;
        }
        NotificationRoutes routes = notificationRoutes(rules);
        List<MatchedSubscription> notifications = new ArrayList<>();
        for (WarframeGroupWatchRuleDTO rule : rules) {
            try {
                boolean local = routes.local().contains(rule.getGroupId());
                // 远端可发送或状态未知时，保留认领机会给实际持有连接的实例。
                if (rule.isNotifyEnabled() && !local && !routes.unavailable().contains(rule.getGroupId()))
                    continue;
                List<WatchCandidate> matches =
                    candidates.stream().filter(candidate -> matches(rule, candidate)).toList();
                if (CollUtil.isEmpty(matches)) {
                    continue;
                }
                Set<String> claimed = eventMemory.claim(rule.getId(), matches.stream()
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
            Set<Long> activeRules = ruleService.findActiveNotificationIds(
                notifications.stream().map(notification -> notification.rule().getId()).toList());
            Map<Long, GroupNotification> groups = new LinkedHashMap<>();
            for (MatchedSubscription notification : notifications) {
                WarframeGroupWatchRuleDTO rule = notification.rule();
                if (activeRules.contains(rule.getId())) {
                    groups.computeIfAbsent(rule.getGroupId(), GroupNotification::new).add(rule.getMemberId(),
                        notification.matches());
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
        if (WarframeSubscriptionSpecDTO.FILTER.equals(rule.getWatchKey())) {
            if ("*".equals(expected))
                return !Boolean.FALSE.equals(candidate.values().get("defaultMatch"));
            for (String alternative : expected.split("\\|")) {
                if (matchesFilter(alternative, candidate))
                    return true;
            }
            return false;
        }
        if (CharSequenceUtil.isBlank(rule.getWatchKey()) || "*".equals(CharSequenceUtil.trim(rule.getWatchKey()))) {
            return normalize(candidate.values().toString()).contains(expected);
        }
        Object actual = valueByKey(candidate.values(), rule.getWatchKey());
        return actual != null && normalize(String.valueOf(actual)).contains(expected);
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
            return invasionRewards(candidate).contains(filter);
        }
        if (candidate.type().isBounty()) {
            return containsField(candidate, filter, "missionType", "type", "jobType", "nodeName", "node", "challenge",
                "title");
        }
        String remaining = filter;
        boolean hard = candidate.type() == WarframeSubscriptionTopic.STEEL_FISSURES
            || Boolean.TRUE.equals(candidate.values().get("hard"));
        if (remaining.contains("普通")) {
            if (hard)
                return false;
            remaining = remaining.replace("普通", "");
        }
        if (remaining.contains("钢铁")) {
            if (!hard)
                return false;
            remaining = remaining.replace("钢铁", "");
        }
        Map<String,
            List<String>> tiers = Map.of("古纪", List.of("lith", "tier1", "古纪", "requiem", "安魂", "omnia", "全能"), "前纪",
                List.of("meso", "tier2", "前纪"), "中纪", List.of("neo", "tier3", "中纪"), "后纪",
                List.of("axi", "tier4", "后纪"), "安魂", List.of("requiem", "tier5", "安魂"), "全能",
                List.of("omnia", "tier6", "全能"));
        for (Entry<String, List<String>> tier : tiers.entrySet()) {
            if (!remaining.contains(tier.getKey()))
                continue;
            String actual = normalize(Objects.toString(candidate.values().get("tier"), ""));
            if (tier.getValue().stream().noneMatch(actual::contains))
                return false;
            remaining = remaining.replace(tier.getKey(), "");
        }
        if (CharSequenceUtil.isEmpty(remaining))
            return true;
        String node = normalize(Objects.toString(candidate.values().get("node"), ""));
        String nodeName = normalize(Objects.toString(candidate.values().get("nodeName"), ""));
        String system = normalize(Objects.toString(candidate.values().get("systemName"), ""));
        String planet = normalize(Objects.toString(candidate.values().get("planet"), ""));
        String mission = normalize(Objects.toString(candidate.values().get("missionType"),
            Objects.toString(candidate.values().get("type"), "")));
        // 条件中的星球与任务必须各自连续匹配，不能逐字拼凑出不存在的任务。
        if (CharSequenceUtil.isNotBlank(mission) && remaining.endsWith(mission)) {
            String location = remaining.substring(0, remaining.length() - mission.length());
            return CharSequenceUtil.isEmpty(location) || node.contains(location) || nodeName.contains(location)
                || system.contains(location) || planet.contains(location);
        }
        // 九重天按节点名订阅；H2 星云等数字身份不能被拆成单字模糊匹配。
        return node.contains(remaining) || nodeName.contains(remaining) || system.contains(remaining)
            || planet.contains(remaining);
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
        Instant horizon = now.plus(subscriptionProperties.getAdvanceNotice());
        // 仲裁由已采纳排期提供；PHP 可能完全不下发 Arbitration。
        try {
            ArbitrationScheduleDTO schedule = arbitrationService.query(QueryType.UPCOMING);
            if (schedule != null) {
                List<Map<String, Object>> rows = schedule.entries().stream()
                    .filter(entry -> entry.activation() != null && !entry.activation().isAfter(horizon)
                        && entry.expiry() != null && entry.expiry().isAfter(now))
                    .map(entry -> Map.<String, Object>of("id", entry.id(), "node", entry.node(), "missionType",
                        entry.missionType(), "planet", entry.planet(), "activationInstant",
                        entry.activation().toString(), "expiryInstant", entry.expiry().toString()))
                    .toList();
                projections.add(new TypedProjection(WarframeSubscriptionTopic.ARBITRATION,
                    new WarframeWorldStateCommandVO("仲裁", Map.of("items", rows))));
            }
        } catch (RuntimeException exception) {
            log.warn("Approved arbitration schedule unavailable for subscription matching", exception);
        }
        // 给投影附加原始协议身份，再执行本地化；显示名或剩余分钟变化不改变事件身份。
        projections = projections.stream().filter(projection -> watches(types, projection.type()))
            .map(WarframeWorldStateWatchServiceImpl::withEventKeys).toList();
        List<WarframeWorldStateCommandVO> outputs = projections.isEmpty() ? List.of()
            : projectionEnricher.enrichAll(projections.stream().map(TypedProjection::output).toList());
        List<WatchCandidate> result = new ArrayList<>();
        for (int index = 0; index < outputs.size(); index++) {
            add(result, projections.get(index).type(), outputs.get(index));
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
        WarframeWorldStateCommandVO projection = vendorRotations.steelPath(state);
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
        boolean special = subscriptionProperties.getSpecialInvasionRewards().stream()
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
            WarframeWeaponVendorVO weapons = vendorRotations.weapons();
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
        Map<Long, List<BotGroupBot>> bindings = groupBotRepository.findAllByGroup_IdInAndEnabledTrue(groupIds).stream()
            .collect(Collectors.groupingBy(BotGroupBot::getGroupId));
        Set<Long> local = new LinkedHashSet<>();
        Map<Long, List<BotChannelKey>> nonLocal = new LinkedHashMap<>();
        for (long groupId : groupIds) {
            List<BotGroupBot> groupBindings = bindings.getOrDefault(groupId, List.of());
            if (selectChannel(groupBindings, instances).isPresent()) {
                local.add(groupId);
                continue;
            }
            List<BotChannelKey> keys = groupBindings.stream().map(binding -> {
                BotChannelInstanceRecord instance = instances.get(binding.getBotInstanceId());
                return instance != null && instance.platform().name().equals(binding.getPlatform())
                    && CharSequenceUtil.isNotBlank(binding.getScopeKey()) ? instance : null;
            }).filter(Objects::nonNull)
                .filter(instance -> instance.platform().capabilities().contains(BotChannelCapability.TEXT_MESSAGE))
                .map(instance -> new BotChannelKey(instance.platform(), instance.botAccountId())).distinct().toList();
            nonLocal.put(groupId, keys);
        }
        List<BotChannelKey> externalKeys = nonLocal.values().stream().flatMap(List::stream).distinct().toList();
        Map<BotChannelKey, BotChannelSnapshot> shared =
            externalKeys.isEmpty() ? Map.of() : clusterProvider.getObject().snapshots(externalKeys);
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
        Map<Long, BotGroupMember> members = groupMemberRepository.findAllByIdInAndEnabledTrue(memberIds).stream()
            .collect(Collectors.toMap(BotGroupMember::getId, Function.identity()));
        Map<Long, List<BotGroupBot>> bindingsByGroup = groupBotRepository.findAllByGroup_IdInAndEnabledTrue(groupIds)
            .stream().collect(Collectors.groupingBy(BotGroupBot::getGroupId, LinkedHashMap::new, Collectors.toList()));
        Map<Long, BotChannelInstanceRecord> instances = loadInstancesByDatabaseId();

        for (GroupNotification notification : notifications) {
            try {
                List<Long> activeMembers = notification.memberIds().stream().filter(id -> {
                    BotGroupMember member = members.get(id);
                    return member != null && Objects.equals(member.getGroupId(), notification.groupId());
                }).toList();
                if (activeMembers.isEmpty()) {
                    continue;
                }
                Optional<SelectedChannel> selected =
                    selectChannel(bindingsByGroup.getOrDefault(notification.groupId(), List.of()), instances);
                if (selected.isEmpty()) {
                    log.warn("No connected bot for Warframe watch notification: groupId={}", notification.groupId());
                    continue;
                }
                SelectedChannel channel = selected.get();
                List<String> mentions =
                    activeMembers.stream().map(members::get).map(member -> switch (channel.platform()) {
                        case ONEBOT -> member.getQqId();
                        case QQ_OFFICIAL -> member.getMemberOpenid();
                    }).filter(CharSequenceUtil::isNotBlank).distinct().toList();
                messageSenderRouter.sendGroupText(channel.platform(),
                    new BotProactiveGroupMessage(channel.instance().botAccountId(), channel.binding().getScopeKey(),
                        notification.message(activeMembers), mentions));
            } catch (RuntimeException exception) {
                log.warn("Warframe watch notification failed and will not be retried: groupId={}",
                    notification.groupId(), exception);
            }
        }
    }

    /**
     * 加载实例按数据库标识。
     *
     * @return 以本方法约定的业务键组织的数据映射。
     */
    private Map<Long, BotChannelInstanceRecord> loadInstancesByDatabaseId() {
        Map<Long, BotChannelInstanceRecord> result = new LinkedHashMap<>();
        for (BotChannelInstanceRecord instance : instanceProvider.findAll()) {
            if (!instance.enabled()) {
                continue;
            }
            instanceIdentityResolver.resolveId(instance.platform(), instance.botAccountId())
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
    private Optional<SelectedChannel> selectChannel(List<BotGroupBot> bindings,
        Map<Long, BotChannelInstanceRecord> instances) {
        Optional<BotChannelTarget> selected =
            targetSelector.candidates(bindings, instances, Set.of(BotChannelCapability.TEXT_MESSAGE)).stream()
                .filter(target -> connected(
                    new SelectedChannel(target.binding(), target.instance(), target.instance().platform())))
                .findFirst();
        return selected
            .map(target -> new SelectedChannel(target.binding(), target.instance(), target.instance().platform()));
    }

    /**
     * 判断是否满足连接条件。
     *
     * @param channel 通道。
     * @return 满足本方法说明的业务条件时返回真，否则返回假。
     */
    private boolean connected(SelectedChannel channel) {
        BotChannelKey key = new BotChannelKey(channel.platform(), channel.instance().botAccountId());
        ClusterBotRuntime cluster = clusterProvider.getObject();
        if (!cluster.isLocalOwner(key))
            return false;
        return channelRegistry.find(key).map(snapshot -> snapshot.status() == BotChannelStatus.CONNECTED).orElse(false);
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
                row.put("minEnemyLevel", syndicateJob.minEnemyLevel());
                row.put("maxEnemyLevel", syndicateJob.maxEnemyLevel());
                row.put("expiryInstant", expiry.toString());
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

        /**
         * 构造通知消息的一行展示文本。
         *
         * @return 构造通知消息的一行展示文本对应的文本。
         */
        private String messageLine() {
            List<String> parts = new ArrayList<>();
            Object node = values.getOrDefault("nodeName", values.get("node"));
            if (node != null && CharSequenceUtil.isNotBlank(String.valueOf(node)))
                parts.add(String.valueOf(node));
            for (String key : List.of("missionType", "item", "reward", "location", "title", "name")) {
                Object value = values.get(key);
                if (value != null && CharSequenceUtil.isNotBlank(String.valueOf(value))) {
                    parts.add(String.valueOf(value));
                }
            }
            Object bonus = values.get(WarframeSubscriptionSpecDTO.WEAPON_BONUS);
            if (bonus instanceof BigDecimal percent) {
                parts.add(percent.stripTrailingZeros().toPlainString() + "%");
            }
            return "- " + type.getNotificationLabel() + "："
                + (CollUtil.isEmpty(parts) ? summary() : String.join(" / ", parts));
        }
    }

    private record TypedProjection(WarframeSubscriptionTopic type, WarframeWorldStateCommandVO output) {
    }

    private record MatchedSubscription(WarframeGroupWatchRuleDTO rule, List<WatchCandidate> matches) {
    }

    private record NotificationRoutes(Set<Long> local, Set<Long> unavailable) {
    }

    private record SelectedChannel(BotGroupBot binding, BotChannelInstanceMetadata instance, BotPlatform platform) {
    }

    private static final class GroupNotification {

        private final long groupId;
        private final Map<Long, List<WatchCandidate>> matchesByMember = new LinkedHashMap<>();

        /**
         * 构造分组通知，并保存初始化参数。
         *
         * @param groupId 订阅所属群组的本地主键。
         */
        private GroupNotification(long groupId) {
            this.groupId = groupId;
        }

        /**
         * 加入一条数据并维护当前容器。
         *
         * @param memberId 订阅所属群成员的本地主键。
         * @param matches 匹配集合。
         */
        private void add(long memberId, List<WatchCandidate> matches) {
            matchesByMember.computeIfAbsent(memberId, ignored -> new ArrayList<>()).addAll(matches);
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

        /**
         * 组装仍启用的成员对应的通知消息。
         *
         * @param activeMembers 发送前仍启用的成员主键。
         * @return 组装当前事件对应的通知消息对应的文本。
         */
        private String message(List<Long> activeMembers) {
            Map<String, WatchCandidate> unique = new LinkedHashMap<>();
            activeMembers.stream().flatMap(id -> matchesByMember.get(id).stream())
                .forEach(candidate -> unique.putIfAbsent(candidate.stableKey(), candidate));
            return "Warframe 蹲任务命中\n"
                + unique.values().stream().map(WatchCandidate::messageLine).collect(Collectors.joining("\n"));
        }
    }
}
