package com.nnm.bot.warframe.persistent.official.service.upgrades.impl;

import com.nnm.bot.warframe.constant.WarframeDatasetCacheNames;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialRecordReadService;
import com.nnm.bot.warframe.persistent.official.service.upgrades.WarframeRivenCatalogService;
import com.nnm.bot.warframe.runtime.cache.dataset.WarframeDatasetCache;
import jakarta.annotation.Resource;
import java.util.List;
import org.springframework.stereotype.Service;

/** 按独立版本加载紫卡目录，避免每次分析重复展开相同的词条与类别子表。 */
@Service
public class WarframeRivenCatalogServiceImpl implements WarframeRivenCatalogService {
    /** 完整树读取保持原有的只读事务。 */
    @Resource
    private WarframeOfficialRecordReadService warframeOfficialRecordReadService;
    /** 按数据集版本刷新，返回对象仅用于读取。 */
    @Resource
    private WarframeDatasetCache warframeDatasetCache;

    /** {@inheritDoc} */
    @Override
    public List<WarframeOfficialRecordReadDTO> attributes() {
        return catalog(WarframeOfficialDataDomain.RIVEN_ATTRIBUTE);
    }

    /** {@inheritDoc} */
    @Override
    public List<WarframeOfficialRecordReadDTO> definitions() {
        return catalog(WarframeOfficialDataDomain.RIVEN_DEFINITION);
    }

    /** {@inheritDoc} */
    @Override
    public List<WarframeOfficialRecordReadDTO> weapons() {
        return catalog(WarframeOfficialDataDomain.RIVEN_WEAPON);
    }

    /** 数据集单独失效，不在快照内混入社区映射或行情。 */
    private List<WarframeOfficialRecordReadDTO> catalog(WarframeOfficialDataDomain domain) {
        return warframeDatasetCache.snapshot(WarframeDatasetCacheNames.official(domain), "riven-catalog",
            () -> List.copyOf(warframeOfficialRecordReadService.records(domain)));
    }
}
