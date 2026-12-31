package com.nnm.bot.warframe.persistent.official.service.crafting.impl;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.constant.WarframeDatasetCacheNames;
import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeItemNameDTO;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeItemResolverService;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeWikiSearchService;
import com.nnm.bot.warframe.persistent.official.cache.record.OfficialNameDirectory;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.mapper.crafting.OfficialRecipeMapper;
import com.nnm.bot.warframe.persistent.official.pojo.dto.crafting.OfficialRecipeDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.pojo.vo.crafting.WarframeRecipeVO;
import com.nnm.bot.warframe.persistent.official.service.crafting.WarframeRecipeService;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialRecordReadService;
import com.nnm.bot.warframe.runtime.cache.dataset.DatasetSnapshotMetrics;
import com.nnm.bot.warframe.runtime.cache.dataset.WarframeDatasetCache;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;

/** 按配方或产物名称查询普通与道场制作材料。 */
@Service
public class WarframeRecipeServiceImpl implements WarframeRecipeService {
    private static final String RECIPE_VIEW = "recipe-view";

    /** 只展开本次输入，别名变更无需重建官方配方。 */
    @Resource
    private WarframeItemResolverService warframeItemResolverService;
    /** 物品别名缺失时，复核受管术语是否精确对应真实产物。 */
    @Resource
    private WarframeWikiSearchService warframeWikiSearchService;
    /** 固定字段到展示对象的具体映射。 */
    @Resource
    private OfficialRecipeMapper officialRecipeMapper;
    /** 普通配方和道场配方各自按数据集版本刷新。 */
    @Resource
    private WarframeDatasetCache warframeDatasetCache;
    /** 仅在生成配方快照时加载明细和材料。 */
    @Resource
    private WarframeOfficialRecordReadService warframeOfficialRecordReadService;

    /**
     * 按给定业务条件查询制作配方。
     *
     * @param keyword 筛选使用的关键词。
     * @param kind 字段在当前记录中的实际类型。
     * @return 单个配方及材料的展示条目组成的列表。
     */
    @Override
    public List<WarframeRecipeVO.EntryVO> find(String keyword, String kind) {
        WarframeItemNameDTO name = warframeItemResolverService.resolveName(keyword);
        List<String> keys = name.keys();
        if (keys.isEmpty() && !name.input().isEmpty())
            return List.of();
        List<RecipeIndex> indexes = Stream.of(WarframeOfficialDataDomain.RECIPE, WarframeOfficialDataDomain.DOJO_RECIPE)
            .map(domain -> warframeDatasetCache.snapshot(WarframeDatasetCacheNames.official(domain), RECIPE_VIEW,
                () -> loadRecipes(domain)))
            .toList();
        List<WarframeRecipeVO.EntryVO> roots = exactRecipes(indexes, keys, kind);
        if (roots.isEmpty() && !name.alias() && keys.size() == 1)
            roots = exactRecipes(indexes, warframeWikiSearchService.equivalentKeys(name.input()), kind);
        if (roots.isEmpty() && !name.alias()) {
            List<WarframeRecipeVO.EntryVO> fragments = indexes.stream()
                .flatMap(index -> name.input().isEmpty() ? index.entries().stream()
                    : index.names().fragments(keys.getFirst()).stream())
                .filter(row -> matchesKind(row, kind)).sorted(Comparator.comparing(WarframeRecipeVO.EntryVO::recordKey))
                .toList();
            if (!fragments.isEmpty() || keys.isEmpty())
                return fragments;
        }
        if (roots.isEmpty()) {
            WarframeItemNameDTO suggested =
                warframeItemResolverService.suggestQueryNames(keyword, List.of(WarframeOfficialDataDomain.WEAPON));
            roots = exactRecipes(indexes, suggested.keys(), kind);
        }

        // 本体排在前面，只沿本体材料键展开同系列的直接部件，避免混入外观、其他版本或通用材料。
        Set<WarframeRecipeVO.EntryVO> results = new LinkedHashSet<>(roots);
        for (WarframeRecipeVO.EntryVO root : roots) {
            String family = WarframeNameNormalizer.item(root.productName());
            if (family.isEmpty())
                continue;
            root.ingredients().stream()
                .flatMap(ingredient -> indexes.stream()
                    .flatMap(index -> index.products().getOrDefault(ingredient.itemKey(), List.of()).stream()))
                .filter(child -> matchesKind(child, kind)
                    && WarframeNameNormalizer.item(child.productName()).startsWith(family))
                .forEach(results::add);
        }
        return List.copyOf(results);
    }

    /** 先跨普通和道场目录确认配方，再决定是否进行片段搜索。 */
    private static List<WarframeRecipeVO.EntryVO> exactRecipes(List<RecipeIndex> indexes, List<String> keys,
        String kind) {
        return indexes.stream().flatMap(index -> index.names().exact(keys).stream())
            .filter(row -> matchesKind(row, kind)).sorted(Comparator.comparing(WarframeRecipeVO.EntryVO::recordKey))
            .toList();
    }

    /** 类型筛选也适用于精确产物和部件，避免跨入其他来源。 */
    private static boolean matchesKind(WarframeRecipeVO.EntryVO row, String kind) {
        return CharSequenceUtil.isBlank(kind) || kind.equalsIgnoreCase(row.recipeKind());
    }

    /** 一次映射同时登记中英文配方名、产物名及材料关联键，不保留整棵官方记录。 */
    private RecipeIndex loadRecipes(WarframeOfficialDataDomain domain) {
        OfficialNameDirectory<WarframeRecipeVO.EntryVO> names = new OfficialNameDirectory<>();
        Map<String, List<WarframeRecipeVO.EntryVO>> products = new HashMap<>();
        List<WarframeRecipeVO.EntryVO> entries = new ArrayList<>();
        for (WarframeOfficialRecordReadDTO row : warframeOfficialRecordReadService.records(domain)) {
            WarframeRecipeVO.EntryVO entry = officialRecipeMapper.map(row);
            if (entry == null)
                continue;
            entries.add(entry);
            names.add(entry, entry.name(), row.officialName(), entry.productName(),
                row.data() instanceof OfficialRecipeDTO recipe ? recipe.getResultItemNameEn() : null);
            if (CharSequenceUtil.isNotBlank(entry.productKey()))
                products.computeIfAbsent(entry.productKey(), ignored -> new ArrayList<>()).add(entry);
        }
        return new RecipeIndex(entries, names, products);
    }

    /** 同一个采纳版本下的展示行与索引，共用原有配方快照生命周期。 */
    private record RecipeIndex(List<WarframeRecipeVO.EntryVO> entries,
        OfficialNameDirectory<WarframeRecipeVO.EntryVO> names,
        Map<String, List<WarframeRecipeVO.EntryVO>> products) implements DatasetSnapshotMetrics {
        /** {@inheritDoc} */
        @Override
        public long entryCount() {
            return entries.size();
        }
    }

    /**
     * 按给定筛选条件分页读取制作配方。
     *
     * @param keyword 筛选使用的关键词。
     * @param kind 字段在当前记录中的实际类型。
     * @param page 从一开始的页码。
     * @return 制作配方的分页视图。
     */
    @Override
    public WarframeRecipeVO page(String keyword, String kind, int page) {
        return WarframeRecipeVO.page(keyword, find(keyword, kind), page);
    }
}
