package com.nnm.bot.warframe.persistent.curated.service.watch.impl;

import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeSubscriptionNodeDTO;
import com.nnm.bot.warframe.persistent.curated.service.watch.WarframeSubscriptionNodeService;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameIndexDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.world.OfficialRegionDTO;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialLookupService;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeSubscriptionTopic;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeSubscriptionTopic.FissureMode;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeWorldStateService;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.EnumMap;
import java.util.Map;
import java.time.Instant;
import java.util.Set;
import java.util.stream.Collectors;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;

/** 按官方名称快照重建轻量菜单，不在每次翻页时展开星图。 */
@Service
public class WarframeSubscriptionNodeServiceImpl implements WarframeSubscriptionNodeService {
    /** 查询已采纳的星图身份及详情。 */
    @Resource
    private WarframeOfficialLookupService warframeOfficialLookupService;
    /** 纪元只按当轮有效节点筛选，不推断未来轮换。 */
    @Resource
    private WarframeWorldStateService warframeWorldStateService;
    @Resource
    private Clock warframeClock;
    private static final BigDecimal HOLLVANIA_SYSTEM = BigDecimal.valueOf(23);
    private static final String ZARIMAN_TILESET = "ZarimanTileset";
    private static final String LAB_TILESET = "EntratiTileset";
    private Map<WarframeSubscriptionTopic, List<WarframeSubscriptionNodeDTO>> bountyOptions = Map.of();
    private WarframeOfficialNameIndexDTO source;
    private List<WarframeSubscriptionNodeDTO> options;

    /** 限定纪元时只返回本轮实际命中的节点，普通、钢铁和风暴分别匹配。 */
    @Override
    public List<WarframeSubscriptionNodeDTO> activeNodes(FissureMode mode, String tier) {
        WorldStateDTO state = warframeWorldStateService.getCurrentState();
        if (state == null)
            return List.of();
        Instant now = warframeClock.instant();
        Set<String> keys = state.allActiveMissions().stream()
            .filter(item -> item.expiry() != null && item.expiry().isAfter(now)
                && (item.activation() == null || !item.activation().isAfter(now)))
            .filter(item -> mode.matches(
                item.voidStorm() ? WarframeSubscriptionTopic.VOID_STORMS : WarframeSubscriptionTopic.FISSURES,
                item.hard()))
            .filter(item -> WarframeSubscriptionTopic.matchesTier(tier, item.tier()))
            .map(WorldStateDTO.ActiveMissionDTO::node).collect(Collectors.toSet());
        return nodes().stream().filter(node -> keys.contains(node.key())).toList();
    }

    /** {@inheritDoc} */
    @Override
    public synchronized List<WarframeSubscriptionNodeDTO> nodes() {
        WarframeOfficialDataDomain domain = WarframeOfficialDataDomain.REGION;
        WarframeOfficialNameIndexDTO index = warframeOfficialLookupService.nameIndex(domain);
        if (source == index && options != null)
            return options;
        List<String> keys = index.items().values().stream().map(WarframeOfficialNameDTO::bkey)
            .filter(key -> key.startsWith("SolNode") || key.startsWith("ClanNode") || key.startsWith("CrewBattleNode"))
            .distinct().toList();
        List<WarframeSubscriptionNodeDTO> nodes = new ArrayList<>();
        Map<WarframeSubscriptionTopic, List<WarframeSubscriptionNodeDTO>> bountyNodes =
            new EnumMap<>(WarframeSubscriptionTopic.class);
        for (WarframeOfficialRecordReadDTO record : warframeOfficialLookupService.records(domain, keys).values()) {
            if (!(record.data() instanceof OfficialRegionDTO region))
                continue;
            boolean railjack = record.bkey().startsWith("CrewBattleNode");
            String mission = railjack ? region.getMissionNameZh() : region.getMissionTypeNameZh();
            String name = record.localizedName();
            String planet = region.getZhSystemName();
            if (name != null && !name.isBlank() && planet != null && !planet.isBlank() && mission != null
                && !mission.isBlank() && !"自由航行".equals(name)) {
                WarframeSubscriptionNodeDTO node =
                    new WarframeSubscriptionNodeDTO(record.bkey(), railjack, mission, planet, name);
                nodes.add(node);
                WarframeSubscriptionTopic topic = bountyTopic(region);
                if (topic != null)
                    bountyNodes.computeIfAbsent(topic, ignored -> new ArrayList<>()).add(node);
            }
        }
        options = nodes.stream().distinct().sorted(
            Comparator.comparing(WarframeSubscriptionNodeDTO::planet).thenComparing(WarframeSubscriptionNodeDTO::name))
            .toList();
        bountyNodes.replaceAll((topic, values) -> List.copyOf(values));
        bountyOptions = Map.copyOf(bountyNodes);
        source = index;
        return options;
    }

    /** 与裂缝共用同一版星图，版本变化时一起替换，不单独缓存当前轮换。 */
    @Override
    public synchronized List<WarframeSubscriptionNodeDTO> bountyNodes(WarframeSubscriptionTopic topic) {
        nodes();
        return bountyOptions.getOrDefault(
            topic == WarframeSubscriptionTopic.HEX_CACHES ? WarframeSubscriptionTopic.HEX_BOUNTIES : topic, List.of());
    }

    /** 圣所与火卫二其他区域按场景集区分。霍瓦尼亚缺少场景集，按官方星系编号排除对战节点。 */
    private static WarframeSubscriptionTopic bountyTopic(OfficialRegionDTO region) {
        if (ZARIMAN_TILESET.equals(region.getTileset()))
            return WarframeSubscriptionTopic.HOLDFASTS;
        if (LAB_TILESET.equals(region.getTileset()))
            return WarframeSubscriptionTopic.CAVIA;
        if (region.getSystemIndex() != null && HOLLVANIA_SYSTEM.compareTo(region.getSystemIndex()) == 0
            && region.getMissionType() != null && !region.getMissionType().startsWith("MT_PVP"))
            return WarframeSubscriptionTopic.HEX_BOUNTIES;
        return null;
    }
}
