package com.nnm.bot.warframe.runtime.mapper.worldstate;

import static com.nnm.bot.warframe.runtime.mapper.WarframeTimeDisplay.format;

import cn.hutool.core.text.CharSequenceUtil;

import cn.hutool.core.collection.CollUtil;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeCircuitRotationTrack;
import com.nnm.bot.warframe.runtime.constant.WarframeBountyCycleConstants.Syndicate;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.ActiveMissionDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.AlertDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.ArchimedeaDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.BountyStaticPoolDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.ConstructionProgressDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.SentientOutpostDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.SortieDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.SyndicateMissionDTO;
import cn.hutool.core.util.ObjUtil;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO;
import com.nnm.bot.warframe.runtime.constant.WarframeFlashSaleConstants;
import com.nnm.bot.warframe.runtime.constant.WarframeGlobalUpgradeOperation;
import com.nnm.bot.warframe.runtime.constant.WarframeSyndicateMissions;
import com.nnm.bot.warframe.runtime.constant.WarframeWorldCycle;
import com.nnm.bot.warframe.runtime.constant.WarframeWorldStateResolutionStatus;
import com.nnm.bot.warframe.runtime.constant.WarframeWorldStateDisplayConstants.CalendarEvent;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateCommandVO;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.BountyCycleJobDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.BountyDifficultyDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.BountySiteJobDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.CalendarDayDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.CalendarEventDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.CalendarSeasonDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.CircuitChoiceDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.CommunityCounterDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.PagerMessageDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.TemporaryActivityDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.WorldStateMetadataDTO;

/**
 * WorldStateDTO 内部业务投影，供引用解析、管理端和订阅匹配使用。 命令展示字段由 WarframeWorldStateDisplayMapper 在引用解析之后选择。
 */
public final class WarframeWorldStateProjector {

    private static final long SECONDS_PER_MINUTE = 60;
    private static final long SECONDS_PER_HOUR = 60 * SECONDS_PER_MINUTE;
    private static final long SECONDS_PER_DAY = 24 * SECONDS_PER_HOUR;

    /**
     * 禁止实例化，仅通过本类的静态方法使用此能力。
     */
    private WarframeWorldStateProjector() {}

    /**
     * 构造警报的命令展示字段。
     *
     * @param state 已经解析的当前世界状态。
     * @return 当前命令的标题、状态及展示条目。
     */
    public static WarframeWorldStateCommandVO alerts(WorldStateDTO state) {
        List<Map<String, Object>> items = new ArrayList<>();
        for (AlertDTO alert : state.alerts()) {
            // 官方 WorldStateDTO 可能短时间保留已结束警报，当前命令只投影仍有效的任务。
            if (alert.expiry() != null && !alert.expiry().isAfter(Instant.now())) {
                continue;
            }
            Map<String,
                Object> item = item("id", alert.id(), "mission", alert.mission(), "reward", alert.reward(), "node",
                    alert.node(), "faction", alert.faction(), "minEnemyLevel", alert.minEnemyLevel(), "maxEnemyLevel",
                    alert.maxEnemyLevel(), "activation", format(alert.activation()), "activationInstant",
                    alert.activation() == null ? "" : alert.activation().toString(), "expiry", format(alert.expiry()),
                    "expiryInstant", alert.expiry() == null ? "" : alert.expiry().toString(), "remaining",
                    remaining(alert.expiry()));
            item.put("rewardItems", alert.rewardItems().stream()
                .map(reward -> item("item", reward.item(), "count", reward.count())).toList());
            if (alert.rewardCredits() != null)
                item.put("rewardCredits", alert.rewardCredits());
            items.add(item);
        }
        return output(state, "警报", "当前警报：" + items.size() + " 条", items, "items", "alertCount");
    }

    /**
     * 构造突击的命令展示字段。
     *
     * @param state 已经解析的当前世界状态。
     * @param archon 执刑官。
     * @return 当前命令的标题、状态及展示条目。
     */
    public static WarframeWorldStateCommandVO sorties(WorldStateDTO state, boolean archon) {
        List<SortieDTO> source = archon ? state.archonHunts() : state.allSorties();
        List<Map<String, Object>> items = source.stream().map(WarframeWorldStateProjector::sortie).toList();
        String title = archon ? "执刑官猎杀" : "突击";
        return output(state, title, title + "：" + items.size() + " 条", items, "items", "itemCount");
    }

    /**
     * 构造虚空商人的命令展示字段。
     *
     * @param state 已经解析的当前世界状态。
     * @return 当前命令的标题、状态及展示条目。
     */
    public static WarframeWorldStateCommandVO voidTrader(WorldStateDTO state) {
        List<Map<String, Object>> items = state.allVoidTraders().stream().map(trader -> {
            Map<String,
                Object> item = item("location", trader.location(), "activation", format(trader.activation()),
                    "activationInstant", trader.activation() == null ? "" : trader.activation().toString(), "expiry",
                    format(trader.expiry()), "expiryInstant", trader.expiry() == null ? "" : trader.expiry().toString(),
                    "remaining", remaining(trader.expiry()), "active", trader.active());
            item.put("inventory",
                trader.inventory().stream().map(
                    product -> item("item", product.item(), "ducats", product.ducats(), "credits", product.credits()))
                    .toList());
            return item;
        }).toList();
        return output(state, "奸商", "奸商数据：" + items.size() + " 条", items, "items", "itemCount");
    }

    /**
     * 构造每日特惠的命令展示字段。
     *
     * @param state 已经解析的当前世界状态。
     * @return 当前命令的标题、状态及展示条目。
     */
    public static WarframeWorldStateCommandVO dailyDeals(WorldStateDTO state) {
        List<Map<String, Object>> items = state.dailyDeals().stream()
            .map(deal -> item("item", deal.item(), "stock", deal.stock(), "sold", deal.sold(), "originalPrice",
                deal.originalPrice(), "salePrice", deal.salePrice(), "discount", saleDiscount(deal.discount()),
                "activation", format(deal.activation()), "activationInstant",
                deal.activation() == null ? "" : deal.activation().toString(), "expiry", format(deal.expiry()),
                "expiryInstant", deal.expiry() == null ? "" : deal.expiry().toString(), "remaining",
                remaining(deal.expiry())))
            .toList();
        return output(state, "每日特惠", "每日特惠：" + items.size() + " 条", items, "items", "itemCount");
    }

    /**
     * 构造入侵的命令展示字段。
     *
     * @param state 已经解析的当前世界状态。
     * @return 当前命令的标题、状态及展示条目。
     */
    public static WarframeWorldStateCommandVO invasions(WorldStateDTO state) {
        List<
            Map<String, Object>> items =
                state.invasions().stream().filter(invasion -> !invasion.completed())
                    .map(invasion -> item("id", invasion.id(), "node", invasion.node(), "completion",
                        invasion.completion(), "completed", invasion.completed(), "attackerFaction",
                        invasion.attackerFaction(), "defenderFaction", invasion.defenderFaction(), "attackerMissions",
                        invasion.attackerMissions(), "defenderMissions", invasion.defenderMissions(), "attackerReward",
                        invasion.attackerReward(), "defenderReward", invasion.defenderReward(), "activation",
                        format(invasion.activation()), "activationInstant",
                        invasion.activation() == null ? "" : invasion.activation().toString(), "attackerRewards",
                        invasion
                            .attackerRewards().stream()
                            .map(reward -> item("item", reward.item(), "count", reward.count())).toList(),
                        "defenderRewards",
                        (invasion.defenderRewards().isEmpty() && !invasion.attackerRewards().isEmpty()
                            && invasion.attackerReward() != null
                            && invasion.attackerReward().equals(invasion.defenderReward()) ? invasion.attackerRewards()
                                : invasion.defenderRewards())
                            .stream().map(reward -> item("item", reward.item(), "count", reward.count())).toList()))
                    .toList();
        return output(state, "入侵", "当前入侵：" + items.size() + " 条", items, "items", "itemCount");
    }

    /**
     * 构造裂隙的命令展示字段。
     *
     * @param state 已经解析的当前世界状态。
     * @param filter 筛选。
     * @param title 标题。
     * @return 当前命令的标题、状态及展示条目。
     */
    public static WarframeWorldStateCommandVO fissures(WorldStateDTO state, Predicate<ActiveMissionDTO> filter,
        String title) {
        Instant now = Instant.now();
        Instant endingSoonAt = now.plus(Duration.ofMinutes(10));
        List<Map<String, Object>> items = state.allActiveMissions().stream().filter(filter)
            .sorted(Comparator.comparing(ActiveMissionDTO::tier, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(ActiveMissionDTO::expiry, Comparator.nullsLast(Comparator.naturalOrder())))
            .map(mission -> item("id", mission.id(), "node", mission.node(), "missionType", mission.missionType(),
                "tier", mission.tier(), "tierKey", mission.tier(), "hard", mission.hard(), "voidStorm", mission.voidStorm(),
                "endingSoon", mission.expiry() != null && mission.expiry().isAfter(now)
                    && !mission.expiry().isAfter(endingSoonAt), "activation", format(mission.activation()),
                "activationInstant",
                mission.activation() == null ? "" : mission.activation().toString(), "expiry", format(mission.expiry()),
                "expiryInstant", mission.expiry() == null ? "" : mission.expiry().toString(), "remaining",
                remaining(mission.expiry())))
            .toList();
        return output(state, title, title + "：" + items.size() + " 条", items, "items", "itemCount");
    }

    /**
     * 构造钢铁路径的命令展示字段。
     *
     * @param state 已经解析的当前世界状态。
     * @return 当前命令的标题、状态及展示条目。
     */
    public static WarframeWorldStateCommandVO steelPath(WorldStateDTO state) {
        List<Map<String, Object>> items = currentRounds(state.steelPathOfferings(), ignored -> "steel-path",
            WorldStateDTO.SteelPathOfferingDTO::activation, WorldStateDTO.SteelPathOfferingDTO::expiry,
            snapshotTime(state))
            .stream()
            .map(offering -> item("id", offering.id(), "node", offering.node(), "reward", offering.reward(),
                "activation", format(offering.activation()), "activationInstant",
                offering.activation() == null ? "" : offering.activation().toString(), "expiry",
                format(offering.expiry()), "expiryInstant",
                offering.expiry() == null ? "" : offering.expiry().toString(), "remaining",
                remaining(offering.expiry())))
            .toList();
        return output(state, "钢铁奖励", "钢铁路径奖励：" + items.size() + " 条", items, "items", "itemCount");
    }

    /**
     * 构造周期的命令展示字段。
     *
     * @param state 已经解析的当前世界状态。
     * @return 当前命令的标题、状态及展示条目。
     */
    public static WarframeWorldStateCommandVO cycles(WorldStateDTO state) {
        return cycles(state, "平原");
    }

    /**
     * 构造周期的命令展示字段。
     *
     * @param state 已经解析的当前世界状态。
     * @param title 标题。
     * @return 当前命令的标题、状态及展示条目。
     */
    public static WarframeWorldStateCommandVO cycles(WorldStateDTO state, String title) {
        Map<WarframeWorldCycle, Object> cycles = new LinkedHashMap<>();
        if (ObjUtil.isNotNull(state.earthCycle())) {
            cycles.put(WarframeWorldCycle.EARTH,
                cycle(state.earthCycle().isDay() ? "白天" : "夜晚", state.earthCycle().expiry()));
        }
        if (ObjUtil.isNotNull(state.cetusCycle())) {
            cycles.put(WarframeWorldCycle.CETUS,
                cycle(state.cetusCycle().isDay() ? "白天" : "夜晚", state.cetusCycle().expiry()));
        }
        if (ObjUtil.isNotNull(state.vallisCycle())) {
            cycles.put(WarframeWorldCycle.VALLIS,
                cycle(state.vallisCycle().isWarm() ? "温暖" : "寒冷", state.vallisCycle().expiry()));
        }
        if (ObjUtil.isNotNull(state.cambionCycle())) {
            cycles.put(WarframeWorldCycle.CAMBION, cycle(state.cambionCycle().active(), state.cambionCycle().expiry()));
        }
        if (ObjUtil.isNotNull(state.zarimanCycle())) {
            cycles.put(WarframeWorldCycle.ZARIMAN, cycle(state.zarimanCycle().state(), state.zarimanCycle().expiry()));
        }
        if (ObjUtil.isNotNull(state.duviriCycle())) {
            cycles.put(WarframeWorldCycle.DUVIRI, cycle(state.duviriCycle().state(), state.duviriCycle().expiry()));
        }
        if (WarframeWorldCycle.DUVIRI.label().equals(title)) {
            cycles.keySet().removeIf(key -> key != WarframeWorldCycle.DUVIRI);
        }
        Map<String, Object> data = base(state, title);
        Map<String, Object> labels = new LinkedHashMap<>();
        cycles.forEach((key, cycle) -> labels.put(key.label(), cycle));
        data.put("cycles", labels);
        data.put("items", cycles.entrySet().stream().map(
            entry -> item("name", entry.getKey().label(), "cycleKey", entry.getKey().code(), "value", entry.getValue()))
            .toList());
        data.put("itemCount", cycles.size());
        return new WarframeWorldStateCommandVO(title + "：" + cycles.size() + " 个", data);
    }

    /**
     * 构造集团的命令展示字段。
     *
     * @param state 已经解析的当前世界状态。
     * @param title 标题。
     * @param matcher 匹配器。
     * @return 当前命令的标题、状态及展示条目。
     */
    public static WarframeWorldStateCommandVO syndicate(WorldStateDTO state, String title, Predicate<String> matcher) {
        List<Map<String, Object>> items = currentSyndicateRounds(state, matcher).stream()
            .map(mission -> item("id", mission.id(), "syndicateKey", mission.syndicate(), "syndicate",
                mission.syndicate(), "node", mission.node(), "nodes", mission.nodes(), "activation",
                format(mission.activation()), "activationInstant",
                mission.activation() == null ? "" : mission.activation().toString(), "expiry", format(mission.expiry()),
                "expiryInstant", mission.expiry() == null ? "" : mission.expiry().toString(), "remaining",
                remaining(mission.expiry()), "supplementStatus", mission.supplementStatus().code(), "supplementalJobs",
                mission.supplementalJobs().stream()
                    .map(job -> item("node", job.node(), "nodeName", job.nodeName(), "systemName", job.systemName(),
                        "missionType", job.missionType(), "missionTypeKey", job.missionTypeKey(), "challenge",
                        job.challenge(), "challengeName", job.challengeName(), "challengeDescription",
                        job.challengeDescription(), "ally", job.ally(), "allyName", job.allyName(), "resolutionStatus",
                        job.resolutionStatus().code()))
                    .toList(),
                "staticRewardPools",
                mission.staticRewardPools().stream().map(WarframeWorldStateProjector::bountyPool).toList(), "jobs",
                bountyJobs(mission), "campBounties", mission.campBounties().stream()
                    .map(camp -> item("label", camp.label(), "missions", camp.missions())).toList()))
            .toList();
        return output(state, title, title + "：" + items.size() + " 条", items, "items", "itemCount");
    }

    /**
     * 展示六个集团在当前快照给出的任务节点，类型由星图静态资料补充。
     *
     * @param state 当前世界状态。
     * @return 常规集团节点投影。
     */
    public static WarframeWorldStateCommandVO syndicateMissions(WorldStateDTO state) {
        List<Map<String, Object>> items = currentSyndicateRounds(state, WarframeSyndicateMissions::contains).stream()
            .map(group -> item("id", group.id(), "syndicate", group.syndicate(), "expiry", format(group.expiry()),
                "expiryInstant", group.expiry() == null ? "" : group.expiry().toString(), "missions",
                group.nodes().stream().map(node -> item("node", node, "nodeKey", node)).toList()))
            .toList();
        return output(state, "集团任务", "集团任务：" + items.size() + " 组", items, "items", "itemCount");
    }

    /**
     * 区分官方任务和经毫秒轮次核对的 oracle 补充任务；始终带解析状态，不合并历史排期。
     *
     * @param state 已解析的当前世界状态。
     * @param syndicate 当前分区所属集团，按官方代码精确匹配。
     * @return 当前地区的补充赏金任务与静态候选池。
     */
    public static WarframeWorldStateCommandVO bountyCycle(WorldStateDTO state, Syndicate syndicate) {
        List<Map<String, Object>> items =
            currentBountyRound(state, syndicate).stream().map(WarframeWorldStateProjector::bountyCycleRound).toList();
        return output(state, syndicate.title(), syndicate.title() + "：" + items.size() + " 组", items, "items",
            "itemCount");
    }

    /**
     * 返回符合当前条件的赏金{@code Jobs}集合。
     *
     * @param mission 任务
     * @return 匹配到的映射表列表
     */
    private static List<Map<String, Object>> bountyJobs(SyndicateMissionDTO mission) {
        return mission.jobs().stream().map(job -> item("jobType", value(job.jobType(), job.type()), "type",
            value(job.type(), job.isVault() ? "隔离库" : job.jobType()), "minEnemyLevel", job.minEnemyLevel(),
            "maxEnemyLevel", job.maxEnemyLevel(), "standingStages", job.standingStages(), "minMR", job.minMR(),
            "isVault", job.isVault(), "endless", job.endless(), "locationTag", job.locationTag(), "expiry",
            format(job.expiry()), "expiryInstant", job.expiry() == null ? "" : job.expiry().toString(), "remaining",
            remaining(job.expiry()), "timeBound", job.timeBound(), "rewardPoolReferences", job.rewardPoolReferences(),
            "rewards", job.rewardPool().stream().map(reward -> item("item", reward.item(), "count", reward.count(),
                "chance", reward.chance(), "rarity", reward.rarity())).toList()))
            .toList();
    }

    /**
     * 返回赏金周期轮次。
     *
     * @param mission 任务
     * @return 按键组织的对象映射
     */
    private static Map<String, Object> bountyCycleRound(SyndicateMissionDTO mission) {
        List<BountyCycleJobDTO> jobs = mission.supplementalJobs();
        List<BountyStaticPoolDTO> pools = mission.staticRewardPools().stream()
            .sorted(Comparator.comparing(BountyStaticPoolDTO::minLevel, Comparator.nullsLast(Integer::compareTo)))
            .toList();
        boolean matchByTier = !jobs.isEmpty() && jobs.size() == pools.size()
            && pools.stream().allMatch(pool -> pool.minLevel() != null)
            && pools.stream().map(BountyStaticPoolDTO::minLevel).distinct().count() == pools.size()
            && jobs.stream().filter(job -> job.tier() >= 1 && job.tier() <= pools.size()).map(job -> job.tier())
                .distinct().count() == jobs.size();
        boolean pairRewards = matchByTier && pools.stream().noneMatch(pool -> pool.rewards().isEmpty());
        return item("id", mission.id(), "syndicateKey", mission.syndicate(), "syndicate", mission.syndicate(), "nodes",
            mission.nodes(), "remaining", remaining(mission.expiry()), "jobs", bountyJobs(mission), "supplementStatus",
            mission.supplementStatus().code(), "expiry", format(mission.expiry()), "expiryInstant",
            mission.expiry() == null ? "" : mission.expiry().toString(), "supplementalJobs",
            jobs.stream().map(job -> bountyCycleJob(job, pairRewards ? pools.get(job.tier() - 1) : null,
                matchByTier ? pools.get(job.tier() - 1) : null)).toList(),
            "siteBounties", mission.siteBounties().stream().map(site -> item("key", site.key(), "name", site.name(),
                "jobs", site.jobs().stream().map(WarframeWorldStateProjector::bountySiteJob).toList())).toList(),
            "staticRewardPools",
            pairRewards ? List.of() : pools.stream().map(WarframeWorldStateProjector::bountyPool).toList());
    }

    /**
     * 仅按完整档位关联等级和候选池，奖励缺失时仍可使用已核实的等级。
     *
     * @param job 当前轮次任务
     * @param rewardPool 可逐档展示的候选池
     * @param levelPool 已与任务档位对应的等级来源
     * @return 命令与管理端共用的任务行
     */
    private static Map<String, Object> bountyCycleJob(BountyCycleJobDTO job, BountyStaticPoolDTO rewardPool,
        BountyStaticPoolDTO levelPool) {
        BountyDifficultyDTO normal = levelPool != null && levelPool.minLevel() > 0 && levelPool.maxLevel() != null
            && levelPool.maxLevel() >= levelPool.minLevel()
                ? new BountyDifficultyDTO(levelPool.minLevel(), levelPool.maxLevel(), null) : null;
        return item("tier", job.tier(), "node", job.node(), "nodeName", job.nodeName(), "systemName", job.systemName(),
            "missionType", job.missionType(), "missionTypeKey", job.missionTypeKey(), "challenge", job.challenge(),
            "challengeName", job.challengeName(), "challengeDescription", job.challengeDescription(), "ally",
            job.ally(), "allyName", job.allyName(), "resolutionStatus", job.resolutionStatus().code(),
            "normal", bountyDifficulty(normal), "steelPath",
            bountyDifficulty(levelPool == null ? null : levelPool.steelPath()), "candidateRewardPool",
            rewardPool == null ? null : bountyPool(rewardPool));
    }

    /** 据点补充源提供经轮次核对的可读名称，原始代码仍交给正常的引用解析。 */
    private static Map<String, Object> bountySiteJob(BountySiteJobDTO job) {
        Map<String, Object> result = item("tier", job.tier(), "node", job.node(), "missionType", job.missionType(),
            "challengeDescription", job.challengeDescription(), "normal", bountyDifficulty(job.normal()),
            "steelPath", bountyDifficulty(job.steelPath()));
        if (CharSequenceUtil.isNotBlank(job.node()) && !WarframeWorldStateResolutionMapper.isProtocolLabel(job.node()))
            result.put("nodeResolutionStatus", WarframeWorldStateResolutionStatus.DIRECT.code());
        if (CharSequenceUtil.isNotBlank(job.missionType())
            && !WarframeWorldStateResolutionMapper.isProtocolLabel(job.missionType()))
            result.put("missionTypeResolutionStatus", WarframeWorldStateResolutionStatus.DIRECT.code());
        return result;
    }

    /** 将可确认的档位配置转换为命令和网页共用的展示字段。 */
    private static Map<String, Object> bountyDifficulty(BountyDifficultyDTO difficulty) {
        return difficulty == null ? null : item("minEnemyLevel", difficulty.minEnemyLevel(), "maxEnemyLevel",
            difficulty.maxEnemyLevel(), "standing", difficulty.standing());
    }

    /**
     * 返回赏金池。
     *
     * @param pool 池
     * @return 按键组织的对象映射
     */
    private static Map<String, Object> bountyPool(BountyStaticPoolDTO pool) {
        return item("poolId", pool.id(), "name", pool.name(), "siteKey", pool.siteKey(), "site", pool.site(),
            "minEnemyLevel", pool.minLevel(), "maxEnemyLevel", pool.maxLevel(), "rewards",
            pool.rewards().stream()
                .map(reward -> item("itemKey", reward.itemKey(), "displayName",
                    value(reward.displayName(), reward.itemKey()), "count", reward.count(), "probability",
                    reward.probability(), "imageUrl", reward.imageUrl()))
                .toList());
    }

    /**
     * 以官方快照时点选出该地区最近启动且尚未结束的一轮；未生效的安排仍保留在快照中。
     *
     * @param state 官方动态快照及其补充数据。
     * @param syndicate 地区对应的官方集团。
     * @return 当前轮次；没有有效记录时为空。
     */
    public static Optional<SyndicateMissionDTO> currentBountyRound(WorldStateDTO state, Syndicate syndicate) {
        Instant asOf = snapshotTime(state);
        return state.syndicateMissions().stream().filter(mission -> syndicate.matches(mission.syndicate()))
            .filter(mission -> mission.expiry() != null && asOf.isBefore(mission.expiry()))
            .filter(mission -> mission.activation() == null || !asOf.isBefore(mission.activation()))
            .max(Comparator.comparing(SyndicateMissionDTO::activation, Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparing(SyndicateMissionDTO::expiry));
    }

    /**
     * 在同一官方快照时点挑选每个集团最新生效的记录，供展示与字段检查共享。
     *
     * @param state 已解析快照。
     * @param matcher 当前视图允许显示的集团。
     * @return 最新的各集团记录，保持集团首次出现顺序。
     */
    public static List<SyndicateMissionDTO> currentSyndicateRounds(WorldStateDTO state, Predicate<String> matcher) {
        return currentRounds(
            state.syndicateMissions().stream().filter(mission -> matcher.test(value(mission.syndicate(), ""))).toList(),
            SyndicateMissionDTO::syndicate, SyndicateMissionDTO::activation, SyndicateMissionDTO::expiry,
            snapshotTime(state));
    }

    /**
     * 返回快照时间。
     *
     * @param state 状态
     * @return {@code Instant}
     */
    private static Instant snapshotTime(WorldStateDTO state) {
        WorldStateMetadataDTO metadata = state.metadata();
        if (metadata.providerTimestamp() != null)
            return metadata.providerTimestamp();
        return metadata.fetchedAt() == null ? Instant.now() : metadata.fetchedAt();
    }

    /**
     * 返回符合当前条件的当前{@code Rounds}集合。
     *
     * @param rows 数据行集合
     * @param identity 身份
     * @param activation {@code activation}
     * @param expiry 过期时间
     * @param asOf 本次操作使用的{@code asOf}
     * @return 匹配到的T列表
     */
    private static <T> List<T> currentRounds(List<T> rows, Function<T, String> identity,
        Function<T, Instant> activation, Function<T, Instant> expiry, Instant asOf) {
        Comparator<T> order = Comparator.comparing(activation, Comparator.nullsFirst(Comparator.naturalOrder()))
            .thenComparing(expiry, Comparator.nullsFirst(Comparator.naturalOrder()));
        Map<String, T> selected = new LinkedHashMap<>();
        List<T> unidentified = new ArrayList<>();
        for (T row : rows) {
            Instant start = activation.apply(row);
            Instant end = expiry.apply(row);
            if ((start != null && start.isAfter(asOf)) || (end != null && !asOf.isBefore(end)))
                continue;
            String key = identity.apply(row);
            if (CharSequenceUtil.isBlank(key))
                unidentified.add(row);
            else
                selected.merge(key, row,
                    (existing, candidate) -> order.compare(candidate, existing) >= 0 ? candidate : existing);
        }
        List<T> result = new ArrayList<>(selected.values());
        result.addAll(unidentified);
        return result;
    }

    /**
     * 构造夜波的命令展示字段。
     *
     * @param state 已经解析的当前世界状态。
     * @return 当前命令的标题、状态及展示条目。
     */
    public static WarframeWorldStateCommandVO nightwave(WorldStateDTO state) {
        List<Map<String, Object>> items = state.nightwave().stream()
            .map(mission -> item("id", mission.id(), "challenge", mission.challenge(), "title", mission.title(),
                "description", mission.desc(), "reputation", mission.reputation(), "daily", mission.isDaily(),
                "activation", format(mission.activation()), "expiry", format(mission.expiry()), "expiryInstant",
                mission.expiry() == null ? "" : mission.expiry().toString(), "remaining", remaining(mission.expiry())))
            .toList();
        return output(state, "电波", "电波任务：" + items.size() + " 条", items, "items", "itemCount");
    }

    /**
     * 构造科研的命令展示字段。
     *
     * @param state 已经解析的当前世界状态。
     * @param title 标题。
     * @param filter 筛选。
     * @return 当前命令的标题、状态及展示条目。
     */
    public static WarframeWorldStateCommandVO archimedeas(WorldStateDTO state, String title,
        Predicate<ArchimedeaDTO> filter) {
        List<Map<String, Object>> items = currentRounds(state.archimedeas().stream().filter(filter).toList(),
            ArchimedeaDTO::typeKey, ArchimedeaDTO::activation, ArchimedeaDTO::expiry, snapshotTime(state))
            .stream()
            .map(conquest -> item("id", conquest.id(), "type", conquest.typeKey(), "typeKey", conquest.typeKey(),
                "activation", format(conquest.activation()), "activationInstant",
                conquest.activation() == null ? "" : conquest.activation().toString(), "expiry",
                format(conquest.expiry()), "expiryInstant",
                conquest.expiry() == null ? "" : conquest.expiry().toString(), "remaining",
                remaining(conquest.expiry()), "personalModifiers", conquest.personalModifiers(), "missions",
                conquest.missions().stream()
                    .map(mission -> item("faction", mission.faction(), "factionKey", mission.factionKey(),
                        "missionType", mission.missionType(), "missionTypeKey", mission.missionTypeKey(), "deviation",
                        mission.deviation(), "risks", mission.risks(), "eliteOnlyRisks", mission.eliteOnlyRisks()))
                    .toList()))
            .toList();
        return output(state, title, title + "：" + items.size() + " 条", items, "items", "itemCount");
    }

    /**
     * 构造沉沦之地的当前周次和楼层挑战。
     *
     * @param state 已经解析的当前世界状态。
     * @return 当前命令的标题、状态及展示条目。
     */
    public static WarframeWorldStateCommandVO descents(WorldStateDTO state) {
        Instant now = Instant.now();
        List<Map<String, Object>> items = state.descents().stream()
            .filter(descent -> (descent.activation() == null || !descent.activation().isAfter(now))
                && (descent.expiry() == null || descent.expiry().isAfter(now)))
            .max(Comparator
                .comparing(WorldStateDTO.DescentDTO::activation, Comparator.nullsFirst(Comparator.naturalOrder())))
            .stream()
            .map(descent -> item("seed", descent.seed(), "activation", format(descent.activation()), "expiry",
                format(descent.expiry()), "expiryInstant", descent.expiry() == null ? "" : descent.expiry().toString(),
                "remaining", remaining(descent.expiry()), "rewardStatus", "官方周轮换未提供奖励池；暂无法核实本周奖励", "challenges",
                descent.challenges().stream()
                    .map(challenge -> item("index", challenge.index(), "type", challenge.type(), "challenge",
                        challenge.challenge(), "level", challenge.level(), "specs", challenge.specs(), "auras",
                        challenge.auras()))
                    .toList()))
            .toList();
        return output(state, "沉沦之地", "沉沦之地：" + items.size() + " 个轮换", items, "items", "itemCount");
    }

    /** @param state 当前官方快照；@return Tmp.pgr 消息和按商品分开的 QTCC 活动目标。 */
    public static WarframeWorldStateCommandVO temporaryActivities(WorldStateDTO state) {
        List<Map<String, Object>> items = new ArrayList<>();
        TemporaryActivityDTO temporary = state.temporaryActivity();
        if (temporary != null) {
            if (temporary.pager() != null) {
                PagerMessageDTO pager = temporary.pager();
                items.add(item("title", "寻呼机消息", "description", pager.message(), "language", pager.language(),
                    "publishedAt", format(pager.timestamp())));
            }
            for (CommunityCounterDTO counter : temporary.counters()) {
                items.add(item("title", "QTCC 社区活动", "item", counter.item(), "current", counter.current(), "goalCount",
                    counter.target()));
            }
        }
        return output(state, "社区活动与寻呼机", "社区活动与寻呼机：" + items.size() + " 条", items, "items", "itemCount");
    }

    /**
     * 构造全局升级的命令展示字段。
     *
     * @param state 已经解析的当前世界状态。
     * @return 当前命令的标题、状态及展示条目。
     */
    public static WarframeWorldStateCommandVO globalUpgrades(WorldStateDTO state) {
        List<Map<String, Object>> items = state.globalUpgrades().stream().map(upgrade -> {
            WarframeGlobalUpgradeOperation operation = WarframeGlobalUpgradeOperation.fromCode(upgrade.operationType());
            return item("id", upgrade.id(), "upgradeType", upgrade.upgradeType(), "operationTypeKey",
                upgrade.operationType(), "operationType", operation == null ? upgrade.operationType() : "乘以",
                "operationTypeResolutionStatus",
                operation == null ? null : WarframeWorldStateResolutionStatus.DIRECT.code(), "value", upgrade.value(),
                "formattedValue", operation == null ? null : operation.format(upgrade.value()), "activation",
                format(upgrade.activation()), "activationInstant",
                upgrade.activation() == null ? "" : upgrade.activation().toString(), "expiry", format(upgrade.expiry()),
                "expiryInstant", upgrade.expiry() == null ? "" : upgrade.expiry().toString(), "remaining",
                remaining(upgrade.expiry()));
        }).toList();
        return output(state, "全局增益", "全局增益：" + items.size() + " 条", items, "items", "itemCount");
    }

    /**
     * 构造限时促销的命令展示字段。
     *
     * @param state 已经解析的当前世界状态。
     * @return 当前命令的标题、状态及展示条目。
     */
    public static WarframeWorldStateCommandVO flashSales(WorldStateDTO state) {
        List<Map<String, Object>> items = state.flashSales().stream()
            .map(sale -> item("id", sale.id(), "item", sale.uniqueName(), "discount", saleDiscount(sale.discount()),
                "regularOverride", sale.regularOverride(), "premiumOverride", sale.premiumOverride(), "shownInMarket",
                sale.shownInMarket(), "featured", sale.featured(), "popular", sale.popular(), "activation",
                format(sale.activation()), "activationInstant",
                sale.activation() == null ? "" : sale.activation().toString(), "expiry", format(sale.expiry()),
                "expiryInstant", sale.expiry() == null ? "" : sale.expiry().toString(), "remaining",
                remaining(sale.expiry())))
            .toList();
        return output(state, WarframeFlashSaleConstants.SECTION_TITLE, "限时促销：" + items.size() + " 条", items, "items",
            "itemCount");
    }

    /**
     * 返回销售折扣。
     *
     * @param percentage {@code percentage}
     * @return 销售折扣文本
     */
    private static String saleDiscount(Double percentage) {
        return percentage == null || !Double.isFinite(percentage) || percentage < 0 || percentage > 100 ? ""
            : BigDecimal.valueOf(percentage).stripTrailingZeros().toPlainString() + "%";
    }

    /**
     * 构造常驻敌人的命令展示字段。
     *
     * @param state 已经解析的当前世界状态。
     * @return 当前命令的标题、状态及展示条目。
     */
    public static WarframeWorldStateCommandVO persistentEnemies(WorldStateDTO state) {
        List<Map<String, Object>> items = state.persistentEnemies().stream()
            .map(enemy -> item("id", enemy.id(), "agentType", enemy.agentType(), "locationTag", enemy.locationTag(),
                "rank", enemy.rank(), "healthPercent", enemy.healthPercent(), "fleeDamage", enemy.fleeDamage(),
                "region", enemy.region(), "lastDiscoveredTime", format(enemy.lastDiscoveredTime()),
                "lastDiscoveredLocation", enemy.lastDiscoveredLocation(), "discovered", enemy.discovered(),
                "usingTicketing", enemy.usingTicketing()))
            .toList();
        return output(state, "小小黑", "小小黑：" + items.size() + " 条", items, "items", "itemCount");
    }

    /**
     * 构造事件的命令展示字段。
     *
     * @param state 已经解析的当前世界状态。
     * @return 当前命令的标题、状态及展示条目。
     */
    public static WarframeWorldStateCommandVO events(WorldStateDTO state) {
        List<Map<String, Object>> items =
            state.events().stream()
                .map(event -> item("id", event.id(), "title", event.title(), "description", event.description(),
                    "category", event.category(), "node", value(event.victimNode(), event.node()),
                    "eventNodeKey", event.victimNode() == null ? null : event.node(), "progress", event.progress(), "goal",
                    event.goal(), "activation", format(event.activation()), "activationInstant",
                    event.activation() == null ? "" : event.activation().toString(), "expiry", format(event.expiry()),
                    "expiryInstant", event.expiry() == null ? "" : event.expiry().toString(), "remaining",
                    remaining(event.expiry()), "rewards", event.rewards().stream()
                        .map(reward -> item("item", reward.item(), "count", reward.count())).toList(),
                    "rewardCredits", event.rewardCredits()))
                .toList();
        return output(state, "活动目标", "活动目标：" + items.size() + " 条", items, "items", "itemCount");
    }

    /**
     * 展示当前商城分类和商品，不把分类推荐解释为折扣。
     *
     * @param state 已解析的当前世界状态。
     * @return 有序分类和待静态查询补全的商品。
     */
    public static WarframeWorldStateCommandVO market(WorldStateDTO state) {
        List<Map<String, Object>> items = state.marketCategories().stream()
            .map(category -> item("title", category.title(), "categoryCode", category.categoryCode(), "categoryIcon",
                category.categoryIcon(), "addToMenu", category.addToMenu(), "inventory",
                category.inventory().stream().map(product -> item("item", product.item())).toList()))
            .toList();
        return output(state, "商城分类", "商城分类：" + items.size() + " 类", items, "items", "itemCount");
    }

    /**
     * 构造新闻的命令展示字段。
     *
     * @param state 已经解析的当前世界状态。
     * @return 当前命令的标题、状态及展示条目。
     */
    public static WarframeWorldStateCommandVO news(WorldStateDTO state) {
        List<Map<String, Object>> items = state.news().stream()
            .map(news -> item("id", news.id(), "title", news.title(), "link", news.link(), "imageUrl", news.imageUrl(),
                "publishedAt", format(news.publishedAt()), "expiry", format(news.expiry()), "expiryInstant",
                news.expiry() == null ? "" : news.expiry().toString(), "priority", news.priority()))
            .toList();
        return output(state, "新闻", "新闻：" + items.size() + " 条", items, "items", "itemCount");
    }

    /**
     * 构造建设进度的命令展示字段。
     *
     * @param state 已经解析的当前世界状态。
     * @return 当前命令的标题、状态及展示条目。
     */
    public static WarframeWorldStateCommandVO constructionProgress(WorldStateDTO state) {
        ConstructionProgressDTO progress = state.constructionProgress();
        List<Map<String, Object>> items = progress == null ? List.of()
            : List.of(item("name", "巨人战舰", "progress", progress.fomorian()),
                item("name", "利刃豺狼", "progress", progress.razorback()),
                item("name", "未标明项目", "progress", progress.unknown()));
        return output(state, "舰队建造", "舰队建造进度", items, "items", "itemCount");
    }

    /**
     * 构造Sentient前哨站的命令展示字段。
     *
     * @param state 已经解析的当前世界状态。
     * @return 当前命令的标题、状态及展示条目。
     */
    public static WarframeWorldStateCommandVO sentientOutposts(WorldStateDTO state) {
        SentientOutpostDTO outpost = state.sentientOutpost();
        return output(state, "感知者先遣舰", "感知者先遣舰当前节点",
            outpost == null ? List.of() : List.of(item("node", outpost.node(), "nodeKey", outpost.node(),
                "windowSource", outpost.estimatedWindow() ? "按官方快照时刻估算" : outpost.expiry() == null ? null : "官方时段",
                "description", "面纱比邻星的九重天节点。登舰完成异常目标可获得异常碎片。", "activation", format(outpost.activation()),
                "activationInstant", outpost.activation() == null ? "" : outpost.activation().toString(), "expiry",
                format(outpost.expiry()), "expiryInstant", outpost.expiry() == null ? "" : outpost.expiry().toString(),
                "remaining", remaining(outpost.expiry()))),
            "items", "itemCount");
    }

    /**
     * 构造氏族倡议的命令展示字段。
     *
     * @param state 已经解析的当前世界状态。
     * @return 当前命令的标题、状态及展示条目。
     */
    public static WarframeWorldStateCommandVO clanInitiatives(WorldStateDTO state) {
        // 官方列表包含本周和下周；按周序号选择较早一条，不把下周候选当本周奖励。
        return output(state, "氏族周任务", "氏族周任务",
            state.clanInitiatives().stream()
                .sorted(Comparator
                    .comparing(WorldStateDTO.ClanInitiativeDTO::week, Comparator.nullsLast(Comparator.naturalOrder())))
                .limit(1)
                .map(
                    clan -> item("week", clan.week(), "location", clan.region(), "rewards",
                        clan.rewards().stream()
                            .map(reward -> item("item", reward.item(), "count", reward.count(), "points",
                                reward.points(), "claimed", reward.claimed()))
                            .toList()))
                .toList(),
            "items", "itemCount");
    }

    /** 同一快照下独立计算两条回廊路线，合并后一次性解析名称、图片与未命中字段。 */
    public static WarframeWorldStateCommandVO circuit(WorldStateDTO state,
        BiFunction<WarframeCircuitRotationTrack, CircuitChoiceDTO, List<String>> predictNext) {
        List<Map<String, Object>> rewards = new ArrayList<>();
        for (WarframeCircuitRotationTrack track : WarframeCircuitRotationTrack.values()) {
            List<Map<String, Object>> route = circuitRoute(state, track, predictNext);
            route.forEach(row -> row.put("incarnon", track == WarframeCircuitRotationTrack.HARD));
            rewards.addAll(route);
        }
        return output(state, "回廊", "回廊每周奖励", rewards, "items", "itemCount");
    }

    /**
     * 保留本周官方候选。下周优先使用与本周截止衔接的官方期次，缺失时才查询已对齐的社区循环。
     * @param state 本次展示使用的官方快照。
     * @param track 普通或钢铁之路轨道。
     * @param predictNext 缺少下周官方候选时，按当前轮次查询社区数据。
     * @return 带期次与来源标记的奖励候选。
     */
    public static WarframeWorldStateCommandVO circuit(WorldStateDTO state, WarframeCircuitRotationTrack track,
        BiFunction<WarframeCircuitRotationTrack, CircuitChoiceDTO, List<String>> predictNext) {
        return output(state, track == WarframeCircuitRotationTrack.HARD ? "灵化轮换" : "普通回廊",
            "回廊每周奖励", circuitRoute(state, track, predictNext), "items", "itemCount");
    }

    /** 命令和管理端共用单条路线的时间窗判断，缺少本周数据时不推断下一轮。 */
    private static List<Map<String, Object>> circuitRoute(WorldStateDTO state, WarframeCircuitRotationTrack track,
        BiFunction<WarframeCircuitRotationTrack, CircuitChoiceDTO, List<String>> predictNext) {
        List<CircuitChoiceDTO> schedules = state.circuitChoices().stream()
            .filter(choice -> track.acceptsCategory(choice.category()) && CollUtil.isNotEmpty(choice.choices()))
            .toList();
        List<CircuitChoiceDTO> current = currentRounds(schedules, ignored -> track.getCategory(),
            CircuitChoiceDTO::activation, CircuitChoiceDTO::expiry, snapshotTime(state));
        List<Map<String, Object>> rewards = new ArrayList<>();
        if (!current.isEmpty()) {
            CircuitChoiceDTO active = current.getFirst();
            rewards.addAll(circuitRewards(active.choices(), active.activation(), active.expiry(), false, false));
            rewards.addAll(nextCircuitRewards(state, track, schedules, active, predictNext));
        }
        return rewards;
    }

    /** 下一轮必须紧接当前官方窗口，重复但相互冲突的排期不用于预测。 */
    private static List<Map<String, Object>> nextCircuitRewards(WorldStateDTO state, WarframeCircuitRotationTrack track,
        List<CircuitChoiceDTO> schedules, CircuitChoiceDTO active,
        BiFunction<WarframeCircuitRotationTrack, CircuitChoiceDTO, List<String>> predictNext) {
        if (active.expiry() == null)
            return List.of();
        List<CircuitChoiceDTO> next = schedules.stream()
            .filter(choice -> active.expiry().equals(choice.activation()) && choice.expiry() != null
                && choice.expiry().isAfter(choice.activation()))
            .distinct().limit(2).toList();
        if (next.size() == 1) {
            CircuitChoiceDTO following = next.getFirst();
            return circuitRewards(following.choices(), following.activation(), following.expiry(), true, false);
        }
        if (!next.isEmpty() || active.activation() == null || state.metadata().stale())
            return List.of();
        return circuitRewards(predictNext.apply(track, active), active.expiry(), null, true, true);
    }

    /** 标注期次和预计来源，保留原始物品路径供已采纳资料解析。 */
    private static List<Map<String, Object>> circuitRewards(List<String> choices, Instant activation, Instant expiry,
        boolean next, boolean estimated) {
        return choices.stream().map(name -> item("item", name.startsWith("/") ? name
                : name.replaceAll("([a-z0-9])([A-Z])", "$1 $2").replace(" And ", " & "),
            "next", next, "estimated", estimated, "activation", format(activation),
            "expiry", format(expiry), "expiryInstant", expiry == null ? "" : expiry.toString())).toList();
    }

    /**
     * 构造日历的命令展示字段。
     *
     * @param state 已经解析的当前世界状态。
     * @return 当前命令的标题、状态及展示条目。
     */
    public static WarframeWorldStateCommandVO calendar(WorldStateDTO state) {
        List<Map<String, Object>> days = new ArrayList<>();
        for (CalendarSeasonDTO season : currentRounds(state.calendarSeasons(), WorldStateDTO.CalendarSeasonDTO::season,
            WorldStateDTO.CalendarSeasonDTO::activation, WorldStateDTO.CalendarSeasonDTO::expiry,
            snapshotTime(state))) {
            for (CalendarDayDTO day : season.days()) {
                List<Map<String, Object>> challenges = new ArrayList<>();
                List<Map<String, Object>> rewards = new ArrayList<>();
                for (CalendarEventDTO event : day.events()) {
                    if (CalendarEvent.CHALLENGE.matches(event.type())) {
                        challenges.add(item("title", event.title(), "challenge", event.title(), "description",
                            event.description()));
                    } else if (CalendarEvent.REWARD.matches(event.type())) {
                        rewards.add(item("item", event.reward(), "description", event.description()));
                    }
                }
                if (challenges.isEmpty() && rewards.isEmpty())
                    continue;
                Map<String, Object> entry = item("date", day.date(), "season", season.season(),
                    "expiryInstant", season.expiry() == null ? "" : season.expiry().toString());
                entry.put("challenges", challenges);
                entry.put("rewards", rewards);
                days.add(entry);
            }
        }
        return output(state, "1999日历", "1999 日历：" + days.size() + " 个有任务或奖励的日期", days, "items", "itemCount");
    }

    /**
     * 构造宝库商人的命令展示字段。
     *
     * @param state 已经解析的当前世界状态。
     * @return 当前命令的标题、状态及展示条目。
     */
    public static WarframeWorldStateCommandVO vaultTrader(WorldStateDTO state) {
        return output(state, "宝库商人", "宝库商人",
            state.vaultTraders().stream()
                .map(trader -> item("location", trader.location(), "activation", format(trader.activation()),
                    "activationInstant", trader.activation() == null ? "" : trader.activation().toString(), "expiry",
                    format(trader.expiry()), "expiryInstant", trader.expiry() == null ? "" : trader.expiry().toString(),
                    "inventory", trader.inventory().stream().map(product -> {
                        Map<String, Object> row = item("item", product.item());
                        if (product.ayaPrice() != null)
                            row.put("ayaPrice", product.ayaPrice());
                        if (product.regalAyaPrice() != null)
                            row.put("regalAyaPrice", product.regalAyaPrice());
                        return row;
                    }).toList()))
                .toList(),
            "items", "itemCount");
    }

    /**
     * 构造当前数据不可用时的明确展示结果。
     *
     * @param state 已经解析的当前世界状态。
     * @param name 当前业务对象的名称。
     * @return 当前命令的标题、状态及展示条目。
     */
    public static WarframeWorldStateCommandVO unavailable(WorldStateDTO state, String name) {
        Map<String, Object> data = base(state, name);
        data.put("available", false);
        return new WarframeWorldStateCommandVO(name + "功能已注册，但真实数据源尚未接入，当前不返回演示数据", data);
    }

    /**
     * 创建所有世界状态命令共用的标题、时间及快照状态字段。
     *
     * @param state 已经解析的当前世界状态。
     * @param title 标题。
     * @return 以本方法约定的业务键组织的数据映射。
     */
    public static Map<String, Object> base(WorldStateDTO state, String title) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("title", title);
        data.put("source", state.metadata().source());
        data.put("fetchedAt", format(state.metadata().fetchedAt()));
        data.put("providerTimestamp", format(state.metadata().providerTimestamp()));
        data.put("stale", state.stale());
        data.put("updatedAt", format(state.timestamp()));
        // 统一模板上下文，避免空数据或未接入命令缺少通用变量。
        data.put("items", List.of());
        data.put("itemCount", 0);
        data.put("available", true);
        return data;
    }

    /**
     * 将世界状态条目及计数组织为当前命令使用的展示载荷。
     *
     * @param state 已经解析的当前世界状态。
     * @param title 标题。
     * @param text 待处理的文本。
     * @param items 当前物品或成员列表。
     * @param itemsKey 物品键。
     * @param countKey 数量键。
     * @return 当前命令的标题、状态及展示条目。
     */
    private static WarframeWorldStateCommandVO output(WorldStateDTO state, String title, String text,
        List<Map<String, Object>> items, String itemsKey, String countKey) {
        Map<String, Object> data = base(state, title);
        data.put(itemsKey, items);
        data.put(countKey, items.size());
        if (!"itemCount".equals(countKey)) {
            data.put("itemCount", items.size());
        }
        data.put("available", CollUtil.isNotEmpty(items));
        if (CollUtil.isEmpty(items)) {
            text = "当前没有可用的 " + title + " 数据";
        }
        return new WarframeWorldStateCommandVO(text, data);
    }

    /**
     * 构造突击的命令展示字段。
     *
     * @param sortie 突击。
     * @return 以本方法约定的业务键组织的数据映射。
     */
    private static Map<String, Object> sortie(SortieDTO sortie) {
        return item("id", sortie.id(), "boss", sortie.boss(), "expiry", format(sortie.expiry()), "expiryInstant",
            sortie.expiry() == null ? "" : sortie.expiry().toString(), "remaining", remaining(sortie.expiry()),
            "variants", sortie.variants().stream().map(variant -> item("missionType", variant.missionType(), "modifier",
                variant.modifier(), "node", variant.node())).toList());
    }

    /**
     * 构造周期的命令展示字段。
     *
     * @param value 待校验或规范化的文本。
     * @param expiry 到期。
     * @return 以本方法约定的业务键组织的数据映射。
     */
    private static Map<String, Object> cycle(String value, Instant expiry) {
        return item("value", value, "expiry", format(expiry), "expiryInstant", expiry == null ? "" : expiry.toString(),
            "remaining", remaining(expiry));
    }

    /**
     * 构造物品的命令展示字段。
     *
     * @param values 待处理的值集合。
     * @return 以本方法约定的业务键组织的数据映射。
     */
    private static Map<String, Object> item(Object... values) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (int index = 0; index + 1 < values.length; index += 2) {
            if (ObjUtil.isNotNull(values[index])) {
                result.put(String.valueOf(values[index]), ObjUtil.isNull(values[index + 1]) ? "" : values[index + 1]);
            }
        }
        return result;
    }

    /**
     * 将过期时间转换为面向用户的剩余时长文本。
     *
     * @param expiry 到期。
     * @return 截止时间相对于当前时刻的剩余时长文本。
     */
    private static String remaining(Instant expiry) {
        if (ObjUtil.isNull(expiry)) {
            return "";
        }
        Duration duration = Duration.between(Instant.now(), expiry);
        if (duration.isNegative() || duration.isZero()) {
            return "已结束";
        }
        long seconds = Math.max(1, duration.toSeconds());
        if (seconds < SECONDS_PER_MINUTE) {
            return "%d秒".formatted(seconds);
        }
        if (seconds < SECONDS_PER_HOUR) {
            return "%d分%02d秒".formatted(seconds / SECONDS_PER_MINUTE, seconds % SECONDS_PER_MINUTE);
        }
        if (seconds >= SECONDS_PER_DAY) {
            return "%d天%02d小时%02d分".formatted(duration.toDays(), duration.toHoursPart(), duration.toMinutesPart());
        }
        return "%d小时%02d分%02d秒".formatted(duration.toHours(), duration.toMinutesPart(), duration.toSecondsPart());
    }

    /**
     * 优先返回有效文本，缺省时使用指定显示值。
     *
     * @param value 待校验或规范化的文本。
     * @param fallback 缺省。
     * @return 当前值的业务表示对应的文本。
     */
    private static String value(String value, String fallback) {
        return CharSequenceUtil.isBlank(value) ? fallback : value;
    }
}
