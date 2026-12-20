package com.nnm.bot.warframe.persistent.official.service.market.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.constant.WarframeDatasetCacheNames;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.mapper.market.WarframeMarketImages;
import com.nnm.bot.warframe.persistent.official.pojo.dto.market.OfficialMarketItemDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.market.WarframeMarketCatalogDTO.ProductDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.market.WarframeMarketCatalogDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.service.market.WarframeMarketCatalogService;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialRecordReadService;
import com.nnm.bot.warframe.runtime.cache.dataset.WarframeDatasetCache;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;

/** 一次读取生成共享目录，动态报价独立刷新。 */
@Service
public class WarframeMarketCatalogServiceImpl implements WarframeMarketCatalogService {
    private static final WarframeOfficialDataDomain MARKET = WarframeOfficialDataDomain.MARKET_ITEM;

    /** 只在首次装载或采纳新版本后读取有效商品。 */
    @Resource
    private WarframeOfficialRecordReadService warframeOfficialRecordReadService;
    /** 与采纳和自维护操作共享版本失效通知。 */
    @Resource
    private WarframeDatasetCache warframeDatasetCache;

    /** {@inheritDoc} */
    @Override
    public WarframeMarketCatalogDTO current() {
        return warframeDatasetCache.snapshot(WarframeDatasetCacheNames.official(MARKET), "market-catalog", () -> {
            List<ProductDTO> products = new ArrayList<>();
            Map<String, ProductDTO> byId = new HashMap<>();
            for (WarframeOfficialRecordReadDTO record : warframeOfficialRecordReadService.records(MARKET)) {
                if (!(record.data() instanceof OfficialMarketItemDTO item))
                    continue;
                ProductDTO product = new ProductDTO(item.getSlug(),
                    CharSequenceUtil.firstNonBlank(record.localizedName(), record.officialName(), item.getSlug()),
                    CharSequenceUtil.firstNonBlank(record.officialName(), item.getNameEn()),
                    WarframeMarketImages.adoptedIcon(item), item.getGameItemUniqueName(),
                    Set.copyOf(CollUtil.emptyIfNull(item.getTags())),
                    List.copyOf(CollUtil.emptyIfNull(item.getSubtypes())), item.getMaxRank());
                products.add(product);
                if (CharSequenceUtil.isNotBlank(item.getId()))
                    byId.put(item.getId(), product);
            }
            return new WarframeMarketCatalogDTO(List.copyOf(products), Map.copyOf(byId));
        });
    }
}
