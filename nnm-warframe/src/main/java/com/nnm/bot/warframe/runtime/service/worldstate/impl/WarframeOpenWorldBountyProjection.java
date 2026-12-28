package com.nnm.bot.warframe.runtime.service.worldstate.impl;

import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.StrUtil;
import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeCommunityMappingScope;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeCommunityCatalogService;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.WarframeBountyDefinitionDetailsDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.worldstate.WarframeStateTranslationDetailsDTO;
import com.nnm.bot.warframe.persistent.official.pojo.vo.rewards.WarframeRewardPoolVO.EntryVO;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialLookupService;
import com.nnm.bot.warframe.persistent.official.service.rewards.WarframeBountyDefinitionService;
import com.nnm.bot.warframe.runtime.constant.WarframeBountyCycleConstants.Syndicate;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.SteelPathBonusVO;
import com.nnm.bot.warframe.persistent.official.service.rewards.WarframeRewardPoolService;
import com.nnm.bot.warframe.runtime.constant.WarframeBountyRewardPhase;
import com.nnm.bot.warframe.runtime.constant.WarframeIsolationVaultPhase;
import com.nnm.bot.warframe.runtime.constant.WarframeWorldStateResolutionStatus;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateCommandVO;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

import static com.nnm.bot.warframe.runtime.service.worldstate.impl.WarframeWorldStateProjectionFields.first;
import static com.nnm.bot.warframe.runtime.service.worldstate.impl.WarframeWorldStateProjectionFields.normalize;
import static com.nnm.bot.warframe.runtime.service.worldstate.impl.WarframeWorldStateProjectionFields.text;
import static com.nnm.bot.warframe.runtime.service.worldstate.impl.WarframeWorldStateProjectionFields.toStringKeys;

/** 用当轮赏金的协议身份关联静态定义、阶段候选和奖励池，保留三者各自的确定性。 */
@Component
final class WarframeOpenWorldBountyProjection {

    /** 完整目录和档位共同确定对照组，仅轮换字母可变。 */
    private static final Pattern ROTATION_POOL =
        Pattern.compile("^(/.+/[^/]+Table)[A-Z]Rewards$", Pattern.CASE_INSENSITIVE);

    /** 按完整任务路径批量取得已采纳的赏金和阶段定义。 */
    @Resource
    private WarframeBountyDefinitionService warframeBountyDefinitionService;

    /** 按当前轮换给出的完整奖池路径读取带分组的官方奖励。 */
    @Resource
    private WarframeRewardPoolService warframeRewardPoolService;

    /** 提供隔离库阶段名称、场所和核对过的完成奖池别名。 */
    @Resource
    private WarframeCommunityCatalogService warframeCommunityCatalogService;

    /** 按受管身份批量查官方名称，不依赖当前据点的轮换或 Wiki 可用性。 */
    @Resource
    private WarframeOfficialLookupService warframeOfficialLookupService;

    /**
     * 只在熔城命令构建投影时读取。固定物品必须唯一，赋能从候选集合随机抽取一个。 映射缺失或名称不全时保留原赏金，不把部分名单当成完整奖池。
     */
    SteelPathBonusVO fornaxSteelPathBonus() {
        WarframeCommunityMappingScope scope = WarframeCommunityMappingScope.BOUNTY_ARCANE;
        Map<WarframeCommunityMappingScope, Map<String, List<String>>> mappings =
            warframeCommunityCatalogService.mappingTargets();
        String fixed =
            WarframeCommunityMappingScope.BOUNTY_FIXED.target(mappings, Syndicate.FORNAX.code()).orElse(null);
        List<String> candidates =
            scope.targets(mappings).getOrDefault(scope.normalize(Syndicate.FORNAX.code()), List.of());
        if (fixed == null || candidates.isEmpty())
            return null;
        WarframeOfficialRecordReadDTO resource = warframeOfficialLookupService
            .records(WarframeOfficialDataDomain.RESOURCES, List.of(fixed)).get(normalize(fixed));
        String item = resource == null ? null : first(resource.localizedName(), resource.officialName());
        if (item == null)
            return null;
        Map<String, WarframeOfficialRecordReadDTO> records =
            warframeOfficialLookupService.records(WarframeOfficialDataDomain.ARCANE, candidates);
        List<String> names = new ArrayList<>();
        for (String candidate : candidates) {
            WarframeOfficialRecordReadDTO arcane = records.get(normalize(candidate));
            String name = arcane == null ? null : first(arcane.localizedName(), arcane.officialName());
            if (name == null)
                return null;
            names.add(name);
        }
        return new SteelPathBonusVO(item, 1, 1, List.copyOf(names));
    }

    /**
     * 判断投影是否包含赏金行，供调用方决定是否查询静态资料。
     *
     * @param warframeWorldStateCommand 当前命令的投影。
     * @return 含有实际赏金行时为真。
     */
    static boolean hasJobs(WarframeWorldStateCommandVO warframeWorldStateCommand) {
        return rows(warframeWorldStateCommand.data().get("items")).stream()
            .anyMatch(region -> !rows(region.get("jobs")).isEmpty());
    }

    /**
     * 按本批动态任务和奖励池引用补全展示；静态候选及不能归属到阶段的分组独立保留。
     *
     * @param outputs 当前快照的展示投影。
     * @param translations 调用方已经批量查到的状态解释。
     * @return 保持输入顺序的展示结果，无赏金时保留原投影。
     */
    List<WarframeWorldStateCommandVO> enrich(List<WarframeWorldStateCommandVO> outputs,
        List<WarframeStateTranslationDetailsDTO> translations) {
        List<Map<String, Object>> jobs = outputs.stream().flatMap(output -> rows(output.data().get("items")).stream())
            .flatMap(region -> rows(region.get("jobs")).stream()).toList();
        List<String> jobKeys =
            jobs.stream().map(job -> text(job.get("jobType"))).filter(StrUtil::isNotBlank).distinct().toList();
        Map<String, List<String>> rotations = comparisonPools(jobs);
        List<String> poolKeys = jobs.stream().flatMap(job -> poolReferences(job).stream())
            .flatMap(key -> rotations.getOrDefault(normalize(key), List.of(key)).stream()).distinct().toList();
        LinkedHashMap<String, WarframeBountyDefinitionDetailsDTO> definitions =
            new LinkedHashMap<>(warframeBountyDefinitionService.findAll(jobKeys));
        List<String> stageKeys = definitions.values().stream().flatMap(definition -> definition.stages().stream())
            .map(WarframeBountyDefinitionDetailsDTO.StageOptionDTO::jobReference)
            .filter(key -> !definitions.containsKey(key)).distinct().toList();
        if (!stageKeys.isEmpty())
            definitions.putAll(warframeBountyDefinitionService.findAll(stageKeys));
        Map<String, List<EntryVO>> pools = warframeRewardPoolService.findAll(poolKeys).stream()
            .collect(Collectors.groupingBy(entry -> normalize(entry.poolKey())));
        Map<String, WarframeStateTranslationDetailsDTO> rules = new LinkedHashMap<>();
        translations.forEach(rule -> rules.putIfAbsent(normalize(rule.uniqueName()), rule));
        Map<WarframeCommunityMappingScope,
            Map<String, List<String>>> vaults = jobs.stream().anyMatch(job -> Boolean.TRUE.equals(job.get("isVault")))
                ? warframeCommunityCatalogService.mappingTargets()
                : Map.<WarframeCommunityMappingScope, Map<String, List<String>>>of();
        return outputs.stream().map(output -> {
            if (!hasJobs(output))
                return output;
            Map<String, Object> display = toStringKeys(output.data());
            display.put("items", rows(display.get("items")).stream().map(region -> {
                Map<String, Object> copy = toStringKeys(region);
                if (region.containsKey("jobs"))
                    copy.put("jobs", rows(region.get("jobs")).stream()
                        .map(job -> projectJob(job, definitions, rules, pools, rotations, vaults)).toList());
                return copy;
            }).toList());
            return new WarframeWorldStateCommandVO(output.text(), display, output.unresolvedReferences());
        }).toList();
    }

    /**
     * 按当前快照引用装配任务及奖励，其他轮次只参与固定物品判定。
     *
     * @param input 输入
     * @param definitions 定义
     * @param rules 规则集合
     * @param pools 本批涉及的官方奖池明细。
     * @param rotations 当前池对应的同档轮次。
     * @param vaults 隔离库的受管阶段与奖励映射。
     * @return 按键组织的对象映射
     */
    private static Map<String, Object> projectJob(Map<?, ?> input,
        Map<String, WarframeBountyDefinitionDetailsDTO> definitions,
        Map<String, WarframeStateTranslationDetailsDTO> rules, Map<String, List<EntryVO>> pools,
        Map<String, List<String>> rotations, Map<WarframeCommunityMappingScope, Map<String, List<String>>> vaults) {
        Map<String, Object> job = toStringKeys(input);
        String jobKey = text(job.remove("jobType"));
        WarframeBountyDefinitionDetailsDTO definition = jobKey == null ? null : definitions.get(jobKey);
        if (jobKey != null) {
            job.putIfAbsent("typeKey", jobKey);
            putDefinition(job, jobKey, definition, rules.get(normalize(jobKey)));
        }
        List<String> poolKeys = poolReferences(job);
        List<String> missingPools = poolKeys.stream().filter(key -> !pools.containsKey(normalize(key))).toList();
        List<Map<String, Object>> directRewards = rows(job.get("rewards"));
        List<Map<String, Object>> groups = rewardGroups(poolKeys, pools);
        List<Map<String, Object>> rewards = directRewards.isEmpty()
            ? groups.stream().flatMap(group -> rows(group.get("rewards")).stream()).toList() : directRewards;
        job.put("rewards", rewards);
        if (!missingPools.isEmpty() && directRewards.isEmpty())
            job.put("rewardNotice", "未找到对应掉落资料：" + String.join("、", missingPools));
        Map<Integer, List<Map<String, Object>>> buckets = new LinkedHashMap<>();
        // 仅有一个确切的入库奖池时，分组序号才可用于分配阶段。
        if (poolKeys.size() == 1 && directRewards.isEmpty()) {
            for (Map<String, Object> group : groups)
                buckets.put((Integer)group.get("group") - 1, rows(group.get("rewards")));
        }
        String poolKey = poolKeys.size() == 1 ? poolKeys.getFirst() : null;
        boolean vault = Boolean.TRUE.equals(job.get("isVault"));
        if (vault)
            projectVault(job, poolKey, buckets, vaults);
        if (poolKey != null && directRewards.isEmpty())
            markFixedRewards(job, rotations.getOrDefault(normalize(poolKey), List.of()), pools, vaults);
        if (vault)
            return job;
        if (poolKeys.isEmpty() && directRewards.isEmpty())
            job.putIfAbsent("rewardNotice", "上游未提供本轮掉落资料");
        WarframeBountyRewardPhase.rotation(poolKey).ifPresent(rotation -> job.put("rewardRotation", rotation));
        List<?> standing = list(job.get("standingStages"));
        boolean phaseRewards = !Boolean.TRUE.equals(job.get("endless"))
            && WarframeBountyRewardPhase.supports(poolKey, standing.size(), buckets.keySet());
        if (!phaseRewards && !rewards.isEmpty())
            job.put("unassignedRewardGroups",
                directRewards.isEmpty() ? groups : List.of(Map.of("group", 1, "rewards", directRewards)));
        List<Map<String, Object>> staticStages = staticStages(definition, definitions, rules);
        // 动态阶段数与静态定义不一致时保留全部定义，包括末尾目标，避免用静态下标冒充当轮阶段。
        boolean aligned = !standing.isEmpty() && staticStages.size() == standing.size()
            && staticStages.getLast().get("stage").equals(standing.size());
        if (!aligned && !staticStages.isEmpty())
            job.put("staticMissionStages", staticStages);
        List<Map<String, Object>> stages = new ArrayList<>(standing.size());
        for (int index = 0; index < standing.size(); index++) {
            Map<String, Object> stage = aligned ? staticStages.get(index) : new LinkedHashMap<>();
            stage.put("stage", index + 1);
            if (standing.get(index) instanceof Integer amount)
                stage.put("standing", amount);
            if (phaseRewards) {
                stage.put("rewards", buckets.get(WarframeBountyRewardPhase.bucketFor(index, standing.size())));
                if (index == standing.size() - 1)
                    stage.put("finalStage", true);
            }
            stages.add(stage);
        }
        if (!stages.isEmpty())
            job.put("stages", stages);
        return job;
    }

    /** 按本批单池引用匹配官方目录中的同档轮次。直接奖励和并列引用没有单一轮换身份。 */
    private Map<String, List<String>> comparisonPools(List<Map<String, Object>> jobs) {
        Set<String> active = new LinkedHashSet<>();
        Map<String, List<String>> families = new LinkedHashMap<>();
        for (Map<String, Object> job : jobs) {
            List<String> keys = poolReferences(job);
            if (keys.size() != 1 || !list(job.get("rewards")).isEmpty())
                continue;
            String key = normalize(keys.getFirst());
            Matcher match = ROTATION_POOL.matcher(key);
            if (match.matches()) {
                active.add(key);
                families.computeIfAbsent(match.group(1), ignored -> new ArrayList<>());
            }
        }
        if (active.isEmpty())
            return Map.of();
        for (String key : warframeRewardPoolService.availablePoolKeys()) {
            Matcher match = ROTATION_POOL.matcher(normalize(key));
            List<String> family = match.matches() ? families.get(match.group(1)) : null;
            if (family != null)
                family.add(key);
        }
        Map<String, List<String>> comparisons = new LinkedHashMap<>();
        for (List<String> family : families.values()) {
            if (family.size() < 2)
                continue;
            family.sort(String.CASE_INSENSITIVE_ORDER);
            for (String key : family) {
                if (active.contains(normalize(key)))
                    comparisons.put(normalize(key), family);
            }
        }
        return comparisons;
    }

    /**
     * 核对同档各轮的物品交集。标记卡片和管理页可省略的项，原始阶段和奖励明细仍可核查。 隔离库各轮分别使用已核实的完成分组，缺池、缺组或身份不完整时保留全表。
     */
    private static void markFixedRewards(Map<String, Object> job, List<String> rotations,
        Map<String, List<EntryVO>> pools, Map<WarframeCommunityMappingScope, Map<String, List<String>>> vaults) {
        if (rotations.size() < 2)
            return;
        boolean vault = Boolean.TRUE.equals(job.get("isVault"));
        Set<Integer> stages = pools.getOrDefault(normalize(rotations.getFirst()), List.of()).stream()
            .map(EntryVO::stage).collect(Collectors.toSet());
        Set<String> shared = new LinkedHashSet<>();
        Set<String> all = new LinkedHashSet<>();
        for (String key : rotations) {
            List<EntryVO> entries = pools.getOrDefault(normalize(key), List.of());
            if (entries.isEmpty() || !stages.equals(entries.stream().map(EntryVO::stage).collect(Collectors.toSet())))
                return;
            Integer completion = vault ? completionBucket(key, vaults) : null;
            if (vault && completion == null)
                return;
            Set<String> items = entries.stream().filter(entry -> !vault || completion.equals(entry.stage()))
                .map(EntryVO::itemKey).collect(Collectors.toSet());
            if (items.isEmpty() || items.stream().anyMatch(StrUtil::isBlank))
                return;
            if (all.isEmpty())
                shared.addAll(items);
            else
                shared.retainAll(items);
            all.addAll(items);
        }
        if (all.equals(shared))
            return;
        job.put("rotationOnly", true);
        List<Map<String, Object>> rewards = rows(job.get("rewards"));
        for (Map<String, Object> reward : rewards) {
            if (shared.contains(reward.get("itemKey")))
                reward.put("fixedAcrossRotations", true);
        }
        job.put("rewards", rewards);
    }

    /** 读取受管映射中的普通隔离库完成分组下标。 */
    private static Integer completionBucket(String key,
        Map<WarframeCommunityMappingScope, Map<String, List<String>>> vaults) {
        return WarframeCommunityMappingScope.ISOLATION_VAULT_REWARD.target(vaults, key).filter(NumberUtil::isInteger)
            .map(Integer::valueOf).orElse(null);
    }

    /**
     * 返回符合当前条件的奖励群组集合。
     *
     * @param poolKeys 池键集合
     * @param pools {@code pools}
     * @return 匹配到的映射表列表
     */
    private static List<Map<String, Object>> rewardGroups(List<String> poolKeys, Map<String, List<EntryVO>> pools) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (String key : poolKeys) {
            TreeMap<Integer, List<Map<String, Object>>> buckets =
                pools.getOrDefault(normalize(key), List.of()).stream().collect(Collectors.groupingBy(EntryVO::stage,
                    TreeMap::new, Collectors.mapping(WarframeOpenWorldBountyProjection::reward, Collectors.toList())));
            buckets.forEach(
                (group, entries) -> result.add(Map.of("group", group + 1, "poolKey", key, "rewards", entries)));
        }
        return result;
    }

    /**
     * 返回奖励。
     *
     * @param entryVO 条目
     * @return 按键组织的对象映射
     */
    private static Map<String, Object> reward(EntryVO entryVO) {
        Map<String, Object> reward = new LinkedHashMap<>();
        reward.put("itemKey", entryVO.itemKey());
        reward.put("displayName", entryVO.itemName());
        reward.put("count", entryVO.count());
        reward.put("probability", entryVO.probability());
        reward.put("rarity", entryVO.rarity());
        reward.put("imageUrl", entryVO.imageUrl());
        return reward;
    }

    /**
     * 写入定义。
     *
     * @param job 作业
     * @param key 用于检索或存储的键
     * @param definition 定义
     * @param rule 规则
     */
    private static void putDefinition(Map<String, Object> job, String key,
        WarframeBountyDefinitionDetailsDTO definition, WarframeStateTranslationDetailsDTO rule) {
        String type = text(job.get("type"));
        String name = first(rule == null ? null : rule.displayName(), definition == null ? null : definition.nameKey());
        String description =
            first(rule == null ? null : rule.description(), definition == null ? null : definition.descriptionKey());
        if (name != null && (type == null || key.equalsIgnoreCase(type)))
            job.put("type", name);
        WarframeWorldStateProjectionFields.putIfAbsent(job, "description", description);
    }

    /**
     * 返回符合当前条件的{@code staticStages}集合。
     *
     * @param definition 定义
     * @param definitions 定义
     * @param rules 规则集合
     * @return 匹配到的映射表列表
     */
    private static List<Map<String, Object>> staticStages(WarframeBountyDefinitionDetailsDTO definition,
        Map<String, WarframeBountyDefinitionDetailsDTO> definitions,
        Map<String, WarframeStateTranslationDetailsDTO> rules) {
        if (definition == null)
            return List.of();
        Map<Integer, LinkedHashSet<String>> candidates = new TreeMap<>();
        definition.stages().forEach(option -> candidates.computeIfAbsent(option.stage(), key -> new LinkedHashSet<>())
            .add(option.jobReference()));
        return candidates.entrySet().stream().<Map<String, Object>>map(entry -> {
            LinkedHashMap<String, Object> stage = new LinkedHashMap<String, Object>();
            stage.put("stage", entry.getKey() + 1);
            stage.put("missions", entry.getValue().stream().map(key -> {
                Map<String, Object> mission = new LinkedHashMap<>();
                WarframeBountyDefinitionDetailsDTO candidate = definitions.get(key);
                WarframeStateTranslationDetailsDTO rule = rules.get(normalize(key));
                mission.put("missionKey", key);
                mission.put("mission", first(rule == null ? null : rule.displayName(),
                    candidate == null ? null : candidate.nameKey(), key));
                WarframeWorldStateProjectionFields.putIfAbsent(mission, "description", first(
                    rule == null ? null : rule.description(), candidate == null ? null : candidate.descriptionKey()));
                return mission;
            }).toList());
            return stage;
        }).toList();
    }

    /**
     * 投影隔离库。
     *
     * @param job 作业
     * @param poolKey 池键
     * @param buckets {@code buckets}
     * @param vaults {@code vaults}
     */
    private static void projectVault(Map<String, Object> job, String poolKey,
        Map<Integer, List<Map<String, Object>>> buckets,
        Map<WarframeCommunityMappingScope, Map<String, List<String>>> vaults) {
        String location = text(job.get("locationTag"));
        List<String> names = WarframeCommunityMappingScope.BOUNTY_STAGE.targets(vaults)
            .getOrDefault(WarframeNameNormalizer.phrase(location), List.of());
        if (names.size() == 1) {
            String name = names.getFirst();
            job.put("type", name);
            job.put("typeKey", location);
            job.put("typeResolutionStatus", WarframeWorldStateResolutionStatus.DIRECT.code());
            job.put("locationTag", name);
            job.put("locationTagKey", location);
            job.put("locationTagResolutionStatus", WarframeWorldStateResolutionStatus.DIRECT.code());
        }
        List<Map<String, Object>> completion = buckets.getOrDefault(completionBucket(poolKey, vaults), List.of());
        // 命令与可视化共用已核实的完成奖池；xpAmounts 和协议原数组保留在原始快照。
        job.put("rewards", completion);
        job.remove("standingStages");
        if (completion.isEmpty())
            job.putIfAbsent("rewardNotice", "本轮隔离库完成奖励尚未核实");
        List<Map<String, Object>> stages = new ArrayList<>();
        for (WarframeIsolationVaultPhase phase : WarframeIsolationVaultPhase.values()) {
            List<String> labels = WarframeCommunityMappingScope.ISOLATION_VAULT_PHASE.targets(vaults)
                .getOrDefault(WarframeNameNormalizer.phrase(phase.name()), List.of());
            if (labels.size() != 1)
                continue;
            Map<String, Object> stage = new LinkedHashMap<>();
            stage.put("stage", phase.ordinal() + 1);
            stage.put("stageLabel", labels.getFirst());
            if (phase == WarframeIsolationVaultPhase.GUARDIANS && !completion.isEmpty())
                stage.put("rewards", completion);
            stages.add(stage);
        }
        job.put("stages", stages);
    }

    /**
     * 返回符合当前条件的池{@code References}集合。
     *
     * @param job 作业
     * @return 匹配到的字符串列表
     */
    private static List<String> poolReferences(Map<?, ?> job) {
        Map<String, String> unique = new LinkedHashMap<>();
        for (Object value : list(job.get("rewardPoolReferences"))) {
            String key = StrUtil.trim(text(value));
            if (StrUtil.isNotBlank(key))
                unique.putIfAbsent(normalize(key), key);
        }
        return List.copyOf(unique.values());
    }

    /**
     * listWarframe开启世界赏金投影。
     *
     * @param value 本次操作接收的值
     * @return 此次操作收集的结果
     */
    private static List<?> list(Object value) {
        return value instanceof List<?> list ? list : List.of();
    }

    /**
     * 返回符合当前条件的数据行集合。
     *
     * @param value 本次操作接收的值
     * @return 匹配到的映射表列表
     */
    private static List<Map<String, Object>> rows(Object value) {
        return list(value).stream().filter(Map.class::isInstance).map(row -> toStringKeys((Map<?, ?>)row)).toList();
    }

    /** 隔离库关联使用的一次性受管资料。 */
}
