package com.nnm.bot.warframe.persistent.official.service.reference.impl;

import static com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain.*;
import static com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialValues.first;
import static com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialValues.values;

import com.nnm.bot.common.response.PageResult;
import com.nnm.bot.warframe.constant.WarframeCommandCatalog.Category;
import com.nnm.bot.warframe.constant.WarframeDatasetCacheNames;
import com.nnm.bot.warframe.constant.WarframeCatalogSection;
import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeItemMatchSource;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeItemDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeItemNameDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeItemResolutionDTO;
import com.nnm.bot.warframe.persistent.official.pojo.query.reference.WarframeCatalogQuery;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeItemResolverService;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeWikiSearchService;
import com.nnm.bot.warframe.persistent.official.cache.record.OfficialNameDirectory;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.mapper.equipment.OfficialEquipmentMapper;
import com.nnm.bot.warframe.persistent.official.mapper.upgrades.OfficialUpgradeMapper;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameDTO;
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
import com.nnm.bot.warframe.runtime.cache.dataset.DatasetSnapshotMetrics;
import com.nnm.bot.warframe.runtime.cache.dataset.WarframeDatasetCache;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

/** 共享名称索引，分页之后才读详情；掉落反查按采纳版本构建轻量只读视图。 */
@Service
public class WarframeCatalogServiceImpl implements WarframeCatalogService {
    private static final int PAGE_SIZE = 6;
    private static final int DROP_BATCH = 128;
    private static final int DROP_PAGE_SIZE = 12;
    private static final Pattern ENGLISH_WORD = Pattern.compile("[a-zA-Z]+");
    private static final String SOURCE_CATEGORY_SUFFIX = " Drops by Source";
    private static final String SOURCE_LEVEL_PREFIX = " (Level ";
    private static final String DROP_VIEW = "item-drop-sources";
    private static final List<WarframeOfficialDataDomain> SEARCH =
        List.of(WEAPON, WARFRAME, UPGRADE, ARCANE, RESOURCES, COMPONENT, SENTINELS, GEAR);

    /** 与普通命令共享已采纳的精确名称与社区别名索引。 */
    @Resource
    private WarframeItemResolverService warframeItemResolverService;
    /** 提供正式页名和无歧义的受管检索词，不读取网页。 */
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
    public PageResult<?> lookup(WarframeCatalogQuery warframeCatalogQuery) {
        String keyword = warframeCatalogQuery.keyword();
        WarframeCatalogSection section = warframeCatalogQuery.section();
        int page = warframeCatalogQuery.page();
        if (section == WarframeCatalogSection.RESOLVE_ENTITY) {
            String input = warframeCatalogQuery.keyword().strip();
            if (input.startsWith("/"))
                return PageResult.slice(List.of(), page, PAGE_SIZE);
            // 先查公开身份，无命中再用业务目录复核纠错。保留来源及跨类别候选，市场变体由交易命令选择。
            WarframeItemResolutionDTO resolution = warframeItemResolverService.resolvePlayerName(input);
            if (resolution.found() || resolution.ambiguous()) {
                List<WarframeItemDTO> items = resolution.found() ? List.of(resolution.item()) : resolution.candidates();
                String source = switch (resolution.source()) {
                    case ALIAS -> "社区别名";
                    case SHORT_NAME -> "赋能简称";
                    case TYPO -> "物品名称纠错";
                    default -> "官方名称";
                };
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
        if (section == WarframeCatalogSection.SEARCH_ITEMS) {
            List<NameVO> candidates = warframeItemResolverService.searchNames(keyword, SEARCH).stream()
                .map(row -> new NameVO(WarframeOfficialDataDomain.fromCode(row.domainCode()).label(),
                    row.localizedName(), row.officialName()))
                .toList();
            return PageResult.slice(candidates, page, PAGE_SIZE);
        }
        WarframeOfficialDataDomain domain = switch (section) {
            case GET_WEAPON, COMPARE_WEAPONS -> WEAPON;
            case GET_WARFRAME -> WARFRAME;
            case GET_MOD -> UPGRADE;
            case GET_ARCANE -> ARCANE;
            default -> throw new IllegalArgumentException("不支持的资料视图");
        };
        List<WarframeOfficialNameDTO> candidates = warframeItemResolverService.searchNames(keyword, List.of(domain));
        if (section == WarframeCatalogSection.COMPARE_WEAPONS) {
            List<WarframeOfficialNameDTO> other =
                warframeItemResolverService.searchNames(warframeCatalogQuery.other(), List.of(domain));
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
                domain == ARCANE ? Category.ARCANE : Category.MOD, warframeCatalogQuery.rank()))
                .filter(Objects::nonNull).toList();
        if (section == WarframeCatalogSection.COMPARE_WEAPONS && entries.size() != 2)
            return PageResult.slice(List.of(), 1, PAGE_SIZE);
        return PageResult.of(entries, page, PAGE_SIZE, candidates.size());
    }

    /** {@inheritDoc} */
    @Override
    public PageResult<DropVO> drops(WarframeCatalogQuery warframeCatalogQuery) {
        DropIndex index = warframeDatasetCache.snapshot(WarframeDatasetCacheNames.official(DROP_TABLE), DROP_VIEW,
            this::loadDropSources);
        WarframeItemNameDTO name = warframeItemResolverService.resolveName(warframeCatalogQuery.keyword());
        int page = warframeCatalogQuery.page();
        if (warframeCatalogQuery.section() == WarframeCatalogSection.GET_SOURCE_DROPS)
            return PageResult.slice(sourceRewards(index.sources(), name), page, DROP_PAGE_SIZE);
        List<String> keys = name.keys();
        List<DropVO> matches = index.rewards().exact(keys);
        if (matches.isEmpty() && !name.alias() && keys.size() == 1)
            matches = index.rewards().exact(warframeWikiSearchService.equivalentKeys(name.input()));
        if (matches.isEmpty() && !name.alias() && keys.size() == 1) {
            // 英文简称按词核对，避免把 Volt 当成 Voltage、把某物品的所有格当作物品本身。
            String key = keys.getFirst();
            matches = index.rewards().fragments(key);
            if (ENGLISH_WORD.matcher(name.input()).matches()) {
                Pattern word = Pattern.compile("(?i)(?<![a-z])" + Pattern.quote(key) + "(?![a-z'’]|\\s*的)");
                matches = matches.stream()
                    .filter(row -> matchesWord(word, row.item()) || matchesWord(word, row.english())).toList();
            }
        }
        // 只反查物品，不能用物品纠错猜测敌人或任务。匹配原名但页码越界也不更换目标。
        if (matches.isEmpty() && !keys.isEmpty()) {
            WarframeItemNameDTO suggested = warframeItemResolverService.suggestQueryNames(name.input(), SEARCH);
            matches = index.rewards().exact(suggested.keys());
        }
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

    /** 精确来源优先。只有未命中时才尝试同一 Wiki 页的受管检索词，且必须命中真实来源。 */
    private List<DropVO> sourceRewards(OfficialNameDirectory<DropVO> sources, WarframeItemNameDTO name) {
        List<String> keys = name.keys();
        if (keys.isEmpty())
            return List.of();
        List<DropVO> rewards = sources.exact(keys);
        if (rewards.isEmpty() && keys.size() == 1) {
            rewards = sources.exact(warframeWikiSearchService.equivalentKeys(name.singleOrOriginal()));
            // 英文敌人名可能含阵营前缀。仅在来源侧保留关键词查询，避免跨列匹配到同名奖励。
            if (rewards.isEmpty())
                rewards = sources.fragments(keys.getFirst());
        }
        return rewards.stream()
            .sorted(Comparator.comparing(DropVO::sourceEnglish, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
            .toList();
    }

    /** 只核对原始公开名称的单词边界。 */
    private static boolean matchesWord(Pattern word, String label) {
        return label != null && word.matcher(label).find();
    }

    /** 无双语名称的来源仍可展示原始掉落，不用单语或相似名称猜测身份。 */
    private boolean hasSourceName(DropVO row) {
        return row.sourceCategory() != null && row.sourceCategory().endsWith(SOURCE_CATEGORY_SUFFIX)
            && row.sourceEnglish() != null && !row.sourceEnglish().isBlank() && row.source() != null
            && !row.sourceEnglish().equals(row.source());
    }

    /** 保留直接奖励、分组奖励与无概率资源。没有来源概率时不以物品概率替代。 */
    private DropIndex loadDropSources() {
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
        // 先建双语来源关系，再将仅有英文的等级分表挂到完全相同的基础名称，保留所有概率行。
        Map<String, String> translations = new HashMap<>();
        OfficialNameDirectory<DropVO> rewards = new OfficialNameDirectory<>();
        OfficialNameDirectory<DropVO> sources = new OfficialNameDirectory<>();
        for (DropVO row : rows) {
            rewards.add(row, row.item(), row.english());
            if (hasSourceName(row))
                translations.merge(row.sourceEnglish(), row.source(), (left, right) -> left.equals(right) ? left : "");
        }
        for (DropVO row : rows) {
            String english = row.sourceEnglish();
            int marker = english != null && english.endsWith(")") ? english.lastIndexOf(SOURCE_LEVEL_PREFIX) : -1;
            String base = marker > 0 ? english.substring(0, marker) : null;
            sources.add(row, row.source(), english, base, translations.get(base));
        }
        return new DropIndex(rewards, sources, rows.size());
    }

    /** 一份掉落行被两种查询共享。统计容量按原始行数，不把多语言入口重复计数。 */
    private record DropIndex(OfficialNameDirectory<DropVO> rewards, OfficialNameDirectory<DropVO> sources,
        long entryCount) implements DatasetSnapshotMetrics {
    }
}
