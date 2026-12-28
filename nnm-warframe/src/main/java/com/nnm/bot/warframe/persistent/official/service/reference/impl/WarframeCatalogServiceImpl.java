package com.nnm.bot.warframe.persistent.official.service.reference.impl;

import static com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain.*;
import static com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialValues.first;
import static com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialValues.values;

import com.nnm.bot.common.response.PageResult;
import com.nnm.bot.warframe.constant.WarframeCommandCatalog.Category;
import com.nnm.bot.warframe.constant.WarframeDatasetCacheNames;
import com.nnm.bot.warframe.constant.WarframeWikiSection;
import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeItemMatchSource;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeItemDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeItemResolutionDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.query.reference.WarframeWikiQuery;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeWikiSearchService;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeItemResolverService;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.mapper.equipment.OfficialEquipmentMapper;
import com.nnm.bot.warframe.persistent.official.mapper.upgrades.OfficialUpgradeMapper;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameIndexDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.reference.DropSourceNameDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.OfficialDropTableDTO;
import com.nnm.bot.warframe.persistent.official.pojo.vo.reference.WarframeCatalogVO.DropVO;
import com.nnm.bot.warframe.persistent.official.pojo.vo.reference.WarframeCatalogVO.EntityVO;
import com.nnm.bot.warframe.persistent.official.pojo.vo.reference.WarframeCatalogVO.NameVO;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialLookupService;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialRecordReadService;
import com.nnm.bot.warframe.persistent.official.service.reference.WarframeCatalogService;
import com.nnm.bot.warframe.persistent.official.service.reference.WarframeTranslationService;
import com.nnm.bot.warframe.runtime.cache.dataset.WarframeDatasetCache;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/** 共享名称索引，分页之后才读详情；掉落反查按采纳版本构建轻量只读视图。 */
@Service
public class WarframeCatalogServiceImpl implements WarframeCatalogService {
    private static final int PAGE_SIZE = 6;
    private static final int DROP_BATCH = 128;
    private static final int DROP_PAGE_SIZE = 12;
    private static final String SOURCE_CATEGORY_SUFFIX = " Drops by Source";
    private static final String SOURCE_LEVEL_PREFIX = " (Level ";
    private static final String DROP_VIEW = "item-drop-sources";
    private static final List<WarframeOfficialDataDomain> SEARCH =
        List.of(WEAPON, WARFRAME, UPGRADE, ARCANE, RESOURCES, COMPONENT, SENTINELS, GEAR);

    /** 与普通命令共享已采纳的精确名称与社区别名索引。 */
    @Resource
    private WarframeItemResolverService warframeItemResolverService;
    /** 非物品术语只提供可继续查询的 Wiki 页名。 */
    @Resource
    private WarframeWikiSearchService warframeWikiSearchService;
    /** 与命令共用已采纳名称、启用状态与批量详情。 */
    @Resource
    private WarframeOfficialLookupService warframeOfficialLookupService;
    /** 反查投影在同一次构建内读取名称与分批详情，避免嵌套快照重建时读到上一版 ID。 */
    @Resource
    private WarframeOfficialRecordReadService warframeOfficialRecordReadService;
    /** 掉落来源的双语名称只有在字典内唯一对应时才能补充说明。 */
    @Resource
    private WarframeTranslationService warframeTranslationService;
    /** 采纳变更后按来源版本失效。 */
    @Resource
    private WarframeDatasetCache warframeDatasetCache;
    /** 复用装备与等级效果的官方展示规则。 */
    @Resource
    private OfficialEquipmentMapper officialEquipmentMapper;
    /** MOD 和赋能使用同一套等级选择。 */
    @Resource
    private OfficialUpgradeMapper officialUpgradeMapper;

    /** {@inheritDoc} */
    @Override
    public PageResult<?> lookup(WarframeWikiQuery warframeWikiQuery) {
        String keyword = warframeWikiQuery.keyword().toLowerCase(Locale.ROOT);
        WarframeWikiSection section = warframeWikiQuery.section();
        int page = warframeWikiQuery.choice();
        if (section == WarframeWikiSection.RESOLVE_ENTITY) {
            String input = warframeWikiQuery.keyword().strip();
            if (input.startsWith("/"))
                return PageResult.slice(List.of(), page, PAGE_SIZE);
            // 只有精确身份可用于后续资料查询。模糊搜索和市场变体选择由各自工具负责。
            WarframeItemResolutionDTO resolution = warframeItemResolverService.resolveExact(input);
            if (resolution.found() || resolution.ambiguous()) {
                List<WarframeItemDTO> items = resolution.found() ? List.of(resolution.item()) : resolution.candidates();
                String source = resolution.source() == WarframeItemMatchSource.ALIAS ? "社区别名" : "官方名称";
                return PageResult.slice(
                    items.stream()
                        .map(item -> new EntityVO(WarframeOfficialDataDomain.fromCode(item.getDomainCode()).label(),
                            item.getLocalizedName(), item.getOfficialName(), source, resolution.ambiguous()))
                        .toList(),
                    page, PAGE_SIZE);
            }
            List<String> titles = warframeWikiSearchService.findExactTitles(input);
            return PageResult.slice(
                titles.stream().map(title -> new EntityVO("Wiki", title, null, "社区词条", titles.size() > 1)).toList(),
                page, PAGE_SIZE);
        }
        if (section == WarframeWikiSection.SEARCH_ITEMS) {
            List<NameVO> candidates = SEARCH.stream().flatMap(domain -> names(domain, keyword).stream()
                .map(row -> new NameVO(domain.label(), row.localizedName(), row.officialName()))).toList();
            return PageResult.slice(candidates, page, PAGE_SIZE);
        }
        WarframeOfficialDataDomain domain = switch (section) {
            case GET_WEAPON, COMPARE_WEAPONS -> WEAPON;
            case GET_WARFRAME -> WARFRAME;
            case GET_MOD -> UPGRADE;
            case GET_ARCANE -> ARCANE;
            default -> throw new IllegalArgumentException("不支持的资料视图");
        };
        List<WarframeOfficialNameDTO> candidates = names(domain, keyword);
        if (section == WarframeWikiSection.COMPARE_WEAPONS) {
            List<WarframeOfficialNameDTO> other = names(domain, warframeWikiQuery.other().toLowerCase(Locale.ROOT));
            // 对比必须唯一命中两把不同武器，避免将同系列的 Prime 资料错配给普通版本。
            if (candidates.size() != 1 || other.size() != 1 || candidates.equals(other))
                return PageResult.slice(List.of(), 1, PAGE_SIZE);
            candidates = List.of(candidates.getFirst(), other.getFirst());
        }
        PageResult<WarframeOfficialNameDTO> selected = PageResult.slice(candidates, page, PAGE_SIZE);
        List<Long> ids = selected.records().stream().map(WarframeOfficialNameDTO::databaseId).toList();
        if (ids.isEmpty())
            return PageResult.of(List.of(), page, PAGE_SIZE, candidates.size());
        Map<Long, WarframeOfficialRecordReadDTO> rows = warframeOfficialLookupService.recordsByIds(domain, ids);
        List<WarframeOfficialRecordReadDTO> ordered = ids.stream().map(rows::get).filter(Objects::nonNull).toList();
        List<?> entries = domain == WEAPON || domain == WARFRAME
            ? ordered.stream().map(officialEquipmentMapper::map).filter(Objects::nonNull).toList()
            : ordered.stream().map(row -> officialUpgradeMapper.map(row,
                domain == ARCANE ? Category.ARCANE : Category.MOD, warframeWikiQuery.rank())).filter(Objects::nonNull)
                .toList();
        if (section == WarframeWikiSection.COMPARE_WEAPONS && entries.size() != 2)
            return PageResult.slice(List.of(), 1, PAGE_SIZE);
        return PageResult.of(entries, page, PAGE_SIZE, candidates.size());
    }

    /** 精确命中优先。模糊结果仅按公开名称匹配，不按内部路径扩展。 */
    private List<WarframeOfficialNameDTO> names(WarframeOfficialDataDomain domain, String keyword) {
        WarframeOfficialNameIndexDTO index = warframeOfficialLookupService.nameIndex(domain);
        String normalized = WarframeNameNormalizer.item(keyword);
        // 玩家常省略中点或空格。索引也收录内部路径尾段，命中后仍须用公开双语名核实。
        List<WarframeOfficialNameDTO> exact = index.names().getOrDefault(normalized, List.of()).stream()
            .map(index.items()::get).filter(row -> normalized.equals(WarframeNameNormalizer.item(row.localizedName()))
                || normalized.equals(WarframeNameNormalizer.item(row.officialName())))
            .toList();
        return exact.isEmpty() ? index.items().values().stream()
            .filter(row -> contains(row.localizedName(), keyword) || contains(row.officialName(), keyword))
            .sorted(Comparator.comparing(WarframeOfficialNameDTO::bkey)).toList() : exact;
    }

    /** 官方记录允许某一语言缺失。 */
    private static boolean contains(String name, String keyword) {
        return name != null && name.toLowerCase(Locale.ROOT).contains(keyword);
    }

    /** {@inheritDoc} */
    @Override
    public PageResult<DropVO> drops(WarframeWikiQuery warframeWikiQuery) {
        List<DropVO> sources = warframeDatasetCache.snapshot(WarframeDatasetCacheNames.official(DROP_TABLE), DROP_VIEW,
            this::loadDropSources);
        String query = warframeWikiQuery.keyword().toLowerCase(Locale.ROOT);
        int page = warframeWikiQuery.choice();
        if (warframeWikiQuery.section() == WarframeWikiSection.GET_SOURCE_DROPS) {
            // 部分敌人只有基础来源有译名，等级限定表只写英文。保留原始限定和不同表的概率，不合并奖励。
            Set<String> englishNames =
                sources.stream().filter(row -> contains(row.source(), query) && hasSourceName(row))
                    .map(DropVO::sourceEnglish).collect(Collectors.toSet());
            List<DropVO> rewards = sources.stream()
                .filter(row -> contains(row.source(), query) || contains(row.sourceEnglish(), query)
                    || matchesLevelSource(row.sourceEnglish(), englishNames))
                .sorted(Comparator
                    .comparing((DropVO row) -> !query.equalsIgnoreCase(row.source())
                        && !query.equalsIgnoreCase(row.sourceEnglish()))
                    .thenComparing(DropVO::sourceEnglish, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .toList();
            return PageResult.slice(rewards, page, DROP_PAGE_SIZE);
        }
        List<DropVO> matches =
            sources.stream().filter(row -> contains(row.item(), query) || contains(row.english(), query))
                .sorted(Comparator
                    .comparing(row -> !query.equalsIgnoreCase(row.item()) && !query.equalsIgnoreCase(row.english())))
                .toList();
        PageResult<DropVO> selected = PageResult.slice(matches, page, DROP_PAGE_SIZE);
        // 等分页后再关联语言表，任务轮次和区域奖池不借用同名敌人的说明。
        List<DropSourceNameDTO> names = selected.records().stream().filter(this::hasSourceName)
            .map(row -> new DropSourceNameDTO(row.sourceEnglish(), row.source())).distinct().toList();
        if (names.isEmpty())
            return selected;
        Map<DropSourceNameDTO, String> descriptions = warframeTranslationService.dropSourceDescriptions(names);
        return selected.mapRecords(row -> {
            if (!hasSourceName(row))
                return row;
            String description = descriptions.get(new DropSourceNameDTO(row.sourceEnglish(), row.source()));
            return description == null ? row : row.withSourceDescription(description);
        });
    }

    /** 只扩展相同英文名称的等级分表，不用相似的敌人名或阵营推断身份。 */
    private static boolean matchesLevelSource(String english, Set<String> names) {
        if (english == null || names.isEmpty() || !english.endsWith(")"))
            return false;
        int marker = english.lastIndexOf(SOURCE_LEVEL_PREFIX);
        return marker > 0 && names.contains(english.substring(0, marker));
    }

    /** 无双语名称的来源仍可展示原始掉落，不用单语或相似名称猜测身份。 */
    private boolean hasSourceName(DropVO row) {
        return row.sourceCategory() != null && row.sourceCategory().endsWith(SOURCE_CATEGORY_SUFFIX)
            && row.sourceEnglish() != null && !row.sourceEnglish().isBlank() && row.source() != null
            && !row.sourceEnglish().equals(row.source());
    }

    /** 保留直接奖励、分组奖励与无概率资源。没有来源概率时不以物品概率替代。 */
    private List<DropVO> loadDropSources() {
        List<Long> ids = warframeOfficialRecordReadService.names(DROP_TABLE).stream()
            .map(WarframeOfficialNameDTO::databaseId).sorted().toList();
        List<DropVO> rows = new ArrayList<>();
        for (int start = 0; start < ids.size(); start += DROP_BATCH) {
            List<Long> batch = ids.subList(start, Math.min(start + DROP_BATCH, ids.size()));
            for (WarframeOfficialRecordReadDTO row : warframeOfficialRecordReadService.recordsByIds(DROP_TABLE,
                batch)) {
                OfficialDropTableDTO pool = (OfficialDropTableDTO)row.data();
                String source = first(pool.getSourceNameZh(), pool.getNameZh(), pool.getSourceNameEn(),
                    pool.getNameEn(), pool.getSourceName(), pool.getName(), row.bkey());
                for (OfficialDropTableDTO.RewardsDTO reward : values(pool.getRewards()))
                    rows.add(new DropVO(
                        first(reward.getItemNameZh(), reward.getItemNameEn(), reward.getItemName(),
                            reward.getItemDisplayName()),
                        reward.getItemNameEn(), source, pool.getSourceNameEn(), pool.getCategory(), null, null,
                        reward.getItemCount(), reward.getDropChancePercent(),
                        reward.getSourceDropChancePercent() == null ? pool.getSourceDropChancePercent()
                            : reward.getSourceDropChancePercent(),
                        reward.getItemProbabilityScope(), reward.getRarity()));
                for (OfficialDropTableDTO.GroupsDTO group : values(pool.getGroups()))
                    for (OfficialDropTableDTO.GroupsRewardsDTO reward : values(group.getRewards()))
                        rows.add(new DropVO(
                            first(reward.getItemNameZh(), reward.getItemNameEn(), reward.getItemName(),
                                reward.getItemDisplayName()),
                            reward.getItemNameEn(), source, pool.getSourceNameEn(), pool.getCategory(), null,
                            first(group.getNameZh(), group.getNameEn(), group.getName()), reward.getItemCount(),
                            reward.getDropChancePercent(), pool.getSourceDropChancePercent(),
                            reward.getItemProbabilityScope(), reward.getRarity()));
                for (OfficialDropTableDTO.ResourcesDTO item : values(pool.getResources()))
                    rows.add(new DropVO(first(item.getItemNameZh(), item.getItemNameEn(), item.getItemName()),
                        item.getItemNameEn(), source, pool.getSourceNameEn(), pool.getCategory(), null, null, null,
                        null, pool.getSourceDropChancePercent(), null, item.getRarity()));
            }
        }
        return List.copyOf(rows);
    }
}
