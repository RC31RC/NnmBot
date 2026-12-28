package com.nnm.bot.architecture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nnm.bot.warframe.constant.WarframeCommandCatalog.Category;
import com.nnm.bot.warframe.constant.WarframeDatasetCacheNames;
import com.nnm.bot.warframe.constant.WarframeWikiSection;
import com.nnm.bot.warframe.persistent.curated.pojo.query.reference.WarframeWikiQuery;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.mapper.crafting.OfficialRecipeMapper;
import com.nnm.bot.warframe.persistent.official.mapper.upgrades.OfficialUpgradeMapper;
import com.nnm.bot.warframe.persistent.official.pojo.dto.crafting.OfficialRecipeDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.market.OfficialMarketItemDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.market.WarframeMarketCatalogDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.OfficialDropTableDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.OfficialArcaneDTO;
import com.nnm.bot.warframe.persistent.official.pojo.vo.reference.WarframeCatalogVO.DropVO;
import com.nnm.bot.warframe.persistent.official.pojo.vo.upgrades.WarframeUpgradeVO;
import com.nnm.bot.warframe.persistent.official.service.crafting.impl.WarframeRecipeServiceImpl;
import com.nnm.bot.warframe.persistent.official.service.market.impl.WarframeMarketCatalogServiceImpl;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialRecordReadService;
import com.nnm.bot.warframe.persistent.official.service.record.impl.WarframeOfficialLookupServiceImpl;
import com.nnm.bot.warframe.persistent.official.service.record.impl.WarframeOfficialSelectionServiceImpl;
import com.nnm.bot.warframe.persistent.official.service.reference.impl.WarframeCatalogServiceImpl;
import com.nnm.bot.warframe.runtime.cache.dataset.WarframeDatasetCache;
import com.nnm.bot.warframe.runtime.config.cache.WarframeCacheProperties;
import java.math.BigDecimal;
import java.util.ArrayList;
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

    /** 省略名称分隔符仍能取得原名和效果，不把同名的路径尾段带入详情查询。 */
    @Test
    void resolvesBilingualUpgradeNamesFromPublicFields() {
        WarframeOfficialDataDomain domain = WarframeOfficialDataDomain.ARCANE;
        WarframeOfficialLookupServiceImpl lookup = new WarframeOfficialLookupServiceImpl();
        ReflectionTestUtils.setField(lookup, "warframeOfficialRecordReadService", reader);
        ReflectionTestUtils.setField(lookup, "warframeDatasetCache", cache);
        WarframeCatalogServiceImpl catalog = new WarframeCatalogServiceImpl();
        ReflectionTestUtils.setField(catalog, "warframeOfficialLookupService", lookup);
        ReflectionTestUtils.setField(catalog, "officialUpgradeMapper", new OfficialUpgradeMapper());
        String english = "Arcane Thermodynamic";
        String chinese = "赋能·热学";
        when(reader.names(domain)).thenReturn(List.of(
            new WarframeOfficialNameDTO(1L, "/A", "arcane", english, chinese, null, null, null, null),
            new WarframeOfficialNameDTO(2L, "/赋能热学", "arcane", "Arcane Hot Shot", "赋能·热火", null, null, null, null)));
        when(reader.recordsByIds(domain, List.of(1L))).thenReturn(List.of(new WarframeOfficialRecordReadDTO(1L, domain,
            "/A", null, null, english, chinese, null, null, null, null, null, null, new OfficialArcaneDTO())));
        for (String keyword : List.of("赋能热学", "热学", english)) {
            WarframeWikiQuery query = new WarframeWikiQuery(keyword, 1, WarframeWikiSection.GET_ARCANE, null, null);
            assertThat(catalog.lookup(query).records()).singleElement()
                .isInstanceOfSatisfying(WarframeUpgradeVO.EntryVO.class, entry -> {
                    assertThat(entry.name()).isEqualTo(chinese);
                    assertThat(entry.english()).isEqualTo(english);
                });
        }
        verify(reader).names(domain);
        verify(reader).recordsByIds(domain, List.of(1L));
        verify(reader, never()).records(domain);
    }

    /** 正查既能定位中文来源，也能带上同一来源的英文等级分表，不能串到相近敌人。 */
    @Test
    void includesQualifiedEnemyTablesWithoutMergingOtherSources() {
        WarframeOfficialDataDomain domain = WarframeOfficialDataDomain.DROP_TABLE;
        WarframeCatalogServiceImpl catalog = new WarframeCatalogServiceImpl();
        ReflectionTestUtils.setField(catalog, "warframeOfficialRecordReadService", reader);
        ReflectionTestUtils.setField(catalog, "warframeDatasetCache", cache);
        List<WarframeOfficialNameDTO> names = new ArrayList<>();
        List<WarframeOfficialRecordReadDTO> pools = new ArrayList<>();
        for (String source : List.of("Enemy", "Enemy (Level 0 - 100)", "Enemy Elite (Level 0 - 100)")) {
            OfficialDropTableDTO pool = new OfficialDropTableDTO();
            pool.setSourceNameEn(source);
            pool.setCategory("Mod Drops by Source");
            pool.setSourceDropChancePercent(new BigDecimal("3"));
            if (source.equals("Enemy"))
                pool.setSourceNameZh("测试敌人");
            OfficialDropTableDTO.RewardsDTO reward = new OfficialDropTableDTO.RewardsDTO();
            reward.setItemNameEn("Item");
            reward.setDropChancePercent(BigDecimal.TEN);
            pool.setRewards(List.of(reward));
            long id = names.size() + 1L;
            names.add(new WarframeOfficialNameDTO(id, source, null, null, null, null, null, null, null));
            pools.add(new WarframeOfficialRecordReadDTO(id, domain, source, null, null, null, null, null, null, null,
                null, null, null, pool));
        }
        when(reader.names(domain)).thenReturn(names);
        when(reader.recordsByIds(domain, List.of(1L, 2L, 3L))).thenReturn(pools);
        WarframeWikiQuery query = new WarframeWikiQuery("测试敌人", 1, WarframeWikiSection.GET_SOURCE_DROPS, null, null);
        List<DropVO> drops = catalog.drops(query).records();
        assertThat(drops).extracting(DropVO::sourceEnglish).containsExactly("Enemy", "Enemy (Level 0 - 100)");
        assertThat(drops).allSatisfy(drop -> assertThat(drop.perKillChancePercent()).isEqualByComparingTo("0.3"));
        assertThat(catalog.drops(new WarframeWikiQuery("Item", 1, query.section(), null, null)).total()).isZero();
        verify(reader).names(domain);
        verify(reader).recordsByIds(domain, List.of(1L, 2L, 3L));
    }

    /** MCP 序列化时提供联合概率，同时保持任务奖励、条件不明和缺字段的表原样。 */
    @Test
    void exposesOnlyUnambiguousPerKillPercentages() {
        String mods = "Mod Drops by Source";
        BigDecimal trigger = new BigDecimal("3");
        BigDecimal chance = new BigDecimal("1.61");
        DropVO enemy = new DropVO("物品", null, "敌人", null, mods, null, null, null, chance, trigger, null, null);
        assertThat(new ObjectMapper().valueToTree(enemy).path("perKillChancePercent").decimalValue())
            .isEqualByComparingTo("0.0483");
        assertThat(List.of(
            new DropVO("物品", null, "节点", null, "Mission Rewards", null, null, null, chance, trigger, null, null),
            new DropVO("物品", null, "敌人", null, mods, null, "A", null, chance, trigger, null, null),
            new DropVO("物品", null, "敌人", null, mods, null, null, null, chance, trigger, "custom", null),
            new DropVO("物品", null, "敌人", null, mods, null, null, null, chance, null, null, null)))
            .allSatisfy(drop -> assertThat(drop.perKillChancePercent()).isNull());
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
        assertThat(
            catalog.drops(new WarframeWikiQuery("测试部件", 1, WarframeWikiSection.GET_DROP_SOURCES, null, null)).records())
            .singleElement().satisfies(source -> {
                assertThat(source.source()).isEqualTo("测试节点");
                assertThat(source.dropChancePercent()).isEqualByComparingTo("1");
                assertThat(source.sourceDropChancePercent()).isEqualByComparingTo("10");
            });
        assertThat(catalog
            .drops(new WarframeWikiQuery("component", 1, WarframeWikiSection.GET_DROP_SOURCES, null, null)).records())
            .hasSize(1);
        assertThat(
            catalog.drops(new WarframeWikiQuery("无结果", 1, WarframeWikiSection.GET_DROP_SOURCES, null, null)).records())
            .isEmpty();
        verify(reader).names(domain);
        cache.observe(WarframeDatasetCacheNames.official(domain), 1L);
        catalog.drops(new WarframeWikiQuery("部件", 1, WarframeWikiSection.GET_DROP_SOURCES, null, null));
        assertThat(
            catalog.drops(new WarframeWikiQuery("部件", 1, WarframeWikiSection.GET_DROP_SOURCES, null, null)).records())
            .isEmpty();
        verify(reader).recordsByIds(domain, List.of(1L));
        verify(reader, never()).records(domain);
    }
}
