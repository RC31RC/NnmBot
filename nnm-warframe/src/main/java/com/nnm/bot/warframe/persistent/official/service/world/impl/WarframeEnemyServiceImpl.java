package com.nnm.bot.warframe.persistent.official.service.world.impl;

import static com.nnm.bot.warframe.persistent.official.constant.OfficialDataConstants.OFFICIAL_SOURCE_CODE;
import static com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialValues.*;

import com.nnm.bot.warframe.persistent.official.constant.WarframeCatalogConstants.EnemySection;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.mapper.reference.OfficialFactMapper;
import com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialValues;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.pojo.vo.reference.WarframeDefinitionVO.FactVO;
import com.nnm.bot.warframe.persistent.official.pojo.vo.world.WarframeEnemyVO.*;
import com.nnm.bot.warframe.persistent.official.pojo.vo.world.WarframeEnemyVO;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialLookupService;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialSelectionService;
import com.nnm.bot.warframe.persistent.official.service.world.WarframeEnemyService;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class WarframeEnemyServiceImpl implements WarframeEnemyService {
    private static final int PAGE_SIZE = 4;
    /** 只读取本页的实体详情与属性。 */
    @Resource
    private WarframeOfficialLookupService warframeOfficialLookupService;
    /** 先使用轻量名称筛选分区与关键词。 */
    @Resource
    private WarframeOfficialSelectionService warframeOfficialSelectionService;

    /** {@inheritDoc} */
    @Override
    public WarframeEnemyVO query(String keyword, EnemySection section, int page) {
        String prefix = switch (section) {
            case AVATARS -> "avatars/";
            case AGENTS -> "agents/";
            case DAMAGE_CONTROLLERS -> "damageControllers/";
            case DROPTABLES -> "droptables/";
            case HIT_PROXIES -> "hitProxies/";
            case AI_WEAPONS -> "aiWeapons/";
        };
        List<Long> matches = warframeOfficialSelectionService.matchingNames(WarframeOfficialDataDomain.ENEMY, keyword)
            .stream().filter(row -> row.bkey().startsWith(prefix)).map(WarframeOfficialNameDTO::databaseId).toList();
        int pages = Math.max(1, Math.ceilDiv(matches.size(), PAGE_SIZE));
        int current = Math.clamp(page, 1, pages);
        int from = (current - 1) * PAGE_SIZE;
        List<Long> ids = matches.subList(from, Math.min(matches.size(), from + PAGE_SIZE));
        Map<Long, WarframeOfficialRecordReadDTO> records =
            warframeOfficialLookupService.recordsByIds(WarframeOfficialDataDomain.ENEMY, ids);
        List<EntryVO> result = new ArrayList<>();
        for (Long id : ids) {
            WarframeOfficialRecordReadDTO root = records.get(id);
            if (root == null)
                continue;
            List<FactVO> facts = OfficialFactMapper.facts(root.data(), root.bkey());
            result.add(
                new EntryVO(root.databaseId(), root.bkey(), name(root), description(root.data()), icon(root.data()),
                    iconUrl(root.data()), OFFICIAL_SOURCE_CODE, "ROOT_SELECTED", root.data(), facts, List.of()));
        }
        return new WarframeEnemyVO(section, keyword, current, pages, matches.size(), result);
    }
}
