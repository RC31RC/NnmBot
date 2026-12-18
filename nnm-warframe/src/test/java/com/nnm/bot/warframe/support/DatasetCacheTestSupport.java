package com.nnm.bot.warframe.support;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeCommunityCatalogService;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameDTO;
import com.nnm.bot.warframe.persistent.official.service.market.impl.WarframeMarketCatalogServiceImpl;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialRecordReadService;
import com.nnm.bot.warframe.persistent.official.service.record.impl.WarframeOfficialLookupServiceImpl;
import com.nnm.bot.warframe.runtime.cache.dataset.WarframeDatasetCache;
import com.nnm.bot.warframe.runtime.config.cache.WarframeCacheProperties;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.core.task.support.TaskExecutorAdapter;
import org.springframework.test.util.ReflectionTestUtils;

public final class DatasetCacheTestSupport {
    private DatasetCacheTestSupport() {}

    public static WarframeDatasetCache cache() {
        com.nnm.bot.warframe.runtime.cache.dataset.WarframeDatasetCache cache = new WarframeDatasetCache();
        ReflectionTestUtils.setField(cache, "cacheManager", new ConcurrentMapCacheManager());
        ReflectionTestUtils.setField(cache, "warframeCacheProperties", new WarframeCacheProperties());
        ReflectionTestUtils.setField(cache, "asyncTaskExecutor", new TaskExecutorAdapter(Runnable::run));
        return cache;
    }

    /** 使用真实市场目录投影及独立版本缓存。 */
    public static WarframeMarketCatalogServiceImpl marketCatalog(WarframeOfficialRecordReadService read) {
        WarframeMarketCatalogServiceImpl service = new WarframeMarketCatalogServiceImpl();
        ReflectionTestUtils.setField(service, "warframeOfficialRecordReadService", read);
        ReflectionTestUtils.setField(service, "warframeDatasetCache", cache());
        return service;
    }

    public static WarframeOfficialLookupServiceImpl lookup(WarframeOfficialRecordReadService read) {
        lenient().when(read.names(any())).thenAnswer(call -> {
            Object domain = call.getArgument(0);
            java.util.List<
                com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO> rows =
                    read.records((com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain)domain);
            return rows.stream()
                .map(row -> new WarframeOfficialNameDTO(row.databaseId(), row.bkey(), row.domainCode(),
                    row.officialName(), row.localizedName(), row.parentName(), row.productCategory(), row.wikiSlug(),
                    row.marketSlug()))
                .toList();
        });
        com.nnm.bot.warframe.persistent.official.service.record.impl.WarframeOfficialLookupServiceImpl lookup =
            new WarframeOfficialLookupServiceImpl();
        ReflectionTestUtils.setField(lookup, "warframeOfficialRecordReadService", read);
        ReflectionTestUtils.setField(lookup, "warframeDatasetCache", cache());
        return lookup;
    }

    public static void communityTargets(WarframeCommunityCatalogService community) {
        lenient().when(community.aliasTargets()).thenAnswer(call -> {
            Map<String, List<String>> result = new LinkedHashMap<>();
            community.aliases().forEach(row -> result
                .computeIfAbsent(WarframeNameNormalizer.item(row.details().aliasName()), ignored -> new ArrayList<>())
                .add(row.details().targetName()));
            return result;
        });
        lenient().when(community.termTargets()).thenAnswer(call -> {
            Map<String, List<String>> result = new LinkedHashMap<>();
            community.terms().forEach(row -> result
                .computeIfAbsent(WarframeNameNormalizer.item(row.details().chineseText()), ignored -> new ArrayList<>())
                .add(row.details().englishText()));
            return result;
        });
    }
}
