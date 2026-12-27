package com.nnm.bot.architecture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.nnm.bot.warframe.constant.WarframeCommandCatalog.Category;
import com.nnm.bot.warframe.constant.WarframeDatasetCacheNames;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.mapper.crafting.OfficialRecipeMapper;
import com.nnm.bot.warframe.persistent.official.pojo.dto.crafting.OfficialRecipeDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.market.OfficialMarketItemDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.market.WarframeMarketCatalogDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.OfficialDropTableDTO;
import com.nnm.bot.warframe.persistent.official.service.crafting.impl.WarframeRecipeServiceImpl;
import com.nnm.bot.warframe.persistent.official.service.market.impl.WarframeMarketCatalogServiceImpl;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialRecordReadService;
import com.nnm.bot.warframe.persistent.official.service.record.impl.WarframeOfficialLookupServiceImpl;
import com.nnm.bot.warframe.persistent.official.service.record.impl.WarframeOfficialSelectionServiceImpl;
import com.nnm.bot.warframe.persistent.official.service.reference.impl.WarframeCatalogServiceImpl;
import com.nnm.bot.warframe.runtime.cache.dataset.WarframeDatasetCache;
import com.nnm.bot.warframe.runtime.config.cache.WarframeCacheProperties;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.core.task.support.TaskExecutorAdapter;
import org.springframework.test.util.ReflectionTestUtils;

/** 使用真实资料缓存和可计数的存储边界验证查询策略。 */
class QueryReuseTest {
    private final WarframeOfficialRecordReadService reader = mock(WarframeOfficialRecordReadService.class);
    private final WarframeDatasetCache cache = new WarframeDatasetCache();

    /** 在测试线程完成重建，精确检查旧快照和新快照的交接。 */
    @BeforeEach
    void configureCache() {
        ReflectionTestUtils.setField(cache, "cacheManager", new ConcurrentMapCacheManager());
        ReflectionTestUtils.setField(cache, "warframeCacheProperties", new WarframeCacheProperties());
        ReflectionTestUtils.setField(cache, "asyncTaskExecutor", new TaskExecutorAdapter(Runnable::run));
    }

    /** 市场目录按 ID 取名和按商品列表排行只读取一次，采纳后再读一次。 */
    @Test
    void marketConsumersShareOneLoadPerVersion() {
        WarframeOfficialDataDomain domain = WarframeOfficialDataDomain.MARKET_ITEM;
        WarframeMarketCatalogServiceImpl catalog = new WarframeMarketCatalogServiceImpl();
        ReflectionTestUtils.setField(catalog, "warframeOfficialRecordReadService", reader);
        ReflectionTestUtils.setField(catalog, "warframeDatasetCache", cache);
        OfficialMarketItemDTO item = new OfficialMarketItemDTO();
        item.setId("id");
        item.setSlug("part");
        WarframeOfficialRecordReadDTO row = new WarframeOfficialRecordReadDTO(1L, domain, "part", null, null, "Part",
            "部件", null, null, null, null, null, null, item);
        when(reader.records(domain)).thenReturn(List.of(row)).thenReturn(List.of());
        WarframeMarketCatalogDTO original = catalog.current();
        assertThat(original.products()).hasSize(1);
        assertThat(catalog.current().byId().get("id")).isSameAs(original.products().getFirst());
        verify(reader).records(domain);
        cache.observe(WarframeDatasetCacheNames.official(domain), 1L);
        assertThat(catalog.current()).isSameAs(original);
        assertThat(catalog.current().byId()).isEmpty();
        verify(reader, times(2)).records(domain);
    }

    /** 关键词仅命中两条记录，空结果和重复搜索均不再加载完整详情。 */
    @Test
    void keywordSearchLoadsOnlyMatchingIdsAndPreservesKeyOrder() {
        WarframeOfficialDataDomain domain = WarframeOfficialDataDomain.WEAPON;
        WarframeOfficialLookupServiceImpl lookup = new WarframeOfficialLookupServiceImpl();
        ReflectionTestUtils.setField(lookup, "warframeOfficialRecordReadService", reader);
        ReflectionTestUtils.setField(lookup, "warframeDatasetCache", cache);
        WarframeOfficialSelectionServiceImpl selection = new WarframeOfficialSelectionServiceImpl();
        ReflectionTestUtils.setField(selection, "warframeOfficialLookupService", lookup);
        ReflectionTestUtils.setField(selection, "warframeOfficialRecordReadService", reader);
        when(reader.names(domain))
            .thenReturn(List.of(new WarframeOfficialNameDTO(1L, "/Z", "weapon", "One", "冰松", null, null, null, null),
                new WarframeOfficialNameDTO(2L, "/B", "weapon", "Two", "伯斯顿", null, null, null, null),
                new WarframeOfficialNameDTO(3L, "/A", "weapon", "Three", "冰松 Prime", null, null, null, null)));
        when(reader.recordsByIds(domain, List.of(1L, 3L))).thenReturn(List.of(
            new WarframeOfficialRecordReadDTO(1L, domain, "/Z", null, null, "One", "冰松", null, null, null, null, null,
                null, null),
            new WarframeOfficialRecordReadDTO(3L, domain, "/A", null, null, "Three", "冰松 Prime", null, null, null, null,
                null, null, null)));
        assertThat(selection.find(Category.WEAPON, " 冰松 ")).extracting(WarframeOfficialRecordReadDTO::databaseId)
            .containsExactly(3L, 1L);
        assertThat(selection.find(Category.WEAPON, "one")).hasSize(1);
        assertThat(selection.find(Category.WEAPON, "未收录")).isEmpty();
        verify(reader).names(domain);
        verify(reader).recordsByIds(domain, List.of(1L, 3L));
        verify(reader, never()).records(domain);
    }

    /** 配方标题不含产物名时也能命中，翻页和切换筛选条件不重复读取材料。 */
    @Test
    void recipeSearchReusesBothCatalogsAndIncludesProductNames() {
        WarframeRecipeServiceImpl recipes = new WarframeRecipeServiceImpl();
        ReflectionTestUtils.setField(recipes, "warframeOfficialRecordReadService", reader);
        ReflectionTestUtils.setField(recipes, "warframeDatasetCache", cache);
        ReflectionTestUtils.setField(recipes, "officialRecipeMapper", new OfficialRecipeMapper());
        OfficialRecipeDTO recipe = new OfficialRecipeDTO();
        recipe.setResultItemNameZh("冰松");
        recipe.setRecipeKind("standard");
        WarframeOfficialDataDomain domain = WarframeOfficialDataDomain.RECIPE;
        when(reader.records(domain)).thenReturn(List.of(new WarframeOfficialRecordReadDTO(1L, domain, "/recipe", null,
            null, "Blueprint", "蓝图", null, null, null, null, null, null, recipe)));
        assertThat(recipes.find("冰松", "standard")).hasSize(1);
        assertThat(recipes.find("蓝图", null)).hasSize(1);
        assertThat(recipes.find("冰松", "dojo")).isEmpty();
        verify(reader).records(domain);
        verify(reader).records(WarframeOfficialDataDomain.DOJO_RECIPE);
    }

    /** 多个关键词共用同一批奖池，来源概率和物品概率分开，推进版本后不保留旧结果。 */
    @Test
    void reusesDropSourcesUntilDatasetChanges() {
        WarframeOfficialDataDomain domain = WarframeOfficialDataDomain.DROP_TABLE;
        WarframeCatalogServiceImpl catalog = new WarframeCatalogServiceImpl();
        ReflectionTestUtils.setField(catalog, "warframeOfficialRecordReadService", reader);
        ReflectionTestUtils.setField(catalog, "warframeDatasetCache", cache);
        OfficialDropTableDTO pool = new OfficialDropTableDTO();
        pool.setSourceNameZh("测试节点");
        pool.setSourceDropChancePercent(BigDecimal.TEN);
        OfficialDropTableDTO.RewardsDTO reward = new OfficialDropTableDTO.RewardsDTO();
        reward.setItemNameZh("测试部件");
        reward.setItemNameEn("Component");
        reward.setDropChancePercent(BigDecimal.ONE);
        pool.setRewards(List.of(reward));
        WarframeOfficialNameDTO name =
            new WarframeOfficialNameDTO(1L, "pool", null, null, null, null, null, null, null);
        WarframeOfficialRecordReadDTO row = new WarframeOfficialRecordReadDTO(1L, domain, "pool", null, null, null,
            null, null, null, null, null, null, null, pool);
        when(reader.names(domain)).thenReturn(List.of(name)).thenReturn(List.of());
        when(reader.recordsByIds(domain, List.of(1L))).thenReturn(List.of(row));
        assertThat(catalog.drops("测试部件", 1).records()).singleElement().satisfies(source -> {
            assertThat(source.source()).isEqualTo("测试节点");
            assertThat(source.dropChancePercent()).isEqualByComparingTo("1");
            assertThat(source.sourceDropChancePercent()).isEqualByComparingTo("10");
        });
        assertThat(catalog.drops("component", 1).records()).hasSize(1);
        assertThat(catalog.drops("无结果", 1).records()).isEmpty();
        verify(reader).names(domain);
        cache.observe(WarframeDatasetCacheNames.official(domain), 1L);
        catalog.drops("部件", 1);
        assertThat(catalog.drops("部件", 1).records()).isEmpty();
        verify(reader).recordsByIds(domain, List.of(1L));
        verify(reader, never()).records(domain);
    }
}
