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
import com.nnm.bot.warframe.constant.WarframeCatalogSection;
import com.nnm.bot.warframe.persistent.official.pojo.query.reference.WarframeCatalogQuery;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeCommunityCatalogService;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeWikiSearchService;
import com.nnm.bot.warframe.persistent.curated.service.reference.impl.WarframeItemResolverServiceImpl;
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
import com.nnm.bot.warframe.persistent.official.pojo.vo.crafting.WarframeRecipeVO;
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
import com.nnm.bot.warframe.runtime.service.market.impl.WarframeMarketItemMatcherImpl;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.core.task.support.TaskExecutorAdapter;
import org.springframework.test.util.ReflectionTestUtils;

/** 使用真实资料缓存和可计数的存储边界验证查询策略。 */
class QueryReuseTest {
    private final WarframeCommunityCatalogService community = mock(WarframeCommunityCatalogService.class);

    /** 用真实的名称入口验证目录复用和资料域边界，社区快照可以独立切换版本。 */
    private WarframeItemResolverServiceImpl itemResolver() {
        WarframeItemResolverServiceImpl resolver = new WarframeItemResolverServiceImpl();
        ReflectionTestUtils.setField(resolver, "warframeCommunityCatalogService", community);
        ReflectionTestUtils.setField(resolver, "warframeWikiSearchService", mock(WarframeWikiSearchService.class));
        WarframeOfficialLookupServiceImpl lookup = new WarframeOfficialLookupServiceImpl();
        ReflectionTestUtils.setField(lookup, "warframeOfficialRecordReadService", reader);
        ReflectionTestUtils.setField(lookup, "warframeDatasetCache", cache);
        ReflectionTestUtils.setField(resolver, "warframeOfficialLookupService", lookup);
        return resolver;
    }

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

    /** 商品倒排与武器父路径可以独立换版，不保存查询词和跨来源的最终选择。 */
    @Test
    void marketVariantsReuseNamesAndTrackOfficialChanges() {
        WarframeOfficialLookupServiceImpl lookup = new WarframeOfficialLookupServiceImpl();
        ReflectionTestUtils.setField(lookup, "warframeOfficialRecordReadService", reader);
        ReflectionTestUtils.setField(lookup, "warframeDatasetCache", cache);
        WarframeItemResolverServiceImpl resolver = itemResolver();
        ReflectionTestUtils.setField(resolver, "warframeOfficialLookupService", lookup);
        WarframeMarketItemMatcherImpl matcher = new WarframeMarketItemMatcherImpl();
        ReflectionTestUtils.setField(matcher, "warframeOfficialLookupService", lookup);
        ReflectionTestUtils.setField(matcher, "warframeItemResolverService", resolver);
        ReflectionTestUtils.setField(matcher, "warframeDatasetCache", cache);
        WarframeOfficialDataDomain weapon = WarframeOfficialDataDomain.WEAPON;
        WarframeOfficialDataDomain market = WarframeOfficialDataDomain.MARKET_ITEM;
        WarframeOfficialNameDTO base =
            new WarframeOfficialNameDTO(1L, "/Base", weapon.domainCode(), "Gorgon", "蛇发女妖", null, null, null, null);
        WarframeOfficialNameDTO variant = new WarframeOfficialNameDTO(2L, "/Variant", weapon.domainCode(),
            "Gorgon Wraith", "蛇发女妖·亡魂", "/Base", null, null, null);
        when(reader.names(weapon)).thenReturn(List.of(base, variant)).thenReturn(List.of(base));
        when(reader.names(market)).thenReturn(List.of(
            new WarframeOfficialNameDTO(3L, "gorgon_wraith_set", market.domainCode(), "Gorgon Wraith Set", null, null,
                null, null, "gorgon_wraith_set"),
            new WarframeOfficialNameDTO(4L, "mirage_prime_neuroptics_blueprint", market.domainCode(),
                "Mirage Prime Neuroptics Blueprint", "Mirage Prime 头部神经光元蓝图", null, null, null,
                "mirage_prime_neuroptics_blueprint")));
        when(community.aliasTargets()).thenReturn(Map.of("简称", List.of("Gorgon"), "小丑", List.of("Mirage")));
        for (String input : List.of("小丑的头", "小丑P的头部", "小丑p头", "Mirage 的头部蓝图"))
            assertThat(matcher.match(input)).as(input).extracting(match -> match.productSlug())
                .containsExactly("mirage_prime_neuroptics_blueprint");
        assertThat(matcher.match("简称")).extracting(match -> match.item().marketSlug())
            .containsExactly("gorgon_wraith_set");
        assertThat(matcher.match("亡魂简称")).hasSize(1);
        assertThat(matcher.match("简称 亡魂")).hasSize(1);
        assertThat(matcher.match("蛇发女妖")).hasSize(1);
        verify(reader).names(weapon);
        cache.observe(WarframeDatasetCacheNames.official(weapon), 1L);
        // 在快照入口触发一次重建，旧快照仍可供本次读取，之后的匹配应只采用新版关系。
        assertThat(lookup.nameIndex(weapon).items()).hasSize(2);
        assertThat(matcher.match("简称")).isEmpty();
        assertThat(matcher.match("亡魂简称")).isEmpty();
        verify(reader, times(2)).names(weapon);
        verify(reader).names(market);
        verify(reader, never()).records(weapon);
    }

    /** 关键词仅命中两条记录，空结果和重复搜索均不再加载完整详情。 */
    @Test
    void keywordSearchLoadsOnlyMatchingIdsAndPreservesKeyOrder() {
        WarframeOfficialDataDomain domain = WarframeOfficialDataDomain.WEAPON;
        WarframeOfficialLookupServiceImpl lookup = new WarframeOfficialLookupServiceImpl();
        ReflectionTestUtils.setField(lookup, "warframeOfficialRecordReadService", reader);
        ReflectionTestUtils.setField(lookup, "warframeDatasetCache", cache);
        WarframeOfficialSelectionServiceImpl selection = new WarframeOfficialSelectionServiceImpl();
        ReflectionTestUtils.setField(selection, "warframeItemResolverService", itemResolver());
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
        when(community.aliasTargets()).thenReturn(Map.of("简称", List.of("冰松")));
        assertThat(selection.find(Category.WEAPON, "简称")).extracting(WarframeOfficialRecordReadDTO::databaseId)
            .containsExactly(1L);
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
        ReflectionTestUtils.setField(recipes, "warframeWikiSearchService", mock(WarframeWikiSearchService.class));
        ReflectionTestUtils.setField(recipes, "warframeItemResolverService", itemResolver());
        ReflectionTestUtils.setField(recipes, "warframeOfficialRecordReadService", reader);
        ReflectionTestUtils.setField(recipes, "warframeDatasetCache", cache);
        ReflectionTestUtils.setField(recipes, "officialRecipeMapper", new OfficialRecipeMapper());
        OfficialRecipeDTO recipe = new OfficialRecipeDTO();
        recipe.setResultItemNameZh("冰松");
        recipe.setRecipeKind("standard");
        WarframeOfficialDataDomain domain = WarframeOfficialDataDomain.RECIPE;
        when(reader.records(domain)).thenReturn(List.of(new WarframeOfficialRecordReadDTO(1L, domain, "/recipe", null,
            null, "Blueprint", "蓝图", null, null, null, null, null, null, recipe)));
        when(community.aliasTargets()).thenReturn(Map.of("测试别名", List.of("冰松")));
        assertThat(recipes.find("测试别名", "standard")).hasSize(1);
        when(community.aliasTargets()).thenReturn(Map.of("测试别名", List.of("不存在")));
        assertThat(recipes.find("测试别名", "standard")).isEmpty();
        assertThat(recipes.find("冰松", "standard")).hasSize(1);
        assertThat(recipes.find("蓝图", null)).hasSize(1);
        assertThat(recipes.find("冰松", "dojo")).isEmpty();
        verify(reader).records(domain);
        verify(reader).records(WarframeOfficialDataDomain.DOJO_RECIPE);
    }

    /** 正式产物只展开材料键直接引用的同系列部件，不能混入外观、材料本身或其他版本。 */
    @Test
    void keepsRecipeFamiliesAndSpecificPartsSeparate() {
        WarframeRecipeServiceImpl recipes = new WarframeRecipeServiceImpl();
        ReflectionTestUtils.setField(recipes, "warframeItemResolverService", itemResolver());
        ReflectionTestUtils.setField(recipes, "warframeWikiSearchService", mock(WarframeWikiSearchService.class));
        ReflectionTestUtils.setField(recipes, "warframeOfficialRecordReadService", reader);
        ReflectionTestUtils.setField(recipes, "warframeDatasetCache", cache);
        ReflectionTestUtils.setField(recipes, "officialRecipeMapper", new OfficialRecipeMapper());
        when(community.aliasTargets()).thenReturn(Map.of("小丑", List.of("Mirage")));
        WarframeOfficialDataDomain domain = WarframeOfficialDataDomain.RECIPE;
        when(reader.records(domain)).thenReturn(List.of(recipe(1L, "Mirage", List.of("part", "helmet", "material")),
            recipe(2L, "Mirage 系统", List.of()), recipe(3L, "Mirage 头部神经光元", List.of()), recipe(4L, "通用材料", List.of()),
            recipe(5L, "Mirage Prime", List.of()), recipe(6L, "Mirage 外观", List.of())));
        assertThat(recipes.find("小丑", null)).extracting(WarframeRecipeVO.EntryVO::productName).containsExactly("Mirage",
            "Mirage 系统", "Mirage 头部神经光元");
        assertThat(recipes.find("小仇", null)).extracting(WarframeRecipeVO.EntryVO::productName).containsExactly("Mirage",
            "Mirage 系统", "Mirage 头部神经光元");
        assertThat(recipes.find("小丑系统", null)).extracting(WarframeRecipeVO.EntryVO::productName)
            .containsExactly("Mirage 系统");
        assertThat(recipes.find("小丑 头部", null)).extracting(WarframeRecipeVO.EntryVO::productName)
            .containsExactly("Mirage 头部神经光元");
        assertThat(recipes.find("小丑P", null)).extracting(WarframeRecipeVO.EntryVO::productName)
            .containsExactly("Mirage Prime");
        assertThat(recipes.find("小丑 P 系统", null)).isEmpty();
        verify(reader).records(domain);
        verify(reader).records(WarframeOfficialDataDomain.DOJO_RECIPE);
    }

    /** 构造带独立产物键和材料引用的配方。 */
    private static WarframeOfficialRecordReadDTO recipe(long id, String label, List<String> components) {
        OfficialRecipeDTO recipe = new OfficialRecipeDTO();
        recipe.setResultItemNameZh(label);
        recipe.setResultType(switch ((int)id) {
            case 2 -> "part";
            case 3 -> "helmet";
            case 4 -> "material";
            default -> "product-" + id;
        });
        recipe.setIngredients(components.stream().map(key -> {
            OfficialRecipeDTO.IngredientsDTO ingredient = new OfficialRecipeDTO.IngredientsDTO();
            ingredient.setItemType(key);
            return ingredient;
        }).toList());
        return new WarframeOfficialRecordReadDTO(id, WarframeOfficialDataDomain.RECIPE, "recipe-" + id, null, null,
            null, label + "蓝图", null, null, null, null, null, null, recipe);
    }

    /** 只查指定资料域，别名表变更无需重载官方目录。路径尾段不能作为装备别名。 */
    @Test
    void usesScopedAliasCandidatesWithoutOpeningOtherCatalogs() {
        WarframeOfficialDataDomain domain = WarframeOfficialDataDomain.WARFRAME;
        WarframeOfficialLookupServiceImpl lookup = new WarframeOfficialLookupServiceImpl();
        ReflectionTestUtils.setField(lookup, "warframeOfficialRecordReadService", reader);
        ReflectionTestUtils.setField(lookup, "warframeDatasetCache", cache);
        WarframeItemResolverServiceImpl resolver = itemResolver();
        ReflectionTestUtils.setField(resolver, "warframeOfficialLookupService", lookup);
        when(reader.names(domain)).thenReturn(
            List.of(new WarframeOfficialNameDTO(1L, "/Mirage", "WARFRAME", "Other", "其他", null, null, null, null),
                new WarframeOfficialNameDTO(2L, "/Frame", "WARFRAME", "Mirage", "Mirage", null, null, null, null),
                new WarframeOfficialNameDTO(3L, "/Prime", "WARFRAME", "Mirage Prime", null, null, null, null, null)));
        when(community.aliasTargets())
            .thenReturn(Map.of("小丑", List.of("Mirage"), "同名", List.of("Mirage", "Mirage Prime", "外域武器")));
        List<WarframeOfficialDataDomain> domains = List.of(domain);
        for (String text : List.of("小丑", "小仇", " Mirage ", "Ｍｉｒａｇｅ"))
            assertThat(resolver.searchNames(text, domains)).extracting(WarframeOfficialNameDTO::databaseId)
                .containsExactly(2L);
        for (String text : List.of("小丑P", "小仇P", "小丑 Prime", "小丑Prime"))
            assertThat(resolver.searchNames(text, domains)).extracting(WarframeOfficialNameDTO::databaseId)
                .containsExactly(3L);
        assertThat(resolver.searchNames("同名", domains)).extracting(WarframeOfficialNameDTO::databaseId)
            .containsExactly(2L, 3L);
        assertThat(resolver.searchNames("小丑系统", domains)).isEmpty();
        assertThat(resolver.searchNames("/Frame", domains)).isEmpty();
        when(community.aliasTargets()).thenReturn(Map.of("小丑", List.of("Other")));
        for (String input : List.of("小丑", "小仇"))
            assertThat(resolver.searchNames(input, domains)).extracting(WarframeOfficialNameDTO::databaseId)
                .containsExactly(1L);
        verify(reader).names(domain);
        verify(reader, never()).names(WarframeOfficialDataDomain.WEAPON);
        verify(reader, never()).names(WarframeOfficialDataDomain.ITEM_LOCALIZATION);
        verify(community, never()).termTargets();
    }

    /** 省略名称分隔符仍能取得原名和效果，不把同名的路径尾段带入详情查询。 */
    @Test
    void resolvesBilingualUpgradeNamesFromPublicFields() {
        WarframeOfficialDataDomain domain = WarframeOfficialDataDomain.ARCANE;
        WarframeOfficialLookupServiceImpl lookup = new WarframeOfficialLookupServiceImpl();
        ReflectionTestUtils.setField(lookup, "warframeOfficialRecordReadService", reader);
        ReflectionTestUtils.setField(lookup, "warframeDatasetCache", cache);
        WarframeCatalogServiceImpl catalog = new WarframeCatalogServiceImpl();
        WarframeItemResolverServiceImpl resolver = itemResolver();
        ReflectionTestUtils.setField(resolver, "warframeOfficialLookupService", lookup);
        ReflectionTestUtils.setField(catalog, "warframeItemResolverService", resolver);
        ReflectionTestUtils.setField(catalog, "warframeOfficialLookupService", lookup);
        ReflectionTestUtils.setField(catalog, "officialUpgradeMapper", new OfficialUpgradeMapper());
        String english = "Arcane Thermodynamic";
        String chinese = "赋能·热学";
        when(reader.names(domain)).thenReturn(List.of(
            new WarframeOfficialNameDTO(1L, "/A", "arcane", english, chinese, null, null, null, null),
            new WarframeOfficialNameDTO(2L, "/赋能热学", "arcane", "Arcane Hot Shot", "赋能·热火", null, null, null, null)));
        when(reader.recordsByIds(domain, List.of(1L))).thenReturn(List.of(new WarframeOfficialRecordReadDTO(1L, domain,
            "/A", null, null, english, chinese, null, null, null, null, null, null, new OfficialArcaneDTO())));
        for (String keyword : List.of("赋能热学", "热学", "热雪", english)) {
            WarframeCatalogQuery query =
                new WarframeCatalogQuery(keyword, 1, WarframeCatalogSection.GET_ARCANE, null, null);
            assertThat(catalog.lookup(query).records()).singleElement()
                .isInstanceOfSatisfying(WarframeUpgradeVO.EntryVO.class, entry -> {
                    assertThat(entry.name()).isEqualTo(chinese);
                    assertThat(entry.english()).isEqualTo(english);
                });
        }
        verify(reader, never()).names(WarframeOfficialDataDomain.WARFRAME);
        verify(reader, never()).names(WarframeOfficialDataDomain.ITEM_LOCALIZATION);
        verify(reader).names(domain);
        verify(reader).recordsByIds(domain, List.of(1L));
        verify(reader, never()).records(domain);
    }

    /** 正查既能定位中文来源，也能带上同一来源的英文等级分表，不能串到相近敌人。 */
    @Test
    void includesQualifiedEnemyTablesWithoutMergingOtherSources() {
        WarframeOfficialDataDomain domain = WarframeOfficialDataDomain.DROP_TABLE;
        WarframeCatalogServiceImpl catalog = new WarframeCatalogServiceImpl();
        ReflectionTestUtils.setField(catalog, "warframeItemResolverService", itemResolver());
        ReflectionTestUtils.setField(catalog, "warframeWikiSearchService", mock(WarframeWikiSearchService.class));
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
        WarframeCatalogQuery query =
            new WarframeCatalogQuery("测试敌人", 1, WarframeCatalogSection.GET_SOURCE_DROPS, null, null);
        List<DropVO> drops = catalog.drops(query).records();
        assertThat(drops).extracting(DropVO::sourceEnglish).containsExactly("Enemy", "Enemy (Level 0 - 100)");
        assertThat(drops).allSatisfy(drop -> assertThat(drop.perKillChancePercent()).isEqualByComparingTo("0.3"));
        when(community.aliasTargets()).thenReturn(Map.of("怪物", List.of("测试敌人")));
        assertThat(catalog.drops(new WarframeCatalogQuery("怪物", 1, query.section(), null, null)).records())
            .containsExactlyElementsOf(drops);
        assertThat(catalog.drops(new WarframeCatalogQuery("Item", 1, query.section(), null, null)).total()).isZero();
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
        ReflectionTestUtils.setField(catalog, "warframeItemResolverService", itemResolver());
        ReflectionTestUtils.setField(catalog, "warframeWikiSearchService", mock(WarframeWikiSearchService.class));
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
        assertThat(catalog
            .drops(new WarframeCatalogQuery("测试部件", 1, WarframeCatalogSection.GET_DROP_SOURCES, null, null)).records())
            .singleElement().satisfies(source -> {
                assertThat(source.source()).isEqualTo("测试节点");
                assertThat(source.dropChancePercent()).isEqualByComparingTo("1");
                assertThat(source.sourceDropChancePercent()).isEqualByComparingTo("10");
            });
        WarframeCatalogQuery alias =
            new WarframeCatalogQuery("简称", 1, WarframeCatalogSection.GET_DROP_SOURCES, null, null);
        when(community.aliasTargets()).thenReturn(Map.of("简称", List.of("测试部件", "Component")));
        assertThat(catalog.drops(alias).total()).isEqualTo(1);
        when(community.aliasTargets()).thenReturn(Map.of("简称", List.of("测试节点")));
        assertThat(catalog.drops(alias).total()).isZero();
        assertThat(
            catalog.drops(new WarframeCatalogQuery("component", 1, WarframeCatalogSection.GET_DROP_SOURCES, null, null))
                .records())
            .hasSize(1);
        assertThat(catalog
            .drops(new WarframeCatalogQuery("无结果", 1, WarframeCatalogSection.GET_DROP_SOURCES, null, null)).records())
            .isEmpty();
        verify(reader).names(domain);
        cache.observe(WarframeDatasetCacheNames.official(domain), 1L);
        catalog.drops(new WarframeCatalogQuery("部件", 1, WarframeCatalogSection.GET_DROP_SOURCES, null, null));
        assertThat(catalog.drops(new WarframeCatalogQuery("部件", 1, WarframeCatalogSection.GET_DROP_SOURCES, null, null))
            .records()).isEmpty();
        verify(reader).recordsByIds(domain, List.of(1L));
        verify(reader, never()).records(domain);
    }
}
