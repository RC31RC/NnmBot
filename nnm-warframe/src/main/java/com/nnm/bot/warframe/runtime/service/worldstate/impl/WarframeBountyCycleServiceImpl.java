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
import com.nnm.bot.warframe.runtime.rawdata.bounty.BountyCycleRawData.JobRawData;
import com.nnm.bot.warframe.runtime.rawdata.bounty.BountyCycleRawData;
import com.nnm.bot.warframe.runtime.rawdata.bounty.CetusCampBountiesRawData;
import com.nnm.bot.warframe.runtime.rawdata.bounty.FornaxWorldStatePageRawData.Group;
import com.nnm.bot.warframe.runtime.rawdata.bounty.FornaxWorldStatePageRawData.Job;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeBountyCycleService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import java.io.IOException;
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
import java.util.stream.Stream;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** 用按轮次核对的社区任务和已采纳静态资料补充官方赏金。 */
@Slf4j
@Service
public class WarframeBountyCycleServiceImpl implements WarframeBountyCycleService {
    private static final WarframeBountySnapshotDTO EMPTY_REFERENCES = new WarframeBountySnapshotDTO(Map.of(), Map.of(), Map.of());
    private static final String ALLY_PLACEHOLDER = "|ALLY|";
    private static final String HEX_BOUNTY_DESCRIPTION_PREFIX = "的赏金任务";
    private static final String BOUNTY_POOL_KEY_PREFIX = "rewardPools/";
    private static final String FORNAX_SITE_TAG_PREFIX = "TauFornax";
    private static final String NORMAL_DIFFICULTY = "normal";
    private static final String STEEL_PATH_DIFFICULTY = "steel-path";
    private static final Pattern FORNAX_POOL_SITE =
        Pattern.compile("^Level\\s+\\d+\\s*-\\s*\\d+\\s+Tau Fornax ([A-Za-z]+) Bounty$");
    /** 拉取官方世界状态缺少节点和挑战的赏金轮换补充。 */
    @Resource
    private WarframeBountyCycleClient warframeBountyCycleClient;
    /** 仅在官方缺少熔城任务时提供本轮据点内容。 */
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
    private static final Pattern CETUS_JOB_PATH =
        Pattern.compile("/Lotus/Types/Gameplay/Eidolon/Jobs/[A-Za-z0-9_]+");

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
    public WorldStateDTO enrich(WorldStateDTO state) {
        state = enrichCetusCamps(state);
        if (state.syndicateMissions().stream().noneMatch(mission -> Syndicate.supports(mission.syndicate()))) {
            return state;
        }
        BountyCycleRawData cycle = null;
        WarframeBountySupplementStatus status = warframeBountyCycleProperties.isEnabled()
            ? WarframeBountySupplementStatus.UNAVAILABLE : WarframeBountySupplementStatus.DISABLED;
        boolean needsRotation =
            state.syndicateMissions().stream().anyMatch(mission -> Syndicate.supportsOracleJobs(mission.syndicate())
                && CollUtil.isEmpty(mission.jobs()) && mission.expiry() != null);
        if (warframeBountyCycleProperties.isEnabled() && needsRotation) {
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
                    exception.getStatusCode());
            } catch (RuntimeException exception) {
                // 补充源失败不能导致 PHP 轮询失败，也不能沿用上一轮社区任务冒充本轮。
                log.warn("Bounty cycle source unavailable; keeping official fields and static reward pools", exception);
            }
        }
        Map<WarframeCommunityMappingScope, Map<String, List<String>>> mappings = readBountyMappings();
        WarframeBountyReferenceQuery query = referencesFor(state.syndicateMissions(), cycle, mappings);
        WarframeBountySnapshotDTO index = lookupStatic(query);
        Map<String, List<String>> allyNames =
            CollUtil.isEmpty(query.nodes()) ? Map.of() : WarframeCommunityMappingScope.BOUNTY_ALLY.targets(mappings);
        Map<String, String> fornaxSites = fornaxSiteNames(index, mappings);
        List<SyndicateMissionDTO> missions = new ArrayList<>();
        for (SyndicateMissionDTO mission : state.syndicateMissions()) {
            missions.add(
                Syndicate.supports(mission.syndicate()) ? merge(mission, cycle, status, index, allyNames, fornaxSites,
                    mappings)
                    : mission);
        }
        return state.withSyndicateMissions(missions);
    }

    /**
     * 一次读取熔城官方掉落表标题所引用的据点名称，供同一个快照内的候选池共用。
     * @param index 当前采用的候选池
     * @param mappings 据点原值到官方语言键的受管映射
     * @return 据点代码和可展示的名称
     */
    private Map<String, String> fornaxSiteNames(WarframeBountySnapshotDTO index,
        Map<WarframeCommunityMappingScope, Map<String, List<String>>> mappings) {
        Map<String, String> languageKeys = new LinkedHashMap<>();
        index.pools().getOrDefault(Syndicate.FORNAX.code(), List.of()).stream()
            .map(pool -> fornaxSite(pool.sourceName())).filter(Objects::nonNull).distinct()
            .forEach(site -> WarframeCommunityMappingScope.BOUNTY_POOL
                .target(mappings, Syndicate.FORNAX.code() + "/" + site)
                .filter(key -> key.startsWith("/Lotus/Language/")).ifPresent(key -> languageKeys.put(site, key)));
        if (languageKeys.isEmpty())
            return Map.of();
        try {
            Map<String, String> labels =
                warframeBountyReferenceService.language(new LinkedHashSet<>(languageKeys.values()));
            languageKeys.replaceAll((site, key) -> labels.getOrDefault(key.toLowerCase(Locale.ROOT), site));
            return languageKeys;
        } catch (RuntimeException failure) {
            log.warn("熔城据点名称读取失败，保留掉落表标识", failure);
            return Map.of();
        }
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
        String site = fornaxSite(pool.sourceName());
        BountyDifficultyDTO steelPath = pool.minLevel() != null && pool.maxLevel() != null
            ? difficulty(mappings, syndicate + "/" + pool.minLevel() + "-" + pool.maxLevel() + "/" + STEEL_PATH_DIFFICULTY)
            : null;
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
    private WorldStateDTO enrichCetusCamps(WorldStateDTO state) {
        if (!warframeBountyCycleProperties.isEnabled())
            return state;
        Instant now = Instant.now();
        List<SyndicateMissionDTO> currentCetus = state.syndicateMissions().stream()
            .filter(mission -> WarframeOpenWorldSyndicate.CETUS.code().equals(mission.syndicate()))
            .filter(mission -> mission.activation() != null && !mission.activation().isAfter(now)
                && mission.expiry() != null && mission.expiry().isAfter(now))
            .toList();
        if (currentCetus.size() != 1)
            return state;
        SyndicateMissionDTO selected = currentCetus.getFirst();
        try {
            CetusCampBountiesRawData source = campReader.readValue(warframeBountyCycleClient.fetchCampBounties());
            if (source == null || source.expiry() == null || source.expiry() != selected.expiry().toEpochMilli()
                || source.camps() == null)
                return state;

            List<String> keys = CETUS_CAMPS.stream().flatMap(camp -> campJobs(source, camp)).distinct().toList();
            if (keys.isEmpty())
                return state;
            Map<String, WarframeBountyDefinitionDetailsDTO> definitions = warframeBountyDefinitionService.findAll(keys);
            Map<String, String> translations = warframeBountyReferenceService.language(definitions.values().stream()
                .map(WarframeBountyDefinitionDetailsDTO::nameKey).filter(StrUtil::isNotBlank).distinct().toList());
            List<BountyCampDTO> camps = CETUS_CAMPS.stream()
                .map(camp -> new BountyCampDTO("小帐篷 " + camp.charAt(camp.length() - 1),
                    campJobs(source, camp).map(definitions::get).filter(Objects::nonNull)
                        .map(WarframeBountyDefinitionDetailsDTO::nameKey).filter(StrUtil::isNotBlank)
                        .map(key -> translations.getOrDefault(key.toLowerCase(Locale.ROOT), key))
                        .filter(WarframeNameNormalizer::isReadableDisplayName).toList()))
                .filter(camp -> !camp.missions().isEmpty()).toList();
            if (camps.isEmpty())
                return state;
            return state.withSyndicateMissions(state.syndicateMissions().stream().map(mission ->
                mission == selected ? new SyndicateMissionDTO(selected.id(), selected.syndicate(), selected.node(),
                    selected.activation(), selected.expiry(), selected.jobs(), selected.nodes(), selected.supplementalJobs(),
                    selected.staticRewardPools(), selected.supplementStatus(), camps, selected.siteBounties()) : mission)
                .toList());
        } catch (ExternalHttpException unavailable) {
            log.warn("希图斯营地赏金补充失败，保留官方赏金 status={}", unavailable.getStatusCode());
            return state;
        } catch (IOException | RuntimeException unavailable) {
            log.warn("希图斯营地赏金补充无法解析，保留官方赏金", unavailable);
            return state;
        }
    }

    /**
     * @param source 同轮营地任务数据
     * @param camp 希图斯营地代码
     * @return 本营地符合官方定义路径格式的任务
     */
    private static Stream<String> campJobs(CetusCampBountiesRawData source, String camp) {
        List<String> tasks = source.camps().get(camp);
        return tasks == null ? Stream.empty() : tasks.stream().filter(Objects::nonNull)
            .filter(path -> CETUS_JOB_PATH.matcher(path).matches());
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
     * @param cycle 外部增量，可能不可用。
     * @param mappings 社区候选奖池对应关系。
     * @return 同批查询需要的精确业务键。
     */
    private static WarframeBountyReferenceQuery referencesFor(List<SyndicateMissionDTO> missions,
        BountyCycleRawData cycle, Map<WarframeCommunityMappingScope, Map<String, List<String>>> mappings) {
        Set<String> nodes = new LinkedHashSet<>();
        Set<String> challenges = new LinkedHashSet<>();
        Map<String, String> pools = new LinkedHashMap<>();
        for (SyndicateMissionDTO mission : missions) {
            String group = mission.syndicate();
            if (!Syndicate.supports(group))
                continue;
            WarframeCommunityMappingScope.BOUNTY_POOL.target(mappings, group)
                .filter(key -> StrUtil.startWith(key, BOUNTY_POOL_KEY_PREFIX)).ifPresent(key -> pools.put(group, key));
            if (!Syndicate.supportsOracleJobs(group) || CollUtil.isNotEmpty(mission.jobs()) || !matchesRound(mission, cycle))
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

    /**
     * 按官方任务优先、轮次严格一致的规则组装单个集团的赏金信息。
     *
     * @param official 官方世界状态已经绑定的集团任务。
     * @param cycle 本次拉取并绑定的补充赏金；拉取失败或输入无效时为空。
     * @param fallbackStatus 补充源禁用、不可用或输入无效时的状态。
     * @param index 从已采纳静态资料建立的节点、挑战及奖池索引。
     * @param allyNames 本轮查库确认的友军名称。
     * @param fornaxSites 已查库的熔城据点展示名称。
     * @param mappings 受管赏金资料映射。
     * @return 保留官方任务并携带本轮补充任务、静态奖池和状态的非受管 DTO。
     */
    private WorldStateDTO.SyndicateMissionDTO merge(SyndicateMissionDTO official, BountyCycleRawData cycle,
        WarframeBountySupplementStatus fallbackStatus, WarframeBountySnapshotDTO index, Map<String, List<String>> allyNames,
        Map<String, String> fornaxSites, Map<WarframeCommunityMappingScope, Map<String, List<String>>> mappings) {
        List<BountyStaticPoolDTO> pools = index.pools().getOrDefault(official.syndicate(), List.of()).stream()
            .map(pool -> pool(pool, fornaxSites, official.syndicate(), mappings)).toList();
        List<BountyCycleJobDTO> jobs = new ArrayList<>();
        List<BountySiteDTO> siteBounties = List.of();
        WarframeBountySupplementStatus status = fallbackStatus;
        if (CollUtil.isNotEmpty(official.jobs())) {
            status = WarframeBountySupplementStatus.OFFICIAL_JOBS_PROVIDED;
        } else if (!Syndicate.supportsOracleJobs(official.syndicate())) {
            // 同一据点有多个等级的奖池。只用已确认的身份校验本轮任务，翻译缺失不影响匹配。
            Set<String> siteTags = new LinkedHashSet<>();
            for (BountyStaticPoolDTO pool : pools) {
                if (pool.siteKey() != null)
                    siteTags.add(pool.siteKey());
            }
            WarframeFornaxRoundQuery warframeFornaxRoundQuery =
                new WarframeFornaxRoundQuery(official.activation(), official.expiry(), siteTags);
            siteBounties = warframeFornaxWikiSource.find(warframeFornaxRoundQuery, Instant.now()).stream()
                .map(group -> fornaxSite(group, fornaxSites, mappings)).toList();
            status = siteBounties.isEmpty() ? WarframeBountySupplementStatus.OFFICIAL_ROTATION_ONLY
                : WarframeBountySupplementStatus.EXPIRY_MATCHES_OFFICIAL_PHP;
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
            official.activation(), official.expiry(), official.jobs(), official.nodes(), jobs, pools, status,
            official.campBounties(), siteBounties);
    }

    /** 据点任务顺序来自已验证的本轮快照，难度档位从独立的受管配置读取。 */
    private static BountySiteDTO fornaxSite(Group group, Map<String, String> siteNames,
        Map<WarframeCommunityMappingScope, Map<String, List<String>>> mappings) {
        String site = group.tag().substring(FORNAX_SITE_TAG_PREFIX.length());
        String name = siteNames.get(site);
        List<BountySiteJobDTO> jobs = new ArrayList<>(group.jobs().size());
        for (Job job : group.jobs()) {
            int tier = jobs.size() + 1;
            String key = Syndicate.FORNAX.code() + "/" + tier + "/";
            jobs.add(new BountySiteJobDTO(tier, job.node(), job.mission(), job.challenge(),
                difficulty(mappings, key + NORMAL_DIFFICULTY), difficulty(mappings, key + STEEL_PATH_DIFFICULTY)));
        }
        return new BountySiteDTO(group.tag(), name == null || name.equals(site) ? group.name() : name, jobs);
    }

    /** 将已审核的等级区间及可选声望转换为难度配置，缺项时保留已证实的任务。 */
    private static BountyDifficultyDTO difficulty(Map<WarframeCommunityMappingScope, Map<String, List<String>>> mappings,
        String key) {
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
