package com.nnm.bot.warframe.runtime.service.worldstate.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import com.nnm.bot.common.http.ExternalHttpException;
import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeCommunityMappingScope;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeCommunityCatalogService;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.WarframeBountyDefinitionDetailsDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.worldstate.WarframeBountySnapshotDTO.BountyPoolDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.worldstate.WarframeBountySnapshotDTO.ReferenceDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.worldstate.WarframeBountySnapshotDTO;
import com.nnm.bot.warframe.persistent.official.pojo.query.worldstate.WarframeBountyReferenceQuery;
import com.nnm.bot.warframe.persistent.official.service.rewards.WarframeBountyDefinitionService;
import com.nnm.bot.warframe.persistent.official.service.worldstate.WarframeBountyReferenceService;
import com.nnm.bot.warframe.runtime.client.worldstate.WarframeBountyCycleClient;
import com.nnm.bot.warframe.runtime.client.worldstate.WarframeFornaxWikiSource;
import com.nnm.bot.warframe.runtime.config.jackson.WarframeInputBinding;
import com.nnm.bot.warframe.runtime.config.worldstate.WarframeBountyCycleProperties;
import com.nnm.bot.warframe.runtime.constant.WarframeBountyCycleConstants.Syndicate;
import com.nnm.bot.warframe.runtime.constant.WarframeBountySupplementStatus;
import com.nnm.bot.warframe.runtime.constant.WarframeOpenWorldSyndicate;
import com.nnm.bot.warframe.runtime.constant.WarframeWorldStateResolutionStatus;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.BountyCampDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.BountyCycleJobDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.BountyDifficultyDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.BountySiteDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.BountySiteJobDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.BountyStaticPoolDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.SyndicateMissionDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO;
import com.nnm.bot.warframe.runtime.pojo.query.worldstate.WarframeFornaxRoundQuery;
import com.nnm.bot.warframe.runtime.rawdata.bounty.FornaxWorldStatePageRawData.Group;
import com.nnm.bot.warframe.runtime.rawdata.bounty.FornaxWorldStatePageRawData.Job;
import com.nnm.bot.warframe.runtime.rawdata.bounty.BountyCycleRawData.JobRawData;
import com.nnm.bot.warframe.runtime.rawdata.bounty.BountyCycleRawData;
import com.nnm.bot.warframe.runtime.rawdata.bounty.CetusCampBountiesRawData;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeBountyCycleService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** 用按轮次核对的社区任务和已采纳静态资料补充官方赏金。 */
@Slf4j
@Service
public class WarframeBountyCycleServiceImpl implements WarframeBountyCycleService {
    private static final WarframeBountySnapshotDTO EMPTY_REFERENCES =
        new WarframeBountySnapshotDTO(Map.of(), Map.of(), Map.of());
    private static final String ALLY_PLACEHOLDER = "|ALLY|";
    private static final String HEX_BOUNTY_DESCRIPTION_PREFIX = "的赏金任务";
    private static final String BOUNTY_POOL_KEY_PREFIX = "rewardPools/";
    private static final Pattern FORNAX_POOL_SITE =
        Pattern.compile("^Level\\s+\\d+\\s*-\\s*\\d+\\s+Tau Fornax ([A-Za-z]+) Bounty$");
    private static final String FORNAX_SITE_TAG_PREFIX = "TauFornax";
    private static final Set<String> FORNAX_SITE_TAGS =
        Set.of("TauFornaxDocks", "TauFornaxJunkyard", "TauFornaxCasino");
    // 熔城三个据点共享四档难度，按 Wiki 返回顺序匹配，同一档的两种难度共用条件。
    private static final List<BountyDifficultyDTO> FORNAX_NORMAL =
        List.of(new BountyDifficultyDTO(70, 75, 1000), new BountyDifficultyDTO(80, 85, 2000),
            new BountyDifficultyDTO(90, 95, 3000), new BountyDifficultyDTO(100, 105, 4000));
    private static final List<BountyDifficultyDTO> FORNAX_STEEL_PATH =
        List.of(new BountyDifficultyDTO(170, 175, 1500), new BountyDifficultyDTO(180, 185, 3000),
            new BountyDifficultyDTO(190, 195, 4500), new BountyDifficultyDTO(200, 205, 6000));
    private static final String STEEL_PATH_DIFFICULTY = "steel-path";
    /** 只缓存当轮校验成功的外部任务，保留每次刷新重新关联本地资料的能力。 */
    private final Map<BountyRound, BountyCycleRawData> oracleRounds = new LinkedHashMap<>();
    /** 只串行保护同一来源的轮换状态，上一轮超时退出不阻塞其他来源。 */
    private final Object campLock = new Object();
    private BountyRound campRound;
    private final Map<String, List<String>> campTasks = new LinkedHashMap<>();

    /** 官方集团、起止时间及种子共同标识一轮。 */
    private record BountyRound(String syndicate, Instant activation, Instant expiry, Long seed) {
        /** 从官方任务提取身份，不将整份世界状态留在缓存里。 */
        static BountyRound of(SyndicateMissionDTO mission) {
            return new BountyRound(mission.syndicate(), mission.activation(), mission.expiry(), mission.seed());
        }
    }

    /** 与主轮询使用同一时钟校验轮次。 */
    @Resource
    private Clock warframeClock;
    /** 拉取官方世界状态缺少节点和挑战的赏金轮换补充。 */
    @Resource
    private WarframeBountyCycleClient warframeBountyCycleClient;
    /** 按官方轮次读取熔城路线和参考条件。 */
    @Resource
    private WarframeFornaxWikiSource warframeFornaxWikiSource;
    /** 派生专用严格绑定器，防止上游轮次字段被隐式转换。 */
    @Resource
    private ObjectMapper objectMapper;
    /** 决定是否启用补充数据源。 */
    @Resource
    private WarframeBountyCycleProperties warframeBountyCycleProperties;
    /** 批量匹配结构化任务引用所需的静态节点、挑战和奖池。 */
    @Resource
    private WarframeBountyReferenceService warframeBountyReferenceService;
    /** 按外部友军完整路径读取人工核验的限定词条。 */
    @Resource
    private WarframeCommunityCatalogService warframeCommunityCatalogService;

    /** 仅影响补充赏金协议；禁止字符串、浮点数被静默转换成时间戳。 */
    private ObjectReader inputReader;
    private ObjectReader campReader;

    /** 已采纳的赏金定义，提供上游任务路径对应的语言键。 */
    @Resource
    private WarframeBountyDefinitionService warframeBountyDefinitionService;

    private static final List<String> CETUS_CAMPS = List.of("TentA", "TentB", "TentC");
    private static final Pattern CETUS_JOB_PATH = Pattern.compile("/Lotus/Types/Gameplay/Eidolon/Jobs/[A-Za-z0-9_]+");

    /** 启动时创建严格绑定器，避免每次刷新复制 Jackson 配置。 */
    @PostConstruct
    void initialize() {
        ObjectMapper strictMapper = WarframeInputBinding.strictMapper(objectMapper);
        inputReader = strictMapper.readerFor(BountyCycleRawData.class);
        campReader = strictMapper.readerFor(CetusCampBountiesRawData.class);
    }

    /**
     * 为支持的集团补全静态奖池，并仅合并与官方过期毫秒完全一致的补充赏金。
     *
     * @param state 已经解析的当前世界状态。
     * @return 保留官方字段，并在来源可用时附加任务明细或静态候选奖池的世界状态。
     */
    @Override
    public synchronized WorldStateDTO enrichOracleSyndicates(WorldStateDTO state) {
        Instant now = warframeClock.instant();
        oracleRounds.keySet().removeIf(round -> !round.expiry().isAfter(now));
        if (state.syndicateMissions().stream()
            .noneMatch(mission -> Syndicate.supportsOracleJobs(mission.syndicate()))) {
            return state;
        }
        BountyCycleRawData cycle = null;
        WarframeBountySupplementStatus status = warframeBountyCycleProperties.isEnabled()
            ? WarframeBountySupplementStatus.UNAVAILABLE : WarframeBountySupplementStatus.DISABLED;
        List<SyndicateMissionDTO> pending = state.syndicateMissions().stream()
            .filter(mission -> Syndicate.supportsOracleJobs(mission.syndicate()) && CollUtil.isEmpty(mission.jobs()))
            .filter(mission -> mission.expiry() != null && mission.expiry().isAfter(now)
                && (mission.activation() == null || !mission.activation().isAfter(now)))
            .toList();
        // 官方修订种子或起止时间时，立即淘汰该集团原先的记录。
        for (SyndicateMissionDTO mission : pending) {
            BountyRound current = BountyRound.of(mission);
            oracleRounds.keySet().removeIf(key -> key.syndicate().equals(current.syndicate()) && !key.equals(current));
        }
        // 三个集团共用一次请求。只要仍有缺项，就在本次世界状态刷新中补查一次。
        if (warframeBountyCycleProperties.isEnabled()
            && pending.stream().anyMatch(mission -> !oracleRounds.containsKey(BountyRound.of(mission)))) {
            try {
                cycle = inputReader.readValue(warframeBountyCycleClient.fetch());
                if (cycle == null || cycle.getExpiry() == null || cycle.getBounties() == null) {
                    cycle = null;
                    status = WarframeBountySupplementStatus.INVALID_RESPONSE;
                }
            } catch (IOException exception) {
                status = WarframeBountySupplementStatus.INVALID_RESPONSE;
                log.warn("赏金补充数据与类型化输入合同不符", exception);
            } catch (ExternalHttpException exception) {
                log.warn("Bounty cycle source unavailable; retaining official missions (status={})",
                    exception.getStatusCode(), exception);
            } catch (RuntimeException exception) {
                // 补充源失败不能导致 PHP 轮询失败，也不能沿用上一轮社区任务冒充本轮。
                log.warn("Bounty cycle source unavailable; keeping official fields and static reward pools", exception);
            }
        }
        Map<BountyRound, BountyCycleRawData> cycles = new LinkedHashMap<>();
        if (warframeBountyCycleProperties.isEnabled()) {
            for (SyndicateMissionDTO mission : pending) {
                BountyRound round = BountyRound.of(mission);
                if (!round.expiry().isAfter(warframeClock.instant()))
                    continue;
                if (matchesRound(mission, cycle)) {
                    List<JobRawData> rows = rowsFor(mission.syndicate(), cycle);
                    if (CollUtil.isNotEmpty(rows) && rows.stream().allMatch(WarframeBountyCycleServiceImpl::validJob))
                        oracleRounds.putIfAbsent(round, cycle);
                }
                // 本次无效响应只供状态诊断，不写入跨刷新缓存。
                cycles.put(round, oracleRounds.getOrDefault(round, cycle));
            }
        }
        Map<WarframeCommunityMappingScope, Map<String, List<String>>> mappings = readBountyMappings();
        WarframeBountyReferenceQuery query = referencesFor(state.syndicateMissions(), cycles, mappings);
        WarframeBountySnapshotDTO index = lookupStatic(query);
        Map<String, List<String>> allyNames =
            CollUtil.isEmpty(query.nodes()) ? Map.of() : WarframeCommunityMappingScope.BOUNTY_ALLY.targets(mappings);
        List<SyndicateMissionDTO> missions = new ArrayList<>();
        for (SyndicateMissionDTO mission : state.syndicateMissions()) {
            missions.add(Syndicate.supportsOracleJobs(mission.syndicate())
                ? merge(mission, cycles.get(BountyRound.of(mission)), status, index, allyNames, mappings) : mission);
        }
        return state.withSyndicateMissions(missions);
    }

    /** @param sourceName 官方掉落表标题；@return 标题明确标出的熔城据点代码，格式不匹配时为空。 */
    private static String fornaxSite(String sourceName) {
        if (sourceName == null)
            return null;
        Matcher match = FORNAX_POOL_SITE.matcher(sourceName.strip());
        return match.matches() ? match.group(1) : null;
    }

    /**
     * 以官方奖池的普通等级区间关联经审核的钢铁配置，避免掉落表顺序变更导致误配。
     *
     * @param pool 已采纳的候选奖池
     * @param sites 已解析的据点名称
     * @param syndicate 当前集团代码
     * @param mappings 受管赏金资料映射
     * @return 对应的快照条目
     */
    private static BountyStaticPoolDTO pool(BountyPoolDTO pool, Map<String, String> sites, String syndicate,
        Map<WarframeCommunityMappingScope, Map<String, List<String>>> mappings) {
        String site = Syndicate.FORNAX.matches(syndicate) ? fornaxSite(pool.sourceName()) : null;
        BountyDifficultyDTO steelPath = pool.minLevel() != null && pool.maxLevel() != null ? difficulty(mappings,
            syndicate + "/" + pool.minLevel() + "-" + pool.maxLevel() + "/" + STEEL_PATH_DIFFICULTY) : null;
        return new BountyStaticPoolDTO(pool.id(), pool.name(), site == null ? null : FORNAX_SITE_TAG_PREFIX + site,
            site == null ? null : sites.getOrDefault(site, site), pool.minLevel(), pool.maxLevel(), steelPath,
            pool.rewards());
    }

    /**
     * 同轮营地信息只附加到当前希图斯，任何补充失败均沿用官方赏金。
     *
     * @param state 当前官方世界状态
     * @return 本轮希图斯附加已核实任务名的快照
     */
    @Override
    public WorldStateDTO enrichCetusCamps(WorldStateDTO state) {
        synchronized (campLock) {
            return enrichCurrentCetusRound(state);
        }
    }

    /** 在营地锁内校验种子、补缺并只替换当前希图斯分区。 */
    private WorldStateDTO enrichCurrentCetusRound(WorldStateDTO state) {
        if (!warframeBountyCycleProperties.isEnabled())
            return state;
        Instant now = warframeClock.instant();
        if (campRound != null && !campRound.expiry().isAfter(now)) {
            campTasks.clear();
            campRound = null;
        }
        List<SyndicateMissionDTO> currentCetus = state.syndicateMissions().stream()
            .filter(mission -> WarframeOpenWorldSyndicate.CETUS.code().equals(mission.syndicate()))
            .filter(mission -> mission.activation() != null && !mission.activation().isAfter(now)
                && mission.expiry() != null && mission.expiry().isAfter(now))
            .toList();
        if (currentCetus.size() != 1)
            return state;
        SyndicateMissionDTO selected = currentCetus.getFirst();
        BountyRound round = BountyRound.of(selected);
        if (!round.equals(campRound)) {
            campTasks.clear();
            campRound = round;
        }
        if (campTasks.size() < CETUS_CAMPS.size()) {
            try {
                CetusCampBountiesRawData source = campReader.readValue(warframeBountyCycleClient.fetchCampBounties());
                if (source != null && source.expiry() != null && source.expiry() == selected.expiry().toEpochMilli()
                    && source.camps() != null) {
                    for (String camp : CETUS_CAMPS) {
                        List<String> paths = source.camps().get(camp);
                        if (CollUtil.isNotEmpty(paths)
                            && paths.stream().allMatch(path -> path != null && CETUS_JOB_PATH.matcher(path).matches()))
                            campTasks.putIfAbsent(camp, List.copyOf(paths));
                    }
                }
            } catch (IOException | RuntimeException unavailable) {
                log.warn("希图斯营地补充失败，保留同轮已取得的帐篷任务", unavailable);
            }
        }
        if (!round.expiry().isAfter(warframeClock.instant()))
            return state;
        try {
            List<String> keys = CETUS_CAMPS.stream().flatMap(camp -> campTasks.getOrDefault(camp, List.of()).stream())
                .distinct().toList();
            if (keys.isEmpty())
                return state;
            Map<String, WarframeBountyDefinitionDetailsDTO> definitions = warframeBountyDefinitionService.findAll(keys);
            Map<String, String> translations = warframeBountyReferenceService.language(definitions.values().stream()
                .map(WarframeBountyDefinitionDetailsDTO::nameKey).filter(StrUtil::isNotBlank).distinct().toList());
            List<BountyCampDTO> camps = CETUS_CAMPS.stream()
                .map(camp -> new BountyCampDTO("小帐篷 " + camp.charAt(camp.length() - 1),
                    campTasks.getOrDefault(camp, List.of()).stream().map(definitions::get).filter(Objects::nonNull)
                        .map(WarframeBountyDefinitionDetailsDTO::nameKey).filter(StrUtil::isNotBlank)
                        .map(key -> translations.getOrDefault(key.toLowerCase(Locale.ROOT), key))
                        .filter(WarframeNameNormalizer::isReadableDisplayName).toList()))
                .filter(camp -> !camp.missions().isEmpty()).toList();
            if (camps.isEmpty())
                return state;
            return state.withSyndicateMissions(state.syndicateMissions().stream().map(mission -> mission == selected
                ? new SyndicateMissionDTO(selected.id(), selected.syndicate(), selected.node(), selected.activation(),
                    selected.expiry(), selected.seed(), selected.jobs(), selected.nodes(), selected.supplementalJobs(),
                    selected.staticRewardPools(), selected.supplementStatus(), camps, selected.siteBounties())
                : mission).toList());
        } catch (RuntimeException unavailable) {
            log.warn("希图斯营地资料无法解析，保留官方赏金", unavailable);
            return state;
        }
    }

    /**
     * 读取赏金映射集合。
     *
     * @return 按键组织的列表映射
     */
    private Map<WarframeCommunityMappingScope, Map<String, List<String>>> readBountyMappings() {
        try {
            return warframeCommunityCatalogService.mappingTargets();
        } catch (RuntimeException exception) {
            log.warn("Bounty mappings unavailable; retaining official missions and original ally references",
                exception);
            return Map.of();
        }
    }

    /**
     * 查找{@code Static}。
     *
     * @param warframeBountyReferenceQuery 查询
     * @return 快照
     */
    private WarframeBountySnapshotDTO lookupStatic(WarframeBountyReferenceQuery warframeBountyReferenceQuery) {
        try {
            return warframeBountyReferenceService.current(warframeBountyReferenceQuery);
        } catch (RuntimeException exception) {
            log.warn("Bounty static references unavailable; retaining raw bounty-cycle jobs", exception);
            return EMPTY_REFERENCES;
        }
    }

    /**
     * 只把通过毫秒级轮次校验的动态节点/挑战和明确配置的候选奖池交给数据库查询。
     *
     * @param missions 官方集团任务。
     * @param cycles 按官方轮次选取的外部增量。
     * @param mappings 社区候选奖池对应关系。
     * @return 同批查询需要的精确业务键。
     */
    private static WarframeBountyReferenceQuery referencesFor(List<SyndicateMissionDTO> missions,
        Map<BountyRound, BountyCycleRawData> cycles,
        Map<WarframeCommunityMappingScope, Map<String, List<String>>> mappings) {
        Set<String> nodes = new LinkedHashSet<>();
        Set<String> challenges = new LinkedHashSet<>();
        Map<String, String> pools = new LinkedHashMap<>();
        for (SyndicateMissionDTO mission : missions) {
            String group = mission.syndicate();
            if (!Syndicate.supportsOracleJobs(group))
                continue;
            WarframeCommunityMappingScope.BOUNTY_POOL.target(mappings, group)
                .filter(key -> StrUtil.startWith(key, BOUNTY_POOL_KEY_PREFIX)).ifPresent(key -> pools.put(group, key));
            BountyCycleRawData cycle = cycles.get(BountyRound.of(mission));
            if (CollUtil.isNotEmpty(mission.jobs()) || !matchesRound(mission, cycle))
                continue;
            List<JobRawData> rows = rowsFor(group, cycle);
            if (CollUtil.isNotEmpty(rows) && rows.stream().allMatch(WarframeBountyCycleServiceImpl::validJob)) {
                rows.forEach(row -> {
                    nodes.add(row.getNode());
                    challenges.add(row.getChallenge());
                });
            }
        }
        return new WarframeBountyReferenceQuery(nodes, challenges, pools);
    }

    /**
     * 判断是否匹配轮次。
     *
     * @param mission 任务
     * @param cycle 周期
     * @return 是否匹配轮次
     */
    private static boolean matchesRound(SyndicateMissionDTO mission, BountyCycleRawData cycle) {
        return cycle != null && mission.expiry() != null && cycle.getExpiry() == mission.expiry().toEpochMilli();
    }

    /**
     * 判断作业是否满足约束。
     *
     * @param jobRawData 作业原始数据
     * @return 作业是否满足约束
     */
    private static boolean validJob(JobRawData jobRawData) {
        return jobRawData != null && !StrUtil.hasBlank(jobRawData.getNode(), jobRawData.getChallenge());
    }

    /** 独立轮次字段提供发布人，补齐 1999 语言条目中缺失的主语。 */
    private static String bountyDescription(String syndicate, ReferenceDTO challenge, String allyName) {
        String description = challenge == null ? null : challenge.descriptionZh();
        if (Syndicate.fromCode(syndicate) != Syndicate.HEX || StrUtil.isBlank(allyName) || description == null) {
            return description;
        }
        if (description.contains(ALLY_PLACEHOLDER)) {
            return description.replace(ALLY_PLACEHOLDER, allyName);
        }
        String trimmed = description.stripLeading();
        if (trimmed.startsWith(HEX_BOUNTY_DESCRIPTION_PREFIX)) {
            return allyName + trimmed;
        }
        return description;
    }

    /**
     * 读取 Oracle 为该集团提供的任务行。
     *
     * @param syndicate 集团
     * @param cycle 周期
     * @return 匹配到的作业原始数据列表
     */
    private static List<JobRawData> rowsFor(String syndicate, BountyCycleRawData cycle) {
        return switch (Syndicate.fromCode(syndicate)) {
            case HEX -> cycle.getBounties().getHex();
            case ZARIMAN -> cycle.getBounties().getZariman();
            case ENTRATI_LAB -> cycle.getBounties().getEntratiLab();
            case FORNAX -> List.of();
            case null -> List.of();
        };
    }

    /** 熔城与 Oracle 赏金的任务集合互斥，不等待 Oracle 请求或占用其轮次锁。 */
    @Override
    public WorldStateDTO enrichFornax(WorldStateDTO state) {
        if (state.syndicateMissions().stream().noneMatch(mission -> Syndicate.FORNAX.matches(mission.syndicate())))
            return state;
        Map<WarframeCommunityMappingScope, Map<String, List<String>>> mappings = readBountyMappings();
        String syndicate = Syndicate.FORNAX.code();
        WarframeBountySnapshotDTO index = WarframeCommunityMappingScope.BOUNTY_POOL.target(mappings, syndicate)
            .filter(key -> key.startsWith(BOUNTY_POOL_KEY_PREFIX))
            .map(key -> lookupStatic(new WarframeBountyReferenceQuery(Set.of(), Set.of(), Map.of(syndicate, key))))
            .orElse(EMPTY_REFERENCES);
        return state
            .withSyndicateMissions(state.syndicateMissions().stream()
                .map(mission -> Syndicate.FORNAX.matches(mission.syndicate()) ? merge(mission, null,
                    WarframeBountySupplementStatus.OFFICIAL_ROTATION_ONLY, index, Map.of(), mappings) : mission)
                .toList());
    }

    /**
     * 按官方任务优先、轮次严格一致的规则组装单个集团的赏金信息。
     *
     * @param official 官方世界状态已经绑定的集团任务。
     * @param cycle 本次拉取并绑定的补充赏金；拉取失败或输入无效时为空。
     * @param fallbackStatus 补充源禁用、不可用或输入无效时的状态。
     * @param index 从已采纳静态资料建立的节点、挑战及奖池索引。
     * @param allyNames 本轮查库确认的友军名称。
     * @param mappings 受管赏金资料映射。
     * @return 保留官方任务并携带本轮补充任务、静态奖池和状态的非受管 DTO。
     */
    private WorldStateDTO.SyndicateMissionDTO merge(SyndicateMissionDTO official, BountyCycleRawData cycle,
        WarframeBountySupplementStatus fallbackStatus, WarframeBountySnapshotDTO index,
        Map<String, List<String>> allyNames, Map<WarframeCommunityMappingScope, Map<String, List<String>>> mappings) {
        // 熔城掉落表只区分据点和档位，没有本轮奖励标识。
        boolean fornax = Syndicate.FORNAX.matches(official.syndicate());
        Map<String, String> siteNames = fornax ? fornaxSiteNames(mappings) : Map.of();
        List<BountyStaticPoolDTO> pools = index.pools().getOrDefault(official.syndicate(), List.of()).stream()
            .map(pool -> pool(pool, siteNames, official.syndicate(), mappings)).toList();
        List<BountyCycleJobDTO> jobs = new ArrayList<>();
        List<BountySiteDTO> siteBounties = List.of();
        WarframeBountySupplementStatus status = fallbackStatus;
        if (CollUtil.isNotEmpty(official.jobs())) {
            status = WarframeBountySupplementStatus.OFFICIAL_JOBS_PROVIDED;
        } else if (fornax) {
            Instant now = warframeClock.instant();
            WarframeFornaxRoundQuery round = new WarframeFornaxRoundQuery(official.activation(), official.expiry(),
                official.seed(), FORNAX_SITE_TAGS);
            List<Group> groups = warframeFornaxWikiSource.find(round, now);
            FornaxRound resolved = resolveFornaxRound(groups, siteNames);
            siteBounties = resolved.sites();
            status = resolved.status();
        } else if (cycle != null) {
            // 官方 Mongo date 与 oracle expiry 都以毫秒表示，不能舍入到秒或只比较日期。
            if (!matchesRound(official, cycle)) {
                status = WarframeBountySupplementStatus.EXPIRY_MISMATCH_NOT_MERGED;
            } else {
                List<JobRawData> rows = rowsFor(official.syndicate(), cycle);
                status = CollUtil.isNotEmpty(rows) ? WarframeBountySupplementStatus.EXPIRY_MATCHES_OFFICIAL_PHP
                    : WarframeBountySupplementStatus.NO_SUPPLEMENTAL_JOBS;
                if (CollUtil.isNotEmpty(rows)) {
                    int tier = 0;
                    for (JobRawData row : rows) {
                        tier++;
                        if (!validJob(row)) {
                            jobs.clear();
                            status = WarframeBountySupplementStatus.INVALID_RESPONSE;
                            break;
                        }
                        String nodeKey = row.getNode();
                        String challengeKey = row.getChallenge();
                        String ally = row.getAlly();
                        List<String> names = allyNames.getOrDefault(WarframeNameNormalizer.phrase(ally), List.of());
                        String allyName = names.size() == 1 ? names.getFirst() : null;
                        ReferenceDTO node = index.nodes().get(nodeKey);
                        ReferenceDTO challenge = index.challenges().get(challengeKey);
                        String description = bountyDescription(official.syndicate(), challenge, allyName);
                        jobs.add(new WorldStateDTO.BountyCycleJobDTO(nodeKey, node == null ? null : node.displayName(),
                            node == null ? null : node.systemName(), node == null ? null : node.missionType(),
                            challengeKey, challenge == null ? null : challenge.displayName(), description, ally,
                            allyName,
                            node == null || challenge == null
                                ? WarframeWorldStateResolutionStatus.UNRESOLVED_STATIC_REFERENCE
                                : StrUtil.isBlank(ally) || StrUtil.isNotBlank(allyName)
                                    ? WarframeWorldStateResolutionStatus.RESOLVED
                                    : WarframeWorldStateResolutionStatus.ALLY_UNRESOLVED,
                            node == null ? null : node.missionTypeKey(), tier, rows.size()));
                    }
                }
            }
        }
        return new WorldStateDTO.SyndicateMissionDTO(official.id(), official.syndicate(), official.node(),
            official.activation(), official.expiry(), official.seed(), official.jobs(), official.nodes(), jobs, pools,
            status, official.campBounties(), siteBounties);
    }

    /** 任务和静态奖池共用同一批据点译名，Wiki 不可用时仍可显示奖池。 */
    private Map<String, String>
        fornaxSiteNames(Map<WarframeCommunityMappingScope, Map<String, List<String>>> mappings) {
        Map<String, String> siteNames = new LinkedHashMap<>();
        Map<String, String> languageKeys = new LinkedHashMap<>();
        for (String tag : FORNAX_SITE_TAGS) {
            String site = tag.substring(FORNAX_SITE_TAG_PREFIX.length());
            WarframeCommunityMappingScope.BOUNTY_POOL.target(mappings, Syndicate.FORNAX.code() + "/" + site)
                .filter(key -> key.startsWith("/Lotus/Language/")).ifPresent(key -> languageKeys.put(site, key));
        }
        if (!languageKeys.isEmpty()) {
            try {
                Map<String, String> labels =
                    warframeBountyReferenceService.language(new LinkedHashSet<>(languageKeys.values()));
                languageKeys.forEach((site, key) -> {
                    String label = labels.get(key.toLowerCase(Locale.ROOT));
                    if (StrUtil.isNotBlank(label))
                        siteNames.put(site, label);
                });
            } catch (RuntimeException failure) {
                log.warn("熔城据点名称读取失败，保留据点标识", failure);
            }
        }
        return siteNames;
    }

    /** 将任务与核验状态一并交给世界状态快照，避免重复匹配条件。 */
    record FornaxRound(List<BountySiteDTO> sites, WarframeBountySupplementStatus status) {
    }

    /** 仅使用已通过轮次校验的 Wiki 任务，来源不可用时保留官方轮换时间。 */
    FornaxRound resolveFornaxRound(List<Group> groups, Map<String, String> siteNames) {
        if (groups.isEmpty())
            return new FornaxRound(List.of(), WarframeBountySupplementStatus.OFFICIAL_ROTATION_ONLY);
        Map<String, List<BountySiteJobDTO>> jobsBySite = new LinkedHashMap<>();
        Map<String, String> names = new LinkedHashMap<>(siteNames);
        for (Group group : groups) {
            String site = group.tag().substring(FORNAX_SITE_TAG_PREFIX.length());
            names.putIfAbsent(site, group.name());
            List<BountySiteJobDTO> jobs = new ArrayList<>();
            for (Job job : group.jobs()) {
                int index = jobs.size();
                String challenge = job.challenge();
                if (StrUtil.isBlank(challenge) || "$undefined".equals(challenge))
                    challenge = "条件待核实";
                jobs.add(new BountySiteJobDTO(index + 1, job.node(), job.mission(), challenge, FORNAX_NORMAL.get(index),
                    FORNAX_STEEL_PATH.get(index)));
            }
            jobsBySite.put(site, jobs);
        }
        List<BountySiteDTO> sites =
            jobsBySite.entrySet().stream().map(entry -> new BountySiteDTO(FORNAX_SITE_TAG_PREFIX + entry.getKey(),
                names.getOrDefault(entry.getKey(), entry.getKey()), entry.getValue())).toList();
        return new FornaxRound(sites, WarframeBountySupplementStatus.FORNAX_WIKI);
    }

    /** 将已审核的等级区间及可选声望转换为难度配置，缺项时保留已证实的任务。 */
    private static BountyDifficultyDTO
        difficulty(Map<WarframeCommunityMappingScope, Map<String, List<String>>> mappings, String key) {
        WarframeCommunityMappingScope scope = WarframeCommunityMappingScope.BOUNTY_DIFFICULTY;
        return scope.target(mappings, key).filter(scope::acceptsTarget).map(value -> {
            String[] values = value.split("[-/]");
            int minimum = Integer.parseInt(values[0]);
            int maximum = Integer.parseInt(values[1]);
            return maximum < minimum ? null
                : new BountyDifficultyDTO(minimum, maximum, values.length == 3 ? Integer.valueOf(values[2]) : null);
        }).orElse(null);
    }
}
