package com.nnm.bot.warframe.runtime.service.worldstate.impl;

import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameDTO;
import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialLookupService;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import com.nnm.bot.common.http.ExternalHttpException;
import com.nnm.bot.warframe.runtime.config.jackson.WarframeInputBinding;
import com.nnm.bot.warframe.runtime.config.worldstate.WarframeInvasionProperties;
import com.nnm.bot.warframe.runtime.client.worldstate.WarframeInvasionClient;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.InvasionDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.InvasionRewardDTO;
import com.nnm.bot.warframe.runtime.rawdata.invasion.OracleInvasionsRawData;
import com.nnm.bot.warframe.runtime.rawdata.invasion.OracleInvasionsRawData.Invasion;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeInvasionEnrichmentService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** 官方优先，只有同轮次、同入侵 ID、节点、阵营、奖励都匹配才采用任务类型。 */
@Slf4j
@Service
public class WarframeInvasionEnrichmentServiceImpl implements WarframeInvasionEnrichmentService {
    private static final int MAX_INVASIONS = 256;
    private static final int MAX_MISSIONS_PER_SIDE = 2;
    private static final long MAX_ROTATION_SECONDS = 3_600L;
    @Resource
    private WarframeInvasionClient warframeInvasionClient;
    @Resource
    private ObjectMapper objectMapper;
    @Resource
    private WarframeInvasionProperties warframeInvasionProperties;
    /** 用已采纳的任务英文名和协议代码确认 Oracle 简称。 */
    @Resource
    private WarframeOfficialLookupService warframeOfficialLookupService;
    /** 与世界状态使用同一时钟校验 Oracle 的秒级窗口。 */
    @Resource
    private Clock warframeClock;
    private ObjectReader inputReader;
    /** 缓存只持有当轮已核验的任务代码，进度和名称映射随官方刷新重新组装。 */
    private final Map<InvasionIdentity, MissionCodes> missionsByInvasion = new HashMap<>();
    private long rotationStart;
    private long rotationEnd;

    /** 双方奖励独立核对，允许多次收到的同轮数据互相补齐。 */
    private record MissionCodes(List<String> attack, List<String> defense) {
        /** 无报酬的一方没有可核对的奖励身份，不因此反复补查。 */
        boolean completeFor(InvasionIdentity identity) {
            return (identity.attackerRewards().isEmpty() || !attack.isEmpty())
                && (identity.defenderRewards().isEmpty() || !defense.isEmpty());
        }
    }

    /** 进度变动不影响任务类型，身份或奖励变动则需要重新核对补充源。 */
    private record InvasionIdentity(String id, String node, Instant activation, String attacker, String defender,
        List<InvasionRewardDTO> attackerRewards, List<InvasionRewardDTO> defenderRewards) {
        /** 从官方记录提取补查身份。 */
        static InvasionIdentity of(InvasionDTO invasion) {
            return new InvasionIdentity(invasion.id(), invasion.node(), invasion.activation(),
                invasion.attackerFaction(), invasion.defenderFaction(), invasion.attackerRewards(),
                invasion.defenderRewards());
        }
    }

    /** 在启动时创建严格协议读入器。 */
    @PostConstruct
    void initialize() {
        inputReader = WarframeInputBinding.strictMapper(objectMapper).readerFor(OracleInvasionsRawData.class);
    }

    /** @param official 官方入侵快照；@return 补充源失败时仍返回完整官方数据。 */
    @Override
    public synchronized WorldStateDTO enrich(WorldStateDTO official) {
        if (!warframeInvasionProperties.isEnabled() || official.invasions().isEmpty())
            return official;
        try {
            Set<InvasionIdentity> active = official.invasions().stream().filter(row -> !row.completed())
                .map(InvasionIdentity::of).collect(Collectors.toSet());
            missionsByInvasion.keySet().retainAll(active);
            if (active.isEmpty())
                return official;
            if (!isCachedRotationActive())
                missionsByInvasion.clear();
            // 本次刷新最多拉取一次，失败和未补齐的阵营由下一次官方刷新继续尝试。
            if (active.stream().anyMatch(this::needsSupplement))
                refreshRotation(active);
            // 拉取期间可能跨轮，旧数据不得附加到新快照。
            if (!isCachedRotationActive() || missionsByInvasion.isEmpty())
                return official;
            Map<String, String> missions = missionCodes();
            List<InvasionDTO> updated = official.invasions().stream().map(row -> {
                MissionCodes codes = row.completed() ? null : missionsByInvasion.get(InvasionIdentity.of(row));
                if (codes == null || (codes.attack().isEmpty() && codes.defense().isEmpty()))
                    return row;
                return row.withMissions(
                    codes.attack().stream().map(code -> missions.getOrDefault(WarframeNameNormalizer.item(code), code))
                        .toList(),
                    codes.defense().stream().map(code -> missions.getOrDefault(WarframeNameNormalizer.item(code), code))
                        .toList());
            }).toList();
            return updated.equals(official.invasions()) ? official : official.withInvasions(updated);
        } catch (RuntimeException exception) {
            log.warn("入侵任务解析失败，保留官方数据", exception);
            return official;
        }
    }

    /** 首次出现或任一有奖励的阵营缺少任务时，需要补查。 */
    private boolean needsSupplement(InvasionIdentity identity) {
        MissionCodes known = missionsByInvasion.get(identity);
        return known == null || !known.completeFor(identity);
    }

    /** 按秒级有效窗口隔离轮次。错误或空响应保留同轮已核验的任务。 */
    private void refreshRotation(Set<InvasionIdentity> active) {
        try {
            OracleInvasionsRawData source = inputReader.readValue(warframeInvasionClient.fetch());
            if (!isCurrent(source, warframeClock.instant()) || source.invasions().isEmpty())
                return;
            if (rotationStart != source.activation() || rotationEnd != source.expiry()) {
                missionsByInvasion.clear();
                rotationStart = source.activation();
                rotationEnd = source.expiry();
            }
            for (InvasionIdentity identity : active) {
                if (needsSupplement(identity))
                    missionsByInvasion.put(identity,
                        matchMissions(identity, source.invasions(), missionsByInvasion.get(identity)));
            }
        } catch (ExternalHttpException exception) {
            log.warn("入侵任务补充请求失败，保留官方数据 (status={})", exception.getStatusCode(), exception);
        } catch (IOException | RuntimeException exception) {
            log.warn("入侵任务补充失败，保留官方数据", exception);
        }
    }

    /** 与来源校验采用相同的左闭右开时间窗口。 */
    private boolean isCachedRotationActive() {
        long now = warframeClock.instant().getEpochSecond();
        return rotationStart <= now && now < rotationEnd;
    }

    /** 仅接受当前有效、跨度不超过一小时的秒级窗口。 */
    private static boolean isCurrent(OracleInvasionsRawData source, Instant now) {
        return source != null && source.activation() != null && source.expiry() != null && source.invasions() != null
            && source.invasions().size() <= MAX_INVASIONS && source.activation() <= now.getEpochSecond()
            && source.expiry() > now.getEpochSecond() && source.activation() >= source.expiry() - MAX_ROTATION_SECONDS;
    }

    /** 只匹配唯一的英文任务名或 MT_ 后缀，资料不可用或重名时保留上游简称。 */
    private Map<String, String> missionCodes() {
        try {
            Map<String, String> codes = new HashMap<>();
            for (WarframeOfficialNameDTO mission : warframeOfficialLookupService
                .nameIndex(WarframeOfficialDataDomain.MISSION_TYPE).items().values()) {
                String code = mission.bkey();
                if (!code.startsWith("MT_"))
                    continue;
                for (String label : List.of(code.substring(3), StrUtil.emptyIfNull(mission.officialName()))) {
                    String name = WarframeNameNormalizer.item(label);
                    if (!name.isEmpty())
                        codes.merge(name, code, (left, right) -> left.equals(right) ? left : "");
                }
            }
            codes.values().removeIf(String::isEmpty);
            return codes;
        } catch (RuntimeException exception) {
            log.warn("入侵任务类型目录不可用，保留原始简称", exception);
            return Map.of();
        }
    }

    /** 核对双方阵营和奖励，只用新结果填补同轮尚未取得的任务。 */
    private static MissionCodes matchMissions(InvasionIdentity official, List<Invasion> entries, MissionCodes known) {
        Set<String> attack = new HashSet<>();
        Set<String> defense = new HashSet<>();
        // Oracle 按时间排列：首项为当轮，第二项是 15 分钟后的预告。首项缺失时不能用预告补位。
        for (Invasion row : entries) {
            if (row == null || StrUtil.hasBlank(row.id(), row.node()) || !row.id().equals(official.id())
                || !row.node().equals(official.node()) || CollUtil.isEmpty(row.missions())
                || row.missions().size() > MAX_MISSIONS_PER_SIDE || StrUtil.isBlank(row.missions().getFirst()))
                continue;
            if (StrUtil.isNotBlank(row.ally()) && StrUtil.equals(official.attacker(), row.ally())
                && sameRewards(official.attackerRewards(), row))
                attack.add(row.missions().getFirst());
            if (StrUtil.isNotBlank(row.ally()) && StrUtil.equals(official.defender(), row.ally())
                && sameRewards(official.defenderRewards(), row))
                defense.add(row.missions().getFirst());
        }
        return new MissionCodes(currentMission(known == null ? List.of() : known.attack(), attack),
            currentMission(known == null ? List.of() : known.defense(), defense));
    }

    /** 同轮已核验的任务优先。重复记录须指向唯一当前任务，冲突时只保留官方奖励和进度。 */
    private static List<String> currentMission(List<String> known, Set<String> candidates) {
        if (!known.isEmpty())
            return known;
        return candidates.size() == 1 ? List.copyOf(candidates) : List.of();
    }

    /** @param official 官方一方的原始奖励；@param supplemental 补充源一方；@return 奖励身份和数量均一致。 */
    private static boolean sameRewards(List<InvasionRewardDTO> official, Invasion supplemental) {
        if (supplemental.allyPay() == null)
            return false;
        Map<RewardIdentity, Long> left =
            official.stream().filter(item -> StrUtil.isNotBlank(item.item()) && item.count() != null).collect(
                Collectors.groupingBy(item -> new RewardIdentity(item.item(), item.count()), Collectors.counting()));
        Map<RewardIdentity,
            Long> right = supplemental.allyPay().stream().filter(Objects::nonNull)
                .filter(item -> StrUtil.isNotBlank(item.ItemType()) && item.ItemCount() != null).collect(Collectors
                    .groupingBy(item -> new RewardIdentity(item.ItemType(), item.ItemCount()), Collectors.counting()));
        return !left.isEmpty() && left.equals(right);
    }

    private record RewardIdentity(String item, int count) {
    }
}
