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
import java.time.Clock;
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
        for (WarframeOfficialRecordReadDTO record : warframeOfficialLookupService.records(domain, keys).values()) {
            if (!(record.data() instanceof OfficialRegionDTO region))
                continue;
            boolean railjack = record.bkey().startsWith("CrewBattleNode");
            String mission = railjack ? region.getMissionNameZh() : region.getMissionTypeNameZh();
            String name = record.localizedName();
            String planet = region.getZhSystemName();
            if (name != null && !name.isBlank() && planet != null && !planet.isBlank() && mission != null
                && !mission.isBlank() && !"自由航行".equals(name))
                nodes.add(new WarframeSubscriptionNodeDTO(record.bkey(), railjack, mission, planet, name));
        }
        options = nodes.stream().distinct().sorted(
            Comparator.comparing(WarframeSubscriptionNodeDTO::planet).thenComparing(WarframeSubscriptionNodeDTO::name))
            .toList();
        source = index;
        return options;
    }
}
