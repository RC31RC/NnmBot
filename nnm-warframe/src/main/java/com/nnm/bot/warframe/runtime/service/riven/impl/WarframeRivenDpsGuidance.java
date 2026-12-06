package com.nnm.bot.warframe.runtime.service.riven.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeCommunityMappingScope;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeCommunityCatalogService;
import com.nnm.bot.warframe.runtime.cache.WarframeRivenSharedCache;
import com.nnm.bot.warframe.runtime.client.riven.WarframeRivenDpsClient;
import com.nnm.bot.warframe.runtime.config.riven.WarframeRivenDpsProperties;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenDpsSnapshotDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenDpsSnapshotDTO.BuildDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenDpsSnapshotDTO.WeaponDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenDpsSnapshotDTO.RankingDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenDpsSnapshotDTO.StatDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenAttributeDTO;
import com.nnm.bot.warframe.persistent.official.service.upgrades.WarframeRivenAttributeService;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO.DpsStatVO;
import com.nnm.bot.warframe.runtime.pojo.query.riven.WarframeRivenInsightsQuery;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO.DpsBuildVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO.DpsEffectVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO.DpsVO;
import com.nnm.bot.warframe.runtime.rawdata.riven.RivenDpsMcpResponseRawData.BuildRawData;
import com.nnm.bot.warframe.runtime.rawdata.riven.RivenDpsMcpResponseRawData.GroupRawData;
import com.nnm.bot.warframe.runtime.rawdata.riven.RivenDpsMcpResponseRawData.PayloadRawData;
import com.nnm.bot.warframe.runtime.rawdata.riven.RivenDpsMcpResponseRawData.WeaponRawData;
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
import java.util.stream.IntStream;
import java.util.function.Function;
import org.springframework.stereotype.Component;

import static com.nnm.bot.warframe.runtime.constant.WarframeRivenAnalysisConstants.MAX_POSITIVE_STATS;
import static com.nnm.bot.warframe.runtime.constant.WarframeRivenAnalysisConstants.MIN_POSITIVE_STATS;

/** 读取 WFSim 配装，仅比较已确认武器和卡型。 */
@Component
class WarframeRivenDpsGuidance {
    private static final int DPS_RESULT_LIMIT = 3;
    private static final int DPS_BOARD_LIMIT = 30;
    private static final Comparator<BuildDTO> GAIN_ORDER = Comparator.comparingDouble(BuildDTO::gainPercent).reversed();
    static final String NO_MALUS = "none";
    static final String ANY_MALUS = "any";
    private static final String SHARED_PREFIX = "wfsim-v1:";
    private static final String RECOMMENDATION = "recommendation-v1:";
    private static final int ANY_LAYOUT = 0;

    /** WFSim 已发布的配装对照。 */
    @Resource
    private WarframeRivenDpsClient dpsClient;
    /** 当前配置要比较的基准、模式及接口身份。 */
    @Resource
    private WarframeRivenDpsProperties dpsProperties;
    /** 把 WM 属性编码与 WFSim 编码对齐。 */
    @Resource
    private WarframeCommunityCatalogService communityCatalog;
    /** 与卡面翻译共享同一套已采纳的真实词条定义。 */
    @Resource
    private WarframeRivenAttributeService attributeService;
    /** 日快照由后台写入，当前命令查询已有推荐。 */
    @Resource
    private WarframeRivenSharedCache sharedCache;

    /**
     * 返回DPS。
     *
     * @param query 查询
     * @param names 名称集合
     * @return DPS
     */
    DpsVO dps(WarframeRivenInsightsQuery query, Map<String, String> names) {
        String name = query.weaponEnglishName();
        if (!dpsProperties.isEnabled())
            return emptyDps(name, "WFSim 数据源未启用");

        Map<WarframeCommunityMappingScope, Map<String, List<String>>> mappings = communityCatalog.mappingTargets();
        Function<String, String> upstreamCode = code -> wfsimCode(mappings, query.weaponType(), code);
        List<String> buffs = query.positive().stream().map(upstreamCode).sorted().toList();
        String malus = query.negative().stream().map(upstreamCode).findFirst().orElse(NO_MALUS);
        boolean comparable = query.hasLayout();
        String boardMalus = comparable && NO_MALUS.equals(malus) ? NO_MALUS : ANY_MALUS;
        Optional<WarframeRivenDpsSnapshotDTO> published =
            sharedCache.latest(recommendationKey(name, boardMalus), WarframeRivenDpsSnapshotDTO.class);
        if (published.isEmpty())
            return emptyDps(name, "WFSim 推荐暂缺");
        WarframeRivenDpsSnapshotDTO warframeRivenDpsSnapshot = published.get();
        if (!warframeRivenDpsSnapshot.weaponFound())
            return emptyDps(name, "WFSim 暂无可确认的武器身份");
        int layout = comparable ? buffs.size() : ANY_LAYOUT;
        List<BuildDTO> sameLayout = boardForLayout(warframeRivenDpsSnapshot.builds(), layout);
        RankingDTO ranking = warframeRivenDpsSnapshot.rankings().get(layout);
        // 复用可供所有同武器紫卡使用的配装榜。卡面组合不在榜单时展示同卡型近似值。
        List<BuildDTO> exact = sameLayout.stream().filter(row -> comparable && comparableBuild(row, buffs, malus, true))
            .limit(DPS_RESULT_LIMIT).toList();
        List<BuildDTO> rows = exact;
        String notice = "同词条组合的已发布配装，增幅相对无紫卡基准";
        if (rows.isEmpty()) {
            rows = relatedBuilds(sameLayout, buffs, malus);
            notice = rows.isEmpty() ? "暂无同词条或近似配装" : "同词条组合暂无结果，以下为同卡型近似配装及其评分";
        }
        if (!comparable && !sameLayout.isEmpty())
            notice = "已发布武器推荐，确认卡型后可比较相同词条组合";
        Function<String, String> officialCode = officialCodes(names.keySet().stream().toList(), upstreamCode);
        Function<String, String> nameFor = code -> names.getOrDefault(officialCode.apply(code), code);
        DpsBuildVO best = sameLayout.isEmpty() ? null : localized(sameLayout.getFirst(), nameFor, false);
        List<DpsEffectVO> effects =
            exact.isEmpty() ? List.of() : compareAttributes(exact.getFirst(), sameLayout, nameFor);
        return new DpsVO(name, rows.stream().map(row -> localized(row, nameFor, !exact.isEmpty())).toList(), notice,
            sameLayout.size(), display(ranking.positive(), names), display(ranking.negative(), names), best, effects);
    }

    /**
     * 返回身份键。
     *
     * @param name 用于查找或展示的名称
     * @return 对应的身份键
     */
    String identityKey(String name) {
        return SHARED_PREFIX + dpsProperties.getBaseUrl() + ":weapon:" + WarframeNameNormalizer.phrase(name);
    }

    /**
     * 返回推荐键。
     *
     * @param name 用于查找或展示的名称
     * @param malus 负向修正
     * @return 对应的推荐键
     */
    String recommendationKey(String name, String malus) {
        return SHARED_PREFIX + dpsProperties.getBaseUrl() + ":" + RECOMMENDATION + WarframeNameNormalizer.phrase(name)
            + ":" + dpsProperties.getRuler() + ":" + dpsProperties.getMode() + ":" + malus;
    }

    /**
     * 获取身份。
     *
     * @param name 用于查找或展示的名称
     * @return 匹配到的结果，找不到时为空
     */
    Optional<WeaponDTO> fetchIdentity(String name) {
        return dpsClient.read("builder_weapons_find", Map.of("query", name, "limit", 5))
            .filter(found -> Boolean.TRUE.equals(found.ok())).map(found -> new WeaponDTO(matchingWeapon(name, found)));
    }

    /**
     * 获取推荐。
     *
     * @param weapon 武器
     * @param type 类型
     * @param malus 负向修正
     * @return 匹配到的结果，找不到时为空
     */
    Optional<WarframeRivenDpsSnapshotDTO> fetchRecommendation(String weapon, String type, String malus) {
        if (weapon.isEmpty())
            return Optional.of(new WarframeRivenDpsSnapshotDTO(false, List.of(), Map.of()));
        return fetchDps(weapon, malus).map(response -> {
            List<BuildDTO> board = scoredBuilds(response).stream()
                .filter(row -> NO_MALUS.equals(malus) == NO_MALUS.equals(row.malus())).toList();
            // 每种卡型只保留命令能够使用的领先配装，限制全量刷新后的 Redis 容量。
            List<BuildDTO> leaders = IntStream.rangeClosed(MIN_POSITIVE_STATS, MAX_POSITIVE_STATS).boxed()
                .flatMap(count -> board.stream().filter(row -> row.bonuses().size() == count).limit(DPS_BOARD_LIMIT))
                .sorted(GAIN_ORDER).toList();
            Map<WarframeCommunityMappingScope, Map<String, List<String>>> mappings = communityCatalog.mappingTargets();
            List<String> codes = attributeService.definitions().stream().filter(WarframeRivenCardRules::cardAttribute)
                .map(WarframeRivenAttributeDTO::code).toList();
            Function<String, String> official = officialCodes(codes, code -> wfsimCode(mappings, type, code));
            Map<Integer, RankingDTO> rankings = new HashMap<>();
            rankings.put(ANY_LAYOUT, rank(boardForLayout(leaders, ANY_LAYOUT), official));
            for (int count = MIN_POSITIVE_STATS; count <= MAX_POSITIVE_STATS; count++)
                rankings.put(count, rank(boardForLayout(leaders, count), official));
            return new WarframeRivenDpsSnapshotDTO(true, leaders, Map.copyOf(rankings));
        });
    }

    /**
     * 返回官方编码集合。
     *
     * @param codes 编码集合
     * @param upstreamCode {@code upstream}编码
     * @return {@code Function}
     */
    private static Function<String, String> officialCodes(List<String> codes, Function<String, String> upstreamCode) {
        Map<String, String> canonical = new HashMap<>();
        codes.stream().sorted().forEach(code -> canonical.putIfAbsent(upstreamCode.apply(code), code));
        return code -> canonical.getOrDefault(code, code);
    }

    /**
     * 按紫卡词条卡型选择 WFSim 推荐榜。
     *
     * @param board 榜单
     * @param layout 版式
     * @return 匹配到的配装DTO列表
     */
    private static List<BuildDTO> boardForLayout(List<BuildDTO> board, int layout) {
        return board.stream().filter(row -> layout == ANY_LAYOUT || row.bonuses().size() == layout)
            .limit(DPS_BOARD_LIMIT).toList();
    }

    /**
     * 返回排名。
     *
     * @param board 榜单
     * @param official 官方
     * @return 排序
     */
    private static RankingDTO rank(List<BuildDTO> board, Function<String, String> official) {
        return new RankingDTO(WarframeRivenStatRankings.dps(board, BuildDTO::bonuses, official),
            WarframeRivenStatRankings.dps(board, row -> NO_MALUS.equals(row.malus()) ? List.of() : List.of(row.malus()),
                official));
    }

    /**
     * 返回符合当前条件的展示集合。
     *
     * @param ranking 排序
     * @param names 名称集合
     * @return 匹配到的DPS属性VO列表
     */
    private static List<DpsStatVO> display(List<StatDTO> ranking, Map<String, String> names) {
        return ranking.stream().map(row -> new DpsStatVO(row.code(), names.getOrDefault(row.code(), row.code()),
            row.count(), row.meanGainPercent())).toList();
    }

    /**
     * 返回{@code localized}。
     *
     * @param row 当前操作使用的配装
     * @param label 标签
     * @param exact 精确
     * @return DPS配装
     */
    private DpsBuildVO localized(BuildDTO row, Function<String, String> label, boolean exact) {
        String ruler = switch (dpsProperties.getRuler()) {
            case "standard_single_target" -> "标准单体";
            case "standard_multi_target" -> "标准群体";
            case "demolisher" -> "爆破使";
            case "heavy_gunner" -> "重型机枪兵";
            default -> row.benchmark();
        };
        return new DpsBuildVO(ruler, "base".equals(row.mode()) ? "基础形态" : row.mode(), row.baseline(), row.score(),
            row.gainPercent(), row.url(), row.bonuses().stream().map(label).toList(),
            NO_MALUS.equals(row.malus()) ? NO_MALUS : label.apply(row.malus()), exact);
    }

    /**
     * 比较{@code Attributes}。
     *
     * @param exact 精确
     * @param board 榜单
     * @param label 标签
     * @return 匹配到的DPS{@code Effect}VO列表
     */
    private static List<DpsEffectVO> compareAttributes(BuildDTO exact, List<BuildDTO> board,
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

    /**
     * 返回{@code effect}。
     *
     * @param exact 精确
     * @param alternative {@code alternative}
     * @param code 协议或业务定义中的编码
     * @param replacement {@code replacement}
     * @param negative 负面
     * @param label 标签
     * @return DPS{@code Effect}
     */
    private static DpsEffectVO effect(BuildDTO exact, BuildDTO alternative, String code, String replacement,
        boolean negative, Function<String, String> label) {
        return new DpsEffectVO(label.apply(code), label.apply(replacement), negative, exact.score(),
            alternative.score(), (exact.score() / alternative.score() - 1) * 100);
    }

    /**
     * 返回为空DPS。
     *
     * @param name 用于查找或展示的名称
     * @param notice 通知
     * @return DPS
     */
    private static DpsVO emptyDps(String name, String notice) {
        return new DpsVO(name, List.of(), notice, 0, List.of(), List.of(), null, List.of());
    }

    /**
     * 返回符合当前条件的关联{@code Builds}集合。
     *
     * @param board 榜单
     * @param buffs {@code buffs}
     * @param malus 负向修正
     * @return 匹配到的配装DTO列表
     */
    private static List<BuildDTO> relatedBuilds(List<BuildDTO> board, List<String> buffs, String malus) {
        return board.stream().filter(row -> comparableBuild(row, buffs, malus, false))
            .sorted(Comparator.<BuildDTO>comparingLong(row -> row.bonuses().stream().filter(buffs::contains).count())
                .reversed().thenComparing(row -> !malus.equals(row.malus()))
                .thenComparing(Comparator.comparingDouble(BuildDTO::gainPercent).reversed()))
            .limit(DPS_RESULT_LIMIT).toList();
    }

    /**
     * 获取DPS。
     *
     * @param weapon 武器
     * @param malus 负向修正
     * @return 匹配到的结果，找不到时为空
     */
    private Optional<PayloadRawData> fetchDps(String weapon, String malus) {
        return dpsClient
            .read("builder_rivens_read",
                Map.of("weapon", weapon, "ruler", dpsProperties.getRuler(), "mode", dpsProperties.getMode(), "bonuses",
                    List.of(), "malus", malus, "pooled", false))
            .filter(result -> Boolean.TRUE.equals(result.ok()) && weapon.equalsIgnoreCase(result.weapon()));
    }

    /**
     * 返回WFSim编码。
     *
     * @param mappings 映射集合
     * @param weaponType 武器类型
     * @param code 协议或业务定义中的编码
     * @return 对应的WFSim编码
     */
    private static String wfsimCode(Map<WarframeCommunityMappingScope, Map<String, List<String>>> mappings,
        String weaponType, String code) {
        WarframeCommunityMappingScope scope = WarframeCommunityMappingScope.RIVEN_WFSIM;
        String family = "zaw".equals(weaponType) ? "melee" : weaponType;
        return scope.target(mappings, family + ":" + code).or(() -> scope.target(mappings, code)).orElse(code);
    }

    /**
     * 返回{@code matching}武器。
     *
     * @param name 用于查找或展示的名称
     * @param found {@code found}
     * @return {@code matching}武器文本
     */
    private static String matchingWeapon(String name, PayloadRawData found) {
        String key = WarframeNameNormalizer.phrase(name);
        List<String> exact = CollUtil.emptyIfNull(found.rows()).stream().filter(Objects::nonNull)
            .filter(row -> key.equals(WarframeNameNormalizer.phrase(row.name()))).map(WeaponRawData::id)
            .filter(CharSequenceUtil::isNotBlank).distinct().toList();
        return exact.size() == 1 ? exact.getFirst() : "";
    }

    /**
     * 根据伤害结果为可比较的 WFSim 配装打分。
     *
     * @param payloadRawData 载荷原始数据
     * @return 匹配到的配装DTO列表
     */
    private List<BuildDTO> scoredBuilds(PayloadRawData payloadRawData) {
        return CollUtil.emptyIfNull(payloadRawData.groups()).stream().filter(Objects::nonNull)
            .filter(group -> dpsProperties.getRuler().equals(group.rulerId())
                && dpsProperties.getMode().equals(group.mode()) && group.rivenFree() != null
                && positiveScore(group.rivenFree().score()))
            .flatMap(group -> CollUtil.emptyIfNull(group.rivens()).stream().filter(Objects::nonNull)
                .filter(row -> positiveScore(row.score()) && row.statIds() != null
                    && CollUtil.isNotEmpty(row.statIds().bonuses())
                    && row.statIds().bonuses().stream().allMatch(CharSequenceUtil::isNotBlank))
                .map(row -> dpsRow(group, row)))
            .sorted(GAIN_ORDER).distinct().toList();
    }

    /**
     * 检查{@code comparable}配装是否满足条件。
     *
     * @param row 当前操作使用的配装
     * @param buffs {@code buffs}
     * @param malus 负向修正
     * @param exact 精确
     * @return 检查通过时返回 true
     */
    private static boolean comparableBuild(BuildDTO row, List<String> buffs, String malus, boolean exact) {
        if (exact)
            return row.bonuses().size() == buffs.size() && new HashSet<>(row.bonuses()).equals(new HashSet<>(buffs))
                && malus.equals(row.malus());
        return row.bonuses().stream().anyMatch(buffs::contains);
    }

    /**
     * 检查正面分数是否满足条件。
     *
     * @param value 本次操作接收的值
     * @return 检查通过时返回 true
     */
    private static boolean positiveScore(Double value) {
        return value != null && value > 0 && Double.isFinite(value);
    }

    /**
     * 构造 WFSim 推荐榜的一条 DPS 展示数据。
     *
     * @param group 组
     * @param buildRawData 配装原始数据
     * @return 配装
     */
    private static BuildDTO dpsRow(GroupRawData group, BuildRawData buildRawData) {
        double baseline = group.rivenFree().score();
        return new BuildDTO(group.ruler(), group.mode(), baseline, buildRawData.score(),
            (buildRawData.score() / baseline - 1) * 100, safeWfsimUrl(buildRawData.link()),
            List.copyOf(buildRawData.statIds().bonuses()),
            CharSequenceUtil.blankToDefault(buildRawData.statIds().malus(), NO_MALUS));
    }

    /**
     * 返回安全WFSim URL。
     *
     * @param link 链接
     * @return 构造或解析后的地址
     */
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
