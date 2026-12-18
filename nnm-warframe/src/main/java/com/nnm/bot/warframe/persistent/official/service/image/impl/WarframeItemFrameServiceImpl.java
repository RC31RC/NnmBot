package com.nnm.bot.warframe.persistent.official.service.image.impl;

import com.nnm.bot.warframe.constant.WarframeDatasetCacheNames;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.pojo.dto.market.OfficialMarketFrameDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.market.WarframeMarketArtDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.OfficialItemFrameDTO;
import com.nnm.bot.warframe.persistent.official.pojo.entity.support.OfficialRecord;
import com.nnm.bot.warframe.persistent.official.repository.market.OfficialMarketItemRepository;
import com.nnm.bot.warframe.persistent.official.repository.support.OfficialMainRepository;
import com.nnm.bot.warframe.persistent.official.repository.upgrades.OfficialArcaneRepository;
import com.nnm.bot.warframe.persistent.official.repository.upgrades.OfficialUpgradeRepository;
import com.nnm.bot.warframe.persistent.official.service.image.WarframeItemFrameService;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialLookupService;
import com.nnm.bot.warframe.runtime.cache.dataset.WarframeDatasetCache;
import jakarta.annotation.Resource;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

/** 按资料版本缓存轻量卡面投影，与物品查询采用相同的自维护覆盖规则。 */
@Service
public class WarframeItemFrameServiceImpl implements WarframeItemFrameService {
    private static final String FRAME_VIEW = "item-frames";

    /** 已采纳的赋能图与稀有度。 */
    @Resource
    private OfficialArcaneRepository officialArcaneRepository;
    /** 已采纳的 MOD 图与稀有度。 */
    @Resource
    private OfficialUpgradeRepository officialUpgradeRepository;
    /** 同名同图的交易版本标识。 */
    @Resource
    private OfficialMarketItemRepository officialMarketItemRepository;
    /** 批量读取本页需要的卡面说明。 */
    @Resource
    private WarframeOfficialLookupService warframeOfficialLookupService;
    /** 按官方数据集的版本刷新。 */
    @Resource
    private WarframeDatasetCache warframeDatasetCache;

    /** {@inheritDoc} */
    @Override
    public Map<String, List<OfficialItemFrameDTO>> arcaneFrames() {
        return index(officialArcaneRepository);
    }

    /** {@inheritDoc} */
    @Override
    public Map<String, List<OfficialItemFrameDTO>> modFrames() {
        return index(officialUpgradeRepository);
    }

    /** {@inheritDoc} */
    @Override
    public Map<String, WarframeOfficialRecordReadDTO> modDetails(List<String> keys) {
        return warframeOfficialLookupService.records(WarframeOfficialDataDomain.UPGRADE, keys);
    }

    /** 一个数据集仅投影一次，同图的不同版本保留全部候选。 */
    private <T extends OfficialRecord> Map<String, List<OfficialItemFrameDTO>> index(OfficialMainRepository<T> source) {
        return warframeDatasetCache.snapshot(WarframeDatasetCacheNames.official(source.domain()), FRAME_VIEW, () -> {
            Specification<T> enabled = source.preferredEnabled();
            List<OfficialItemFrameDTO> rows =
                source.findBy(enabled, query -> query.as(OfficialItemFrameDTO.class).all());
            return Map.copyOf(rows.stream().filter(row -> row.iconUrl() != null && row.rarity() != null)
                .collect(Collectors.groupingBy(OfficialItemFrameDTO::iconUrl, Collectors.toUnmodifiableList())));
        });
    }

    /** 市场只采纳交易目录明确关联的版本，不按强化上限猜测。 */
    @Override
    public WarframeMarketArtDTO marketFrames() {
        return warframeDatasetCache.snapshot(WarframeDatasetCacheNames.official(officialMarketItemRepository.domain()),
            FRAME_VIEW, () -> {
                List<OfficialMarketFrameDTO> rows = officialMarketItemRepository.findBy(
                    officialMarketItemRepository.preferredEnabled()
                        .and((root, query, builder) -> builder.isNotNull(root.get("gameRef"))),
                    query -> query.as(OfficialMarketFrameDTO.class).all());
                Map<String, OfficialMarketFrameDTO> listings =
                    rows.stream().collect(Collectors.groupingBy(OfficialMarketFrameDTO::gameRef)).entrySet().stream()
                        .filter(entry -> entry.getValue().size() == 1)
                        .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, entry -> entry.getValue().getFirst()));
                // 反向关联有歧义时保留空值，让渲染层跳过该图。
                Map<String,
                    String> originals = listings.values().stream()
                        .filter(row -> row.iconUrl() != null && row.gameItemIconUrl() != null
                            && row.gameItemIconUrl().startsWith("https://"))
                        .collect(Collectors.toUnmodifiableMap(OfficialMarketFrameDTO::iconUrl,
                            OfficialMarketFrameDTO::gameItemIconUrl, (left, right) -> left.equals(right) ? left : ""));
                return new WarframeMarketArtDTO(listings, originals);
            });
    }

}
