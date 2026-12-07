package com.nnm.bot.warframe.runtime.service.worldstate.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import com.nnm.bot.common.http.ExternalHttpException;
import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeCommunityMappingScope;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeCommunityCatalogService;
import com.nnm.bot.warframe.persistent.official.cache.worldstate.WarframeOfficialWorldStateIndex;
import com.nnm.bot.warframe.persistent.official.cache.worldstate.WarframeOfficialWorldStateIndex.Reference;
import com.nnm.bot.warframe.persistent.official.cache.worldstate.WarframeOfficialWorldStateIndex.Snapshot;
import com.nnm.bot.warframe.persistent.official.pojo.query.worldstate.WarframeBountyReferenceQuery;
import com.nnm.bot.warframe.runtime.config.jackson.WarframeInputBinding;
import com.nnm.bot.warframe.runtime.config.worldstate.WarframeBountyCycleProperties;
import com.nnm.bot.warframe.runtime.client.worldstate.WarframeBountyCycleClient;
import com.nnm.bot.warframe.runtime.constant.WarframeBountyCycleConstants.Syndicate;
import com.nnm.bot.warframe.runtime.constant.WarframeBountySupplementStatus;
import com.nnm.bot.warframe.runtime.constant.WarframeWorldStateResolutionStatus;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.BountyCycleJobDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.BountyStaticPoolDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.SyndicateMissionDTO;
import com.nnm.bot.warframe.runtime.rawdata.bounty.BountyCycleRawData;
import com.nnm.bot.warframe.runtime.rawdata.bounty.BountyCycleRawData.JobRawData;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeBountyCycleService;
import jakarta.annotation.PostConstruct;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.WarframeBountyDefinitionDetailsDTO;
import com.nnm.bot.warframe.persistent.official.service.rewards.WarframeBountyDefinitionService;
import com.nnm.bot.warframe.runtime.constant.WarframeOpenWorldSyndicate;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.BountyCampDTO;
import com.nnm.bot.warframe.runtime.rawdata.bounty.CetusCampBountiesRawData;
import jakarta.annotation.Resource;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** oracle 是补充动态源，官方 PHP 与已采纳静态包始终是判断轮次和解释引用的依据。 */
@Slf4j
@Service
public class WarframeBountyCycleServiceImpl implements WarframeBountyCycleService {
    private static final Snapshot EMPTY_REFERENCES = new Snapshot(Map.of(), Map.of(), Map.of());
    private static final String ALLY_PLACEHOLDER = "|ALLY|";
    private static final String HEX_BOUNTY_DESCRIPTION_PREFIX = "的赏金任务";
    private static final String BOUNTY_POOL_KEY_PREFIX = "rewardPools/";
    /** 拉取官方世界状态缺少节点和挑战的赏金轮换补充。 */
    @Resource
    private WarframeBountyCycleClient warframeBountyCycleClient;
    /** 派生专用严格绑定器，防止上游轮次字段被隐式转换。 */
    @Resource
    private ObjectMapper jsonObjectMapper;
    /** 决定是否启用补充数据源。 */
    @Resource
    private WarframeBountyCycleProperties warframeBountyCycleProperties;
    /** 批量匹配结构化任务引用所需的静态节点、挑战和奖池。 */
    @Resource
    private WarframeOfficialWorldStateIndex staticLookup;
    /** 按外部友军完整路径读取人工核验的限定词条。 */
    @Resource
    private WarframeCommunityCatalogService communityCatalog;

    /** 仅影响补充赏金协议；禁止字符串、浮点数被静默转换成时间戳。 */
    private ObjectReader inputReader;
    private ObjectReader campReader;

    /** 已采纳的赏金定义，提供上游任务路径对应的语言键。 */
    @Resource
    private WarframeBountyDefinitionService bountyDefinitionService;

    private static final List<String> CETUS_CAMPS = List.of("TentA", "TentB", "TentC");
    private static final Pattern CETUS_JOB_PATH =
        Pattern.compile("/Lotus/Types/Gameplay/Eidolon/Jobs/[A-Za-z0-9_]+");

    /** 启动时创建严格绑定器，避免每次刷新复制 Jackson 配置。 */
    @PostConstruct
    void initialize() {
        ObjectMapper strictMapper = WarframeInputBinding.strictMapper(jsonObjectMapper);
        inputReader = strictMapper.readerFor(BountyCycleRawData.class);
        campReader = strictMapper.readerFor(CetusCampBountiesRawData.class);
    }

    /**
     * 为支持的集团补全静态奖池，并仅合并与官方过期毫秒完全一致的补充赏金。
     *
     * @param state 已经解析的当前世界状态。
     * @return 保留官方字段并附加补充任务、静态奖池及解析状态的世界状态；无可用静态资料时返回原对象。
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
            state.syndicateMissions().stream().anyMatch(mission -> Syndicate.supports(mission.syndicate())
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
        Snapshot index = lookupStatic(query);
        Map<String, List<String>> allyNames =
            CollUtil.isEmpty(query.nodes()) ? Map.of() : WarframeCommunityMappingScope.BOUNTY_ALLY.targets(mappings);
        List<SyndicateMissionDTO> missions = new ArrayList<>();
        for (SyndicateMissionDTO mission : state.syndicateMissions()) {
            missions.add(
                Syndicate.supports(mission.syndicate()) ? merge(mission, cycle, status, index, allyNames) : mission);
        }
        return state.withSyndicateMissions(missions);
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
            Map<String, WarframeBountyDefinitionDetailsDTO> definitions = bountyDefinitionService.findAll(keys);
            Map<String, String> translations = staticLookup.language(definitions.values().stream()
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
                    selected.staticRewardPools(), selected.supplementStatus(), camps) : mission).toList());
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
            return communityCatalog.mappingTargets();
        } catch (RuntimeException exception) {
            log.warn("Bounty mappings unavailable; retaining official missions and original ally references",
                exception);
            return Map.of();
        }
    }

    /**
     * 查找{@code Static}。
     *
     * @param query 查询
     * @return 快照
     */
    private Snapshot lookupStatic(WarframeBountyReferenceQuery query) {
        try {
            return staticLookup.current(query);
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
    private static String bountyDescription(String syndicate, Reference challenge, String allyName) {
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
     * 返回符合当前条件的数据行集合针对集合。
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
     * @return 保留官方任务并携带本轮补充任务、静态奖池和状态的非受管 DTO。
     */
    private WorldStateDTO.SyndicateMissionDTO merge(SyndicateMissionDTO official, BountyCycleRawData cycle,
        WarframeBountySupplementStatus fallbackStatus, Snapshot index, Map<String, List<String>> allyNames) {
        List<BountyStaticPoolDTO> pools = index.pools().getOrDefault(official.syndicate(), List.of()).stream()
            .map(pool -> new BountyStaticPoolDTO(pool.id(), pool.name(), pool.minLevel(), pool.rewards())).toList();
        List<BountyCycleJobDTO> jobs = new ArrayList<>();
        WarframeBountySupplementStatus status = fallbackStatus;
        if (CollUtil.isNotEmpty(official.jobs())) {
            status = WarframeBountySupplementStatus.OFFICIAL_JOBS_PROVIDED;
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
                        Reference node = index.nodes().get(nodeKey);
                        Reference challenge = index.challenges().get(challengeKey);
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
            official.campBounties());
    }
}
