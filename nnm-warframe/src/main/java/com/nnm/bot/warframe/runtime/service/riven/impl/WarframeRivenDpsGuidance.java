package com.nnm.bot.warframe.runtime.service.riven.impl;

import com.nnm.bot.warframe.runtime.constant.WarframeRivenStatType;
import com.nnm.bot.warframe.runtime.parser.riven.WarframeRivenAttributeText;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeCommunityMappingScope;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeCommunityCatalogService;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenAttributeDTO;
import com.nnm.bot.warframe.persistent.official.service.upgrades.WarframeRivenAttributeService;
import com.nnm.bot.warframe.runtime.cache.WarframeRivenSharedCache;
import com.nnm.bot.warframe.runtime.client.riven.WarframeRivenDpsClient;
import com.nnm.bot.warframe.runtime.config.riven.WarframeRivenDpsProperties;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenDpsSnapshotDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenDpsSnapshotDTO.StatDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenDpsSnapshotDTO.WeaponDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenDpsSnapshotDTO.WinnerDTO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO.DpsVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO.DpsStatVO;
import com.nnm.bot.warframe.runtime.rawdata.riven.RivenDpsMcpResponseRawData.RowRawData;
import jakarta.annotation.Resource;
import java.net.URI;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/** 后台发布 WFSim 第一名和领先配装的词条摘要，命令使用已发布结果。 */
@Component
class WarframeRivenDpsGuidance {
    private static final String WEAPON_SEARCH_TOOL = "builder_weapons_find";
    private static final String LEADERBOARD_TOOL = "builder_board_read";
    private static final String CACHE_PREFIX = "wfsim-v1:";
    private static final String BEST_BUILD_WITH_STATS = "best-build-v2:";
    private static final String FIRST_BUILD_ONLY = "best-build-v1:";
    /** WFSim 的榜单工具每组最多接受二十行。 */
    private static final int BOARD_SAMPLE_LIMIT = 20;
    private static final int STAT_DISPLAY_LIMIT = 4;
    private static final String RETIRED_BASE_BOARD = "recommendation-v1:";
    private static final String NO_MALUS = "none";
    private static final Map<String, String> MODE_NAMES = Map.of("base", "基础形态", "incarnon", "灵化形态", "cycle", "灵化循环",
        "incarnon_cycle", "灵化循环", "alternate", "副模式", "alternate_cycle", "副模式循环");

    /** 请求 WFSim 已发布的排名。 */
    @Resource
    private WarframeRivenDpsClient warframeRivenDpsClient;
    /** 固定测试基准和接口来源。 */
    @Resource
    private WarframeRivenDpsProperties warframeRivenDpsProperties;
    /** 校准 WFSim 与官方词条编码的对应关系。 */
    @Resource
    private WarframeCommunityCatalogService warframeCommunityCatalogService;
    /** 提供已采纳的官方词条。 */
    @Resource
    private WarframeRivenAttributeService warframeRivenAttributeService;
    /** 读取已发布的单一结果。 */
    @Resource
    private WarframeRivenSharedCache warframeRivenSharedCache;

    /** @return 该武器的领先组合与词条摘要，尚未生成摘要时仍可读旧第一名。 */
    DpsVO dps(String name, WarframeRivenStatType type, Map<String, String> names) {
        if (!warframeRivenDpsProperties.isEnabled() || CharSequenceUtil.isBlank(name))
            return null;
        return warframeRivenSharedCache
            .latest(recommendationKey(name), WarframeRivenDpsSnapshotDTO.class).or(() -> warframeRivenSharedCache
                .latest(boardKey(name, FIRST_BUILD_ONLY), WarframeRivenDpsSnapshotDTO.class))
            .filter(snapshot -> snapshot.winner() != null).map(snapshot -> {
                WinnerDTO winner = snapshot.winner();
                Map<String, String> labels = displayNames(snapshot, type, names);
                return new DpsVO(name, benchmarkName(), MODE_NAMES.getOrDefault(winner.mode(), winner.mode()),
                    winner.score(), winner.bonuses().stream().map(code -> labels.getOrDefault(code, code)).toList(),
                    winner.malus() == null ? null : labels.getOrDefault(winner.malus(), winner.malus()), winner.url(),
                    snapshot.sampleCount(), display(snapshot.positive(), labels), display(snapshot.negative(), labels));
            }).orElse(null);
    }

    /** 已发布的快照可能含有待采纳的上游编码。映射补齐后直接在读取时解析，无需等待下一次日榜。 */
    private Map<String, String> displayNames(WarframeRivenDpsSnapshotDTO snapshot, WarframeRivenStatType type,
        Map<String, String> names) {
        WinnerDTO winner = snapshot.winner();
        Stream<String> winnerCodes = Stream.concat(winner.bonuses().stream(), Stream.ofNullable(winner.malus()));
        Stream<String> frequencyCodes =
            Stream.concat(snapshot.positive().stream(), snapshot.negative().stream()).map(StatDTO::code);
        if (Stream.concat(winnerCodes, frequencyCodes).allMatch(names::containsKey))
            return names;
        Map<String, String> labels = new HashMap<>(names);
        officialCodes(type).forEach((external, code) -> {
            if (names.containsKey(code))
                labels.putIfAbsent(external, names.get(code));
        });
        return labels;
    }

    /** 将榜单中的官方词条编码解析为当前语言的名称。 */
    private static List<DpsStatVO> display(List<StatDTO> stats, Map<String, String> names) {
        return stats.stream()
            .map(stat -> new DpsStatVO(names.getOrDefault(stat.code(), stat.code()), stat.appearances())).toList();
    }

    /** @return 武器身份查找的日内缓存键。 */
    String identityKey(String name) {
        return CACHE_PREFIX + warframeRivenDpsProperties.getBaseUrl() + ":weapon:"
            + WarframeNameNormalizer.phrase(name);
    }

    /** @return 按固定基准及武器区分的唯一发布键。 */
    String recommendationKey(String name) {
        return boardKey(name, BEST_BUILD_WITH_STATS);
    }

    /** 使用同一个基准和武器身份构造相应格式的快照键。 */
    private String boardKey(String name, String format) {
        return CACHE_PREFIX + warframeRivenDpsProperties.getBaseUrl() + ":" + format
            + WarframeNameNormalizer.phrase(name) + ":" + warframeRivenDpsProperties.getRuler();
    }

    /**
     * @param name 已采纳的武器变体名称
     * @return 由其跨形态第一名替换的旧基础形态及卡型榜单键
     */
    List<String> supersededBoards(String name) {
        String scope = CACHE_PREFIX + warframeRivenDpsProperties.getBaseUrl() + ":" + RETIRED_BASE_BOARD
            + WarframeNameNormalizer.phrase(name) + ":" + warframeRivenDpsProperties.getRuler() + ":base:";
        return List.of(scope + "any", scope + NO_MALUS, boardKey(name, FIRST_BUILD_ONLY));
    }

    /** @return 唯一匹配的 WFSim 身份或明确的空身份；请求失败由刷新任务重试。 */
    Optional<WeaponDTO> fetchIdentity(String name) {
        String normalizedName = WarframeNameNormalizer.phrase(name);
        return warframeRivenDpsClient.read(WEAPON_SEARCH_TOOL, Map.of("query", name, "limit", 5))
            .filter(found -> Boolean.TRUE.equals(found.ok()) && found.rows() != null).map(found -> {
                List<String> exact = found.rows().stream().filter(Objects::nonNull)
                    .filter(row -> normalizedName.equals(WarframeNameNormalizer.phrase(row.name()))).map(RowRawData::id)
                    .filter(CharSequenceUtil::isNotBlank).distinct().toList();
                return new WeaponDTO(exact.size() == 1 ? exact.getFirst() : "");
            });
    }

    /** @return 同一基准的第一名及词条摘要，保留足够样本才发布统计。 */
    Optional<WarframeRivenDpsSnapshotDTO> fetchRecommendation(String weapon, WarframeRivenStatType type) {
        if (weapon.isEmpty())
            return Optional.of(new WarframeRivenDpsSnapshotDTO(null, 0, List.of(), List.of()));
        return warframeRivenDpsClient
            .read(LEADERBOARD_TOOL,
                Map.of("weapon", weapon, "ruler", warframeRivenDpsProperties.getRuler(), "riven", "with", "limit",
                    BOARD_SAMPLE_LIMIT, "distinct", true, "pooled", true))
            .filter(board -> Boolean.TRUE.equals(board.ok()) && weapon.equalsIgnoreCase(board.weapon())
                && board.rows() != null)
            .flatMap(board -> {
                if (board.rows().isEmpty())
                    return Optional.of(new WarframeRivenDpsSnapshotDTO(null, 0, List.of(), List.of()));
                List<RowRawData> rows = board.rows().stream().filter(Objects::nonNull)
                    .filter(row -> row.rank() != null && row.rank() > 0 && Boolean.TRUE.equals(row.riven())
                        && warframeRivenDpsProperties.getRuler().equals(row.rulerId()) && row.score() != null
                        && Double.isFinite(row.score()) && row.score() > 0 && CharSequenceUtil.isNotBlank(row.mode())
                        && row.rivenStats() != null && CollUtil.isNotEmpty(row.rivenStats().bonuses())
                        && row.rivenStats().bonuses().stream().allMatch(CharSequenceUtil::isNotBlank))
                    .sorted(Comparator.comparingInt(RowRawData::rank)).limit(BOARD_SAMPLE_LIMIT).toList();
                if (rows.isEmpty() || rows.getFirst().rank() != 1)
                    return Optional.empty();
                Map<String, String> codes = officialCodes(type);
                List<WinnerDTO> distinct = rows.stream().map(row -> build(row, codes))
                    .collect(Collectors.toMap(
                        build -> List.of(String.join(",", build.bonuses().stream().sorted().toList()),
                            Objects.toString(build.malus(), "")),
                        build -> build, (earlier, ignored) -> earlier, LinkedHashMap::new))
                    .values().stream().toList();
                List<StatDTO> positive = distinct.size() < 2 ? List.of()
                    : rank(distinct.stream().flatMap(build -> build.bonuses().stream().distinct()));
                List<StatDTO> negative = distinct.size() < 2 ? List.of()
                    : rank(distinct.stream().map(WinnerDTO::malus).filter(Objects::nonNull));
                return Optional
                    .of(new WarframeRivenDpsSnapshotDTO(distinct.getFirst(), distinct.size(), positive, negative));
            });
    }

    /** @return 固定基准的显示名称。 */
    private String benchmarkName() {
        return "standard_single_target".equals(warframeRivenDpsProperties.getRuler()) ? "标准单体"
            : warframeRivenDpsProperties.getRuler();
    }

    /** 建立 WFSim 词条与已采纳官方词条编码的映射。 */
    private Map<String, String> officialCodes(WarframeRivenStatType type) {
        WarframeCommunityMappingScope scope = WarframeCommunityMappingScope.RIVEN_WFSIM;
        Map<WarframeCommunityMappingScope, Map<String, List<String>>> mappings =
            warframeCommunityCatalogService.mappingTargets();
        String family = type.recommendationCode();
        Map<String, String> canonical = new HashMap<>();
        warframeRivenAttributeService.definitions().stream().filter(WarframeRivenAttributeText::cardAttribute)
            .map(WarframeRivenAttributeDTO::code).sorted().forEach(code -> {
                String upstream =
                    scope.target(mappings, family + ":" + code).or(() -> scope.target(mappings, code)).orElse(code);
                canonical.putIfAbsent(upstream, code);
            });
        return canonical;
    }

    /** 将一套配装映射到官方词条，供首位展示和本轮统计。 */
    private static WinnerDTO build(RowRawData row, Map<String, String> canonical) {
        String malus = row.rivenStats().malus();
        return new WinnerDTO(row.mode(), row.score(),
            row.rivenStats().bonuses().stream().map(code -> canonical.getOrDefault(code, code)).toList(),
            CharSequenceUtil.isBlank(malus) || NO_MALUS.equals(malus) ? null : canonical.getOrDefault(malus, malus),
            safeWfsimUrl(row.link()));
    }

    /** 只保存出现次数最多的词条，同次数优先保留排名更靠前的配装所用词条。 */
    private static List<StatDTO> rank(Stream<String> codes) {
        Map<String, Long> occurrences = new LinkedHashMap<>();
        codes.forEach(code -> occurrences.merge(code, 1L, Long::sum));
        return occurrences.entrySet().stream().sorted(Map.Entry.<String, Long>comparingByValue().reversed())
            .limit(STAT_DISPLAY_LIMIT).map(entry -> new StatDTO(entry.getKey(), entry.getValue())).toList();
    }

    /** @return WFSim 可直接打开的榜单链接。 */
    private static String safeWfsimUrl(String link) {
        if (CharSequenceUtil.isBlank(link))
            return null;
        try {
            URI uri = URI.create(link);
            if ("https".equalsIgnoreCase(uri.getScheme()) && "wfsim.app".equalsIgnoreCase(uri.getHost())
                && uri.getUserInfo() == null)
                return link;
        } catch (IllegalArgumentException ignored) {
            // 链接无效时其余已验证结果仍可用。
        }
        return null;
    }
}
