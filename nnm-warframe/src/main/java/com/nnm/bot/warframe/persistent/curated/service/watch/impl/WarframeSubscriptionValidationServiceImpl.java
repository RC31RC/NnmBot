package com.nnm.bot.warframe.persistent.curated.service.watch.impl;

import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeSubscriptionTopic;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeWatchErrorCode;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeBountyFilterDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeMissionFilterDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeSubscriptionNodeDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeSubscriptionSpecDTO;
import com.nnm.bot.warframe.runtime.cache.arbitration.WarframeArbitrationSnapshotStore;
import com.nnm.bot.warframe.persistent.curated.service.watch.WarframeSubscriptionValidationService;
import com.nnm.bot.warframe.persistent.curated.service.watch.WarframeSubscriptionNodeService;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameDTO;
import com.nnm.bot.warframe.persistent.official.pojo.query.worldstate.WarframeBountyReferenceQuery;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialLookupService;
import com.nnm.bot.warframe.persistent.official.service.rewards.WarframeBountyDefinitionService;
import com.nnm.bot.warframe.persistent.official.service.worldstate.WarframeBountyReferenceService;
import jakarta.annotation.Resource;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/** 从已采纳的地区目录验证条件，不要求目标恰好出现在当前轮换中。 */
@Service
public class WarframeSubscriptionValidationServiceImpl implements WarframeSubscriptionValidationService {
    private static final String DEFINITIONS = "definitions/";
    private static final Map<WarframeSubscriptionTopic,
        String> JOBS = Map.of(WarframeSubscriptionTopic.OSTRONS, "/Lotus/Types/Gameplay/Eidolon/Jobs/",
            WarframeSubscriptionTopic.SOLARIS, "/Lotus/Types/Gameplay/Venus/Jobs/", WarframeSubscriptionTopic.ENTRATI,
            "/Lotus/Types/Gameplay/InfestedMicroplanet/Jobs/");
    private static final Map<WarframeSubscriptionTopic,
        String> CHALLENGES = Map.of(WarframeSubscriptionTopic.HOLDFASTS, "/Lotus/Types/Challenges/Zariman/",
            WarframeSubscriptionTopic.CAVIA, "/Lotus/Types/Challenges/EntratiLab/",
            WarframeSubscriptionTopic.HEX_BOUNTIES, "/Lotus/Types/Challenges/Vania/",
            WarframeSubscriptionTopic.HEX_CACHES, "/Lotus/Types/Challenges/Vania/VaniaSafeCracker");

    /** 先按地区筛选轻量身份，再批量读取对应的标题与说明。 */
    @Resource
    private WarframeOfficialLookupService warframeOfficialLookupService;
    /** 复用世界状态的挑战翻译和计数替换。 */
    @Resource
    private WarframeBountyReferenceService warframeBountyReferenceService;
    /** 三大平原按官方任务名筛选。 */
    @Resource
    private WarframeBountyDefinitionService warframeBountyDefinitionService;
    /** 与命令菜单共用按官方版本构建的节点目录。 */
    @Resource
    private WarframeSubscriptionNodeService warframeSubscriptionNodeService;

    /** 仲裁上游的节点显示名可能与星图不同，核对时沿用提醒实际读取的排期。 */
    @Resource
    private WarframeArbitrationSnapshotStore warframeArbitrationSnapshotStore;

    /** 一条规则只能有一个目标，完整校验后才可以生成确认码或写入。 */
    @Override
    public void validate(WarframeSubscriptionSpecDTO spec) {
        WarframeSubscriptionTopic topic = WarframeSubscriptionTopic.find(spec.type());
        boolean filter = WarframeSubscriptionSpecDTO.FILTER.equals(spec.key()) || spec.hasGrade();
        if (topic == null || !filter || "*".equals(spec.value()))
            return;
        BusinessAssert.isFalse(spec.value().contains("|") || spec.value().contains("｜"),
            WarframeWatchErrorCode.SUBSCRIPTION_CONDITION_INVALID);
        if (topic == WarframeSubscriptionTopic.FISSURES || topic == WarframeSubscriptionTopic.ARBITRATION) {
            validateMissions(spec.missionCondition(), topic == WarframeSubscriptionTopic.FISSURES);
            return;
        }
        if (!topic.isBounty())
            return;
        List<WarframeBountyFilterDTO> nodes =
            JOBS.containsKey(topic) ? List.of() : warframeSubscriptionNodeService.bountyNodes(topic).stream()
                .map(node -> new WarframeBountyFilterDTO(node.mission(), node.name(), null, null)).toList();
        BusinessAssert.isTrue(JOBS.containsKey(topic) || !nodes.isEmpty(),
            WarframeWatchErrorCode.BOUNTY_CATALOG_UNAVAILABLE);
        if (nodes.stream().anyMatch(node -> node.matchesGroup(spec.value())))
            return;
        List<WarframeBountyFilterDTO> targets = targets(topic);
        BusinessAssert.isTrue(!targets.isEmpty(), WarframeWatchErrorCode.BOUNTY_CATALOG_UNAVAILABLE);
        List<String> terms = Arrays.asList(spec.value().split("&", -1));
        for (String term : terms) {
            BusinessAssert.isTrue(
                nodes.stream().anyMatch(node -> node.matchesTerm(term))
                    || (nodes.isEmpty() || !WarframeBountyFilterDTO.isMission(term))
                        && targets.stream().anyMatch(target -> target.matchesTerm(term)),
                WarframeWatchErrorCode.BOUNTY_FILTER_UNKNOWN);
        }
        // 只验证结构上能由同一节点、同一挑战满足。官方目录无法保证未来必定轮到某个组合。
        BusinessAssert.isTrue(compatible(terms, nodes, targets), WarframeWatchErrorCode.BOUNTY_FILTER_CONFLICT);
    }

    /** 只校验任务与节点能否共存。纪元随轮换变化，不能用当前活跃裂缝限制未来订阅。 */
    private void validateMissions(String expression, boolean fissure) {
        WarframeMissionFilterDTO filter = WarframeMissionFilterDTO.parse(expression, fissure);
        if (filter.location().isEmpty() && filter.mission().isEmpty())
            return;
        List<WarframeSubscriptionNodeDTO> nodes = warframeSubscriptionNodeService.nodes();
        for (WarframeSubscriptionNodeDTO node : nodes) {
            boolean modeMatches = filter.mode() == null ? fissure || !node.railjack()
                : node.railjack() == (filter.mode() == WarframeSubscriptionTopic.FissureMode.九重天);
            if (modeMatches && filter.matchesNode(node.mission(), node.planet(), node.name()))
                return;
        }
        if (!fissure && warframeArbitrationSnapshotStore.current().entries().stream()
            .anyMatch(entry -> filter.matchesNode(entry.missionType(), entry.planet(), entry.node())))
            return;
        BusinessAssert.isTrue(!nodes.isEmpty(), WarframeWatchErrorCode.MISSION_CATALOG_UNAVAILABLE);
        throw new BusinessException(WarframeWatchErrorCode.MISSION_FILTER_UNKNOWN);
    }

    /** 固定一个节点后，只需检查剩下的词能否同时匹配某个目标。 */
    private static boolean compatible(List<String> terms, List<WarframeBountyFilterDTO> nodes,
        List<WarframeBountyFilterDTO> targets) {
        if (nodes.isEmpty())
            return targets.stream().anyMatch(target -> terms.stream().allMatch(target::matchesTerm));
        for (WarframeBountyFilterDTO node : nodes) {
            List<String> remaining = terms.stream().filter(term -> !node.matchesTerm(term)).toList();
            if (remaining.stream().noneMatch(WarframeBountyFilterDTO::isMission)
                && targets.stream().anyMatch(target -> remaining.stream().allMatch(target::matchesTerm)))
                return true;
        }
        return false;
    }

    /** 只展示能作为单段提交的标题。说明中的任意关键词仍由用户直接输入。 */
    @Override
    public List<String> bountyTitles(WarframeSubscriptionTopic topic) {
        if (!topic.isBounty())
            return List.of();
        return targets(topic).stream().map(WarframeBountyFilterDTO::title).filter(title -> !title.isBlank())
            .filter(title -> {
                WarframeSubscriptionSpecDTO spec = WarframeSubscriptionSpecDTO.fromSelection(topic.getType(), title);
                return spec != null && title.equals(spec.value());
            }).distinct().sorted().toList();
    }

    /** 任务标题和挑战采用不同的官方资料域，避免其他地区或整张语言表的同名词通过校验。 */
    private List<WarframeBountyFilterDTO> targets(WarframeSubscriptionTopic topic) {
        boolean plain = JOBS.containsKey(topic);
        WarframeOfficialDataDomain domain =
            plain ? WarframeOfficialDataDomain.BOUNTY : WarframeOfficialDataDomain.CHALLENGE;
        String prefix = plain ? JOBS.get(topic) : CHALLENGES.get(topic);
        Set<String> keys =
            warframeOfficialLookupService.nameIndex(domain).items().values().stream().map(WarframeOfficialNameDTO::bkey)
                .map(key -> plain && key.startsWith(DEFINITIONS) ? key.substring(DEFINITIONS.length()) : key)
                .filter(key -> key.startsWith(prefix)).collect(Collectors.toSet());
        if (plain)
            return warframeBountyDefinitionService.findAll(keys).values().stream()
                .map(job -> new WarframeBountyFilterDTO(null, null, job.nameKey(), null)).toList();
        return warframeBountyReferenceService.current(new WarframeBountyReferenceQuery(Set.of(), keys, Map.of()))
            .challenges().values().stream().map(challenge -> new WarframeBountyFilterDTO(null, null,
                challenge.displayName(), challenge.descriptionZh()))
            .toList();
    }
}
