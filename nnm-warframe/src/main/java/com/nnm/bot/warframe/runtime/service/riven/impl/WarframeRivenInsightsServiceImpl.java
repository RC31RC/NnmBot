package com.nnm.bot.warframe.runtime.service.riven.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.constant.WarframeCacheNames;
import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeCommunityMappingScope;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeCommunityCatalogService;
import com.nnm.bot.warframe.runtime.cache.WarframeCacheReader;
import com.nnm.bot.warframe.runtime.client.riven.WarframeRivenDpsClient;
import com.nnm.bot.warframe.runtime.config.riven.WarframeRivenDpsProperties;
import com.nnm.bot.warframe.runtime.pojo.query.riven.WarframeRivenInsightsQuery;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO.DpsBuildVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO.DpsEffectVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO.DpsVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO.MarketVO;
import com.nnm.bot.warframe.runtime.rawdata.riven.RivenDpsMcpResponseRawData.BuildRawData;
import com.nnm.bot.warframe.runtime.rawdata.riven.RivenDpsMcpResponseRawData.GroupRawData;
import com.nnm.bot.warframe.runtime.rawdata.riven.RivenDpsMcpResponseRawData.PayloadRawData;
import com.nnm.bot.warframe.runtime.rawdata.riven.RivenDpsMcpResponseRawData.WeaponRawData;
import com.nnm.bot.warframe.runtime.service.riven.WarframeRivenInsightsService;
import jakarta.annotation.Resource;
import java.net.URI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** 在事务外读取两种可选数据，仅比较已确认武器和卡型。 */
@Service
@Slf4j
public class WarframeRivenInsightsServiceImpl implements WarframeRivenInsightsService {
    private static final int DPS_RESULT_LIMIT = 3;
    private static final int DPS_BOARD_LIMIT = 30;
    private static final String NO_MALUS = "none";
    private static final String ANY_MALUS = "any";

    /** 用共享 Redis 市场样本计算独立热门榜。 */
    @Resource
    private WarframeRivenMarketAnalysis marketAnalysis;
    /** WFSim 已发布的配装对照。 */
    @Resource
    private WarframeRivenDpsClient dpsClient;
    /** 当前配置要比较的基准、模式及接口身份。 */
    @Resource
    private WarframeRivenDpsProperties dpsProperties;
    /** 把 WM 属性编码与 WFSim 编码对齐。 */
    @Resource
    private WarframeCommunityCatalogService communityCatalog;
    /** 缓存远端武器匹配和精简的评分投影。 */
    @Resource
    private WarframeCacheReader cacheReader;

    @Override
    public MarketVO market(WarframeRivenInsightsQuery query, Map<String, String> names) {
        return marketAnalysis.analyze(query, names);
    }

    @Override
    public DpsVO dps(WarframeRivenInsightsQuery query, Map<String, String> names) {
        String name = query.weaponEnglishName();
        if (!dpsProperties.isEnabled())
            return emptyDps(name, "WFSim 数据源未启用");
        if (!query.hasLayout() || CharSequenceUtil.isBlank(name))
            return emptyDps(name, "等待确认具体武器及词条组合");
        Map<WarframeCommunityMappingScope, Map<String, List<String>>> mappings = communityCatalog.mappingTargets();
        Function<String, String> upstreamCode = code -> wfsimCode(mappings, query.weaponType(), code);
        List<String> buffs = query.positive().stream().map(upstreamCode).sorted().toList();
        String malus = query.negative().stream().map(upstreamCode).findFirst().orElse(NO_MALUS);
        Optional<String> identity = cacheReader.get(WarframeCacheNames.RIVEN_DPS, List.of("weapon-by-name", name),
            () -> dpsClient.read("builder_weapons_find", Map.of("query", name, "limit", 5))
                .map(found -> matchingWeapon(name, found)));
        if (identity.isEmpty() || identity.get().isEmpty())
            return emptyDps(name, "WFSim 暂无可确认的武器身份");
        String weapon = identity.get();
        Optional<List<DpsBuildVO>> exact = cacheReader.get(WarframeCacheNames.RIVEN_DPS,
            List.of("exact-builds", weapon, dpsProperties.getRuler(), dpsProperties.getMode(), buffs, malus),
            () -> fetchDps(weapon, buffs, malus).map(result -> scoredBuilds(result, true).stream()
                .filter(row -> comparableBuild(row, buffs, malus, true)).limit(DPS_RESULT_LIMIT).toList()));
        String boardMalus = NO_MALUS.equals(malus) ? NO_MALUS : ANY_MALUS;
        // 词条榜复用整张配装榜的缓存，换一张卡也无需重抓同一武器榜单。
        Optional<List<DpsBuildVO>> dashboard = cacheReader.get(WarframeCacheNames.RIVEN_DPS,
            List.of("stat-board", weapon, dpsProperties.getRuler(), dpsProperties.getMode(), boardMalus),
            () -> fetchDps(weapon, List.of(), boardMalus).map(result -> scoredBuilds(result, false)));
        List<DpsBuildVO> sameLayout = dashboard.stream().flatMap(List::stream)
            .filter(
                row -> row.bonuses().size() == buffs.size() && NO_MALUS.equals(malus) == NO_MALUS.equals(row.malus()))
            .limit(DPS_BOARD_LIMIT).toList();
        List<DpsBuildVO> rows = exact.orElseGet(List::of);
        String notice = "同词条组合的已发布配装，增幅相对无紫卡基准";
        if (rows.isEmpty()) {
            rows = relatedBuilds(sameLayout, buffs, malus);
            notice = rows.isEmpty() ? "暂无同词条或近似配装" : "同词条组合暂无结果，以下为同卡型近似配装及其评分";
        }
        if (exact.isEmpty() && dashboard.isEmpty())
            notice = "WFSim 榜单暂不可用";
        Map<String, String> canonical = new HashMap<>();
        names.keySet().stream().sorted().forEach(code -> canonical.putIfAbsent(upstreamCode.apply(code), code));
        Function<String, String> officialCode = code -> canonical.getOrDefault(code, code);
        Function<String, String> nameFor = code -> names.getOrDefault(officialCode.apply(code), code);
        DpsBuildVO best = sameLayout.isEmpty() ? null : localized(sameLayout.getFirst(), nameFor);
        List<DpsEffectVO> effects = exact.filter(list -> !list.isEmpty()).map(List::getFirst)
            .map(row -> compareAttributes(row, sameLayout, nameFor)).orElseGet(List::of);
        return new DpsVO(name, rows.stream().map(row -> localized(row, nameFor)).toList(), notice, sameLayout.size(),
            WarframeRivenStatRankings.dps(sameLayout, DpsBuildVO::bonuses, names, officialCode),
            WarframeRivenStatRankings.dps(sameLayout,
                row -> NO_MALUS.equals(row.malus()) ? List.of() : List.of(row.malus()), names, officialCode),
            best, effects);
    }

    private DpsBuildVO localized(DpsBuildVO row, Function<String, String> label) {
        String ruler = switch (dpsProperties.getRuler()) {
            case "standard_single_target" -> "标准单体";
            case "standard_multi_target" -> "标准群体";
            case "demolisher" -> "爆破使";
            case "heavy_gunner" -> "重型机枪兵";
            default -> row.benchmark();
        };
        return new DpsBuildVO(ruler, "base".equals(row.mode()) ? "基础形态" : row.mode(), row.baseline(), row.score(),
            row.gainPercent(), row.url(), row.bonuses().stream().map(label).toList(),
            NO_MALUS.equals(row.malus()) ? NO_MALUS : label.apply(row.malus()), row.exact());
    }

    private static List<DpsEffectVO> compareAttributes(DpsBuildVO exact, List<DpsBuildVO> board,
        Function<String, String> label) {
        List<DpsEffectVO> effects = new ArrayList<>();
        for (String bonus : exact.bonuses()) {
            Set<String> other = new HashSet<>(exact.bonuses());
            other.remove(bonus);
            board.stream().filter(row -> exact.malus().equals(row.malus()) && !row.bonuses().contains(bonus)
                && row.bonuses().containsAll(other)).findFirst().ifPresent(alternative -> {
                    String replacement =
                        alternative.bonuses().stream().filter(code -> !other.contains(code)).findFirst().orElseThrow();
                    effects.add(effect(exact, alternative, bonus, replacement, false, label));
                });
        }
        if (!NO_MALUS.equals(exact.malus())) {
            Set<String> bonuses = Set.copyOf(exact.bonuses());
            board.stream()
                .filter(row -> !exact.malus().equals(row.malus()) && bonuses.equals(Set.copyOf(row.bonuses())))
                .findFirst().ifPresent(alternative -> effects
                    .add(effect(exact, alternative, exact.malus(), alternative.malus(), true, label)));
        }
        return List.copyOf(effects);
    }

    private static DpsEffectVO effect(DpsBuildVO exact, DpsBuildVO alternative, String code, String replacement,
        boolean negative, Function<String, String> label) {
        return new DpsEffectVO(label.apply(code), label.apply(replacement), negative, exact.score(),
            alternative.score(), (exact.score() / alternative.score() - 1) * 100);
    }

    private static DpsVO emptyDps(String name, String notice) {
        return new DpsVO(name, List.of(), notice, 0, List.of(), List.of(), null, List.of());
    }

    private static List<DpsBuildVO> relatedBuilds(List<DpsBuildVO> board, List<String> buffs, String malus) {
        return board.stream().filter(row -> comparableBuild(row, buffs, malus, false))
            .sorted(Comparator.<DpsBuildVO>comparingLong(row -> row.bonuses().stream().filter(buffs::contains).count())
                .reversed().thenComparing(row -> !malus.equals(row.malus()))
                .thenComparing(Comparator.comparingDouble(DpsBuildVO::gainPercent).reversed()))
            .limit(DPS_RESULT_LIMIT).toList();
    }

    private Optional<PayloadRawData> fetchDps(String weapon, List<String> buffs, String malus) {
        return dpsClient
            .read("builder_rivens_read",
                Map.of("weapon", weapon, "ruler", dpsProperties.getRuler(), "mode", dpsProperties.getMode(), "bonuses",
                    buffs, "malus", malus, "pooled", false))
            .filter(result -> Boolean.TRUE.equals(result.ok()) && weapon.equalsIgnoreCase(result.weapon()));
    }

    private static String wfsimCode(Map<WarframeCommunityMappingScope, Map<String, List<String>>> mappings,
        String weaponType, String code) {
        WarframeCommunityMappingScope scope = WarframeCommunityMappingScope.RIVEN_WFSIM;
        String family = "zaw".equals(weaponType) ? "melee" : weaponType;
        return scope.target(mappings, family + ":" + code).or(() -> scope.target(mappings, code)).orElse(code);
    }

    private static String matchingWeapon(String name, PayloadRawData found) {
        String key = WarframeNameNormalizer.phrase(name);
        List<String> exact = CollUtil.emptyIfNull(found.rows()).stream().filter(Objects::nonNull)
            .filter(row -> key.equals(WarframeNameNormalizer.phrase(row.name()))).map(WeaponRawData::id)
            .filter(CharSequenceUtil::isNotBlank).distinct().toList();
        return exact.size() == 1 ? exact.getFirst() : "";
    }

    private List<DpsBuildVO> scoredBuilds(PayloadRawData response, boolean exact) {
        return CollUtil.emptyIfNull(response.groups()).stream().filter(Objects::nonNull)
            .filter(group -> dpsProperties.getRuler().equals(group.rulerId())
                && dpsProperties.getMode().equals(group.mode()) && group.rivenFree() != null
                && positiveScore(group.rivenFree().score()))
            .flatMap(group -> CollUtil.emptyIfNull(group.rivens()).stream().filter(Objects::nonNull)
                .filter(row -> positiveScore(row.score()) && row.statIds() != null
                    && CollUtil.isNotEmpty(row.statIds().bonuses())
                    && row.statIds().bonuses().stream().allMatch(CharSequenceUtil::isNotBlank))
                .map(row -> dpsRow(group, row, exact)))
            .sorted(Comparator.comparingDouble(DpsBuildVO::gainPercent).reversed()).distinct().toList();
    }

    private static boolean comparableBuild(DpsBuildVO row, List<String> buffs, String malus, boolean exact) {
        if (exact)
            return row.bonuses().size() == buffs.size() && new HashSet<>(row.bonuses()).equals(new HashSet<>(buffs))
                && malus.equals(row.malus());
        return row.bonuses().stream().anyMatch(buffs::contains);
    }

    private static boolean positiveScore(Double value) {
        return value != null && value > 0 && Double.isFinite(value);
    }

    private static DpsBuildVO dpsRow(GroupRawData group, BuildRawData row, boolean exact) {
        double baseline = group.rivenFree().score();
        return new DpsBuildVO(group.ruler(), group.mode(), baseline, row.score(), (row.score() / baseline - 1) * 100,
            safeWfsimUrl(row.link()), List.copyOf(row.statIds().bonuses()),
            CharSequenceUtil.blankToDefault(row.statIds().malus(), NO_MALUS), exact);
    }

    private static String safeWfsimUrl(String link) {
        if (CharSequenceUtil.isBlank(link))
            return null;
        try {
            URI uri = URI.create(link);
            if ("https".equalsIgnoreCase(uri.getScheme()) && "wfsim.app".equalsIgnoreCase(uri.getHost())
                && uri.getUserInfo() == null)
                return link;
        } catch (IllegalArgumentException ignored) {
            // 只接受可访问的榜单链接，保留其余已核验字段。
        }
        return null;
    }
}
