package com.nnm.bot.warframe.persistent.official.service.crafting.impl;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.constant.WarframeDatasetCacheNames;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.mapper.crafting.OfficialRecipeMapper;
import com.nnm.bot.warframe.persistent.official.pojo.vo.crafting.WarframeRecipeVO;
import com.nnm.bot.warframe.persistent.official.service.crafting.WarframeRecipeService;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialRecordReadService;
import com.nnm.bot.warframe.runtime.cache.dataset.WarframeDatasetCache;
import jakarta.annotation.Resource;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;

/** 按配方或产物名称查询普通与道场制作材料。 */
@Service
public class WarframeRecipeServiceImpl implements WarframeRecipeService {
    private static final String RECIPE_VIEW = "recipe-view";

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
        String query = keyword == null ? "" : keyword.toLowerCase(Locale.ROOT);
        // 产物名不一定出现在配方名称里，保留两类配方的展示字段供搜索。
        return Stream.of(WarframeOfficialDataDomain.RECIPE, WarframeOfficialDataDomain.DOJO_RECIPE)
            .flatMap(domain -> warframeDatasetCache.snapshot(WarframeDatasetCacheNames.official(domain), RECIPE_VIEW,
                () -> warframeOfficialRecordReadService.records(domain).stream().map(officialRecipeMapper::map)
                    .filter(Objects::nonNull).toList())
                .stream())
            .filter(row -> CharSequenceUtil.isBlank(query)
                || (row.name() + " " + row.productName()).toLowerCase(Locale.ROOT).contains(query))
            .filter(row -> CharSequenceUtil.isBlank(kind) || kind.equalsIgnoreCase(row.recipeKind()))
            .sorted(Comparator.comparing(WarframeRecipeVO.EntryVO::recordKey)).toList();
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
