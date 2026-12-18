package com.nnm.bot.warframe.persistent.curated.service.reference.impl;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.core.resource.constant.TemplateAssetConstants;
import com.nnm.bot.core.render.config.RenderProperties;
import com.nnm.bot.warframe.persistent.official.service.image.WarframeImageResolver;

import com.nnm.bot.warframe.runtime.cache.dataset.WarframeDatasetCache;
import com.nnm.bot.warframe.constant.WarframeDatasetCacheNames;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeCommunityDataset;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeCommunityMappingScope;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityNameIndexDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityRecordDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityRecordDTO.*;
import com.nnm.bot.warframe.persistent.curated.repository.reference.WarframeCommunityAliasRepository;
import com.nnm.bot.warframe.persistent.curated.repository.reference.WarframeCommunityArbitrationEssenceRepository;
import com.nnm.bot.warframe.persistent.curated.repository.reference.WarframeCommunityRivenAliasRepository;
import com.nnm.bot.warframe.persistent.curated.repository.reference.WarframeCommunityTermRepository;
import com.nnm.bot.warframe.persistent.curated.repository.reference.WarframeCommunityReferenceMappingRepository;
import com.nnm.bot.warframe.persistent.curated.repository.reference.WarframeCommunityRivenSpliceRepository;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityRecordDTO.RivenSpliceDTO;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeCommunityCatalogService;
import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityReferenceMappingDTO;

/** 查询社区维护资料，在各自数据集的缓存代际中保留用途与真实候选。 */
@Service
public class WarframeCommunityCatalogServiceImpl implements WarframeCommunityCatalogService {
    /** 提供当前环境的模板静态资源访问源。 */
    @Resource
    private RenderProperties renderProperties;
    /** 游戏资源继续由官方索引解析。 */
    @Resource
    private WarframeImageResolver warframeImageResolver;

    @Resource
    private WarframeDatasetCache warframeDatasetCache;
    @Resource
    private WarframeCommunityAliasRepository warframeCommunityAliasRepository;
    @Resource
    private WarframeCommunityTermRepository warframeCommunityTermRepository;
    @Resource
    private WarframeCommunityReferenceMappingRepository warframeCommunityReferenceMappingRepository;
    /** 读取独立融合配方，不经过世界状态解析映射。 */
    @Resource
    private WarframeCommunityRivenSpliceRepository warframeCommunityRivenSpliceRepository;
    @Resource
    private WarframeCommunityArbitrationEssenceRepository warframeCommunityArbitrationEssenceRepository;
    @Resource
    private WarframeCommunityRivenAliasRepository warframeCommunityRivenAliasRepository;

    /**
     * 读取社区人工维护的物品别名。
     *
     * @return 按当前条件筛选或转换后的数据集合。
     */
    @Override
    public List<WarframeCommunityRecordDTO<AliasDTO>> aliases() {
        return aliasesIndex().records();
    }

    /**
     * 返回符合当前条件的紫卡融合配方集合。
     *
     * @return 匹配到的紫卡词条融合DTO列表
     */
    @Override
    public List<RivenSpliceDTO> rivenSplices() {
        return warframeDatasetCache.snapshot(WarframeDatasetCacheNames.community(WarframeCommunityDataset.RIVEN_SPLICE),
            WarframeDatasetCacheNames.CATALOG,
            () -> warframeCommunityRivenSpliceRepository.findAllProjectedByOrderByRecordKeyAsc().stream()
                .map(row -> new RivenSpliceDTO(row.getWeaponFamily(), row.getFirstAttribute(), row.getSecondAttribute(),
                    row.getResultAttribute()))
                .toList());
    }

    /** @return 当前社区表独立的不可变名称跳板。 */
    private WarframeCommunityNameIndexDTO<AliasDTO> aliasesIndex() {
        return warframeDatasetCache.snapshot(WarframeDatasetCacheNames.community(WarframeCommunityDataset.ALIAS),
            WarframeDatasetCacheNames.CATALOG,
            () -> index(
                warframeCommunityAliasRepository.findAllProjectedByOrderByRecordKeyAsc().stream()
                    .map(row -> new WarframeCommunityRecordDTO<>(row.getId(), row.getRecordKey(),
                        new AliasDTO(row.getAliasName(), row.getTargetName())))
                    .toList(),
                row -> row.aliasName(), row -> row.targetName()));
    }

    /**
     * 读取社区人工维护的术语及其中文解释。
     *
     * @return 按当前条件筛选或转换后的数据集合。
     */
    @Override
    public List<WarframeCommunityRecordDTO<TermDTO>> terms() {
        return termsIndex().records();
    }

    /** @return 当前社区表独立的不可变名称跳板。 */
    private WarframeCommunityNameIndexDTO<TermDTO> termsIndex() {
        return warframeDatasetCache.snapshot(WarframeDatasetCacheNames.community(WarframeCommunityDataset.TERM),
            WarframeDatasetCacheNames.CATALOG,
            () -> index(
                warframeCommunityTermRepository.findAllProjectedByOrderByRecordKeyAsc().stream()
                    .filter(row -> WarframeCommunityDataset.WIKI_TERM_GROUP.equalsIgnoreCase(row.getTermGroup()))
                    .map(row -> new WarframeCommunityRecordDTO<>(row.getId(), row.getRecordKey(),
                        new TermDTO(row.getTermGroup(), row.getEnglishText(), row.getChineseText())))
                    .toList(),
                TermDTO::chineseText, TermDTO::englishText));
    }

    /** {@inheritDoc} 只拼接受管相对 URI，游戏内部路径不进入对象存储。 */
    @Override
    public String imageUrl(Map<WarframeCommunityMappingScope, Map<String, List<String>>> mappings, String role) {
        WarframeCommunityMappingScope scope = WarframeCommunityMappingScope.WORLD_STATE_IMAGE;
        String reference = scope.target(mappings, role).filter(scope::acceptsTarget).orElse(null);
        if (reference == null)
            return null;
        if (reference.startsWith(TemplateAssetConstants.PUBLIC_ASSET_PATH + "/"))
            return renderProperties.getTemplateAssetOrigin().resolve(reference).toASCIIString();
        return warframeImageResolver.resolve(reference, null);
    }

    /**
     * 返回映射目标。
     *
     * @return 按键组织的列表映射
     */
    @Override
    public Map<WarframeCommunityMappingScope, Map<String, List<String>>> mappingTargets() {
        return warframeDatasetCache.snapshot(
            WarframeDatasetCacheNames.community(WarframeCommunityDataset.REFERENCE_MAPPING),
            WarframeDatasetCacheNames.CATALOG, () -> {
                Map<WarframeCommunityMappingScope, Map<String, List<String>>> index =
                    new EnumMap<>(WarframeCommunityMappingScope.class);
                for (WarframeCommunityReferenceMappingDTO warframeCommunityReferenceMapping : warframeCommunityReferenceMappingRepository
                    .findAllProjectedByOrderByRecordKeyAsc())
                    WarframeCommunityMappingScope.fromCode(warframeCommunityReferenceMapping.getMappingScope())
                        .ifPresent(
                            scope -> index.computeIfAbsent(scope, ignored -> new LinkedHashMap<>())
                                .computeIfAbsent(scope.normalize(warframeCommunityReferenceMapping.getSourceKey()),
                                    ignored -> new ArrayList<>())
                                .add(warframeCommunityReferenceMapping.getTargetKey()));
                index.replaceAll((scope, targets) -> freeze(targets));
                return Map.copyOf(index);
            });
    }

    /**
     * 读取社区人工维护的仲裁节点精华资料。
     *
     * @return 按当前条件筛选或转换后的数据集合。
     */
    @Override
    public List<WarframeCommunityRecordDTO<EssenceDTO>> arbitrationEssences() {
        return warframeDatasetCache
            .snapshot(WarframeDatasetCacheNames.community(WarframeCommunityDataset.ARBITRATION_ESSENCE),
                WarframeDatasetCacheNames.CATALOG,
                () -> warframeCommunityArbitrationEssenceRepository.findAllProjectedByOrderByRecordKeyAsc().stream()
                    .map(row -> new WarframeCommunityRecordDTO<>(row.getId(), row.getRecordKey(),
                        new EssenceDTO(row.getNodeKey() == null ? row.getRecordKey() : row.getNodeKey(),
                            row.getNodeName(), row.getSystemName(), row.getEssenceAmount(), row.getEfficiencyGrade())))
                    .toList());
    }

    /**
     * 读取社区人工维护的紫卡属性及组合别名。
     *
     * @return 按当前条件筛选或转换后的数据集合。
     */
    @Override
    public List<WarframeCommunityRecordDTO<RivenAliasDTO>> rivenAliases() {
        return warframeDatasetCache.snapshot(WarframeDatasetCacheNames.community(WarframeCommunityDataset.RIVEN_ALIAS),
            WarframeDatasetCacheNames.CATALOG,
            () -> warframeCommunityRivenAliasRepository.findAllProjectedByOrderByRecordKeyAsc().stream()
                .map(row -> new WarframeCommunityRecordDTO<>(row.getId(), row.getRecordKey(),
                    new RivenAliasDTO(row.getAttributeCode(), row.getAliasName())))
                .toList());
    }

    /** @return 社区别名的名称跳板。 */
    @Override
    public Map<String, List<String>> aliasTargets() {
        return aliasesIndex().targets();
    }

    /** @return 社区术语的名称跳板。 */
    @Override
    public Map<String, List<String>> termTargets() {
        return termsIndex().targets();
    }

    /**
     * 社区名称索引只记录目标名称，不解析或复制官方对象。
     *
     * @param rows 社区表投影。
     * @param name 名称入口。
     * @param target 目标名称。
     * @return 本表不可变快照，空表也是一次成功加载。
     * @param <T> 社区详情类型。
     */
    private static <T> WarframeCommunityNameIndexDTO<T> index(List<WarframeCommunityRecordDTO<T>> rows,
        Function<T, String> name, Function<T, String> target) {
        Map<String, List<String>> targets = new LinkedHashMap<>();
        for (WarframeCommunityRecordDTO<T> warframeCommunityRecord : rows) {
            String key = WarframeNameNormalizer.item(name.apply(warframeCommunityRecord.details()));
            String value = target.apply(warframeCommunityRecord.details());
            if (CharSequenceUtil.isBlank(key) || value == null || CharSequenceUtil.isBlank(value))
                continue;
            targets.computeIfAbsent(key, ignored -> new ArrayList<>()).add(value);
        }
        return new WarframeCommunityNameIndexDTO<>(List.copyOf(rows), freeze(targets));
    }

    /**
     * 返回{@code freeze}。
     *
     * @param targets 目标
     * @return 按键组织的列表映射
     */
    private static Map<String, List<String>> freeze(Map<String, List<String>> targets) {
        Map<String, List<String>> frozen = new LinkedHashMap<>();
        targets.forEach((key, values) -> frozen.put(key, values.stream().distinct().toList()));
        return Map.copyOf(frozen);
    }
}
