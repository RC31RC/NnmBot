package com.nnm.bot.warframe.runtime.service.riven.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.text.CharSequenceUtil;
import cn.hutool.core.util.StrUtil;
import com.nnm.bot.common.ocr.OcrProfile;
import com.nnm.bot.common.ocr.OcrTextResult;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeCommunityCatalogService;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeItemResolverService;
import com.nnm.bot.warframe.persistent.official.constant.WarframeTextIconKeys;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenAttributeDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenFamilyDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenWeaponDTO;
import com.nnm.bot.warframe.persistent.official.service.image.WarframeImageResolver;
import com.nnm.bot.warframe.persistent.official.service.upgrades.WarframeRivenAttributeService;
import com.nnm.bot.warframe.persistent.official.service.upgrades.WarframeRivenWeaponService;
import com.nnm.bot.warframe.runtime.constant.WarframeRivenStatType;
import com.nnm.bot.warframe.runtime.parser.riven.WarframeRivenCardParser;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenCardDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenCardDTO.AttributeDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenCardDTO.LayoutDTO;
import com.nnm.bot.warframe.runtime.pojo.query.riven.WarframeRivenInsightsQuery;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenAnalysisVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenAnalysisVO.AttributeVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenAnalysisVO.LineAnalysisVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenAnalysisVO.ReferenceRangeVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenAnalysisVO.TrendVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO.SpliceVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO.WeaponVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenReferencesVO;
import com.nnm.bot.warframe.runtime.service.riven.WarframeRivenAnalysisService;
import com.nnm.bot.warframe.runtime.service.riven.WarframeRivenInsightsService;
import com.nnm.bot.warframe.runtime.service.riven.impl.WarframeRivenWeaponMatcher.WeaponMatch;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** 紫卡 OCR 业务解析；正式属性来自官方定义，人工别名与组合来自白名单。 */
@Service
@Slf4j
public class WarframeRivenAnalysisServiceImpl implements WarframeRivenAnalysisService {

    /** 查找紫卡分析配图。 */
    @Resource
    private WarframeImageResolver imageResolver;

    private static final int COMPLETE_CARD = 100;
    /** 手机竖图复读时保留靠下的 64% 画面，包括卡名及段位。 */
    private static final double PHOTO_CROP_START = .36;

    /** 与 WM 共用已采纳的物品与别名索引，按装备身份确认卡名。 */
    @Resource
    private WarframeItemResolverService itemResolver;
    /** 管理端已采纳的词条别名与融合配方。 */
    @Resource
    private WarframeCommunityCatalogService communityCatalog;

    /** 读取官方词条定义及不同武器类别的数值系数。 */
    @Resource
    private WarframeRivenAttributeService attributeService;
    /** 已采纳的武器族、具体变体与官方倾向。 */
    @Resource
    private WarframeRivenWeaponService weaponCatalog;
    /** 在命令准备阶段读取已确认武器的独立热门和配装资料。 */
    @Resource
    private WarframeRivenInsightsService insightsService;

    /**
     * 保留原始证据，以多条实际数值共同推断缺失等级，并换算满级参考数值。
     *
     * @param ocr 文字识别。
     * @return 紫卡识别、属性分析与参考数值的展示结果。
     */
    @Override
    public WarframeRivenAnalysisVO analyze(OcrTextResult ocr) {
        long started = System.nanoTime();
        WarframeRivenCardParser parser = cardParser();
        WarframeRivenCardDTO parsed = parser.parse(ocr);
        WeaponMatch weapon = weaponMatcher().match(parsed, parser, true);
        LayoutDTO card = parsed.layout();
        Integer rank = card.rank();
        Integer masteryRank = parsed.masteryRank();
        boolean negativeAny = parsed.negativeAny();
        WarframeRivenFamilyDTO family = weapon.confirmed() && CharSequenceUtil.isNotBlank(weapon.key())
            ? weaponCatalog.family(weapon.key()).orElse(null) : null;
        WarframeRivenStatType type = family == null ? WarframeRivenStatType.UNKNOWN
            : WarframeRivenStatType.resolve(family, communityCatalog.mappingTargets());
        Map<String, WarframeRivenAttributeDTO> definitions = parser.definitions();
        Double disposition = family == null || family.disposition() == null ? null : family.disposition().doubleValue();
        // 只在各条数值共同指向唯一等级时采用推算值，保留原始卡面证据。
        List<Integer> rankCandidates = rank == null
            ? WarframeRivenCardRules.possibleRanks(parsed.attributes(), definitions, card, type, disposition)
            : List.of();
        boolean rankInferred = rankCandidates.size() == 1;
        if (rankInferred) {
            rank = rankCandidates.getFirst();
            card = card.withRank(rank);
            rankCandidates = List.of();
        }
        List<TrendVO> trends = findTrends(parsed.attributes(), type.code(), definitions);
        List<ReferenceRangeVO> ranges = WarframeRivenCardRules.ranges(parsed.attributes(), definitions, card,
            type, disposition, weapon.key());
        log.info("紫卡本地解析结束 武器已确认={} 词条数={} 卡型齐备={} 解析耗时ms={}", weapon.confirmed(), parsed.attributes().size(),
            card.hasLayout(), elapsedMillis(started));
        WarframeRivenInsightsVO insights = insights(weapon, family, type, disposition, parsed, definitions, card);
        List<String> missing = new ArrayList<>();
        if (CharSequenceUtil.isBlank(weapon.name())) {
            missing.add("weapon");
            if (CollUtil.isEmpty(weapon.candidates())) {
                missing.add("weaponCandidate");
            }
        }
        if (rank == null) {
            missing.add("cardRank");
            missing.add("rank");
        }
        if (masteryRank == null) {
            missing.add("masteryRank");
        }
        if (CollUtil.isEmpty(parsed.attributes()) && !negativeAny) {
            missing.add("attributes");
        }
        if (parsed.ambiguous()) {
            missing.add("attributesAmbiguous");
        }
        List<AttributeVO> displayRows = parsed.attributes().stream()
            .map(row -> displayAttribute(row, type, definitions.get(row.code()))).toList();
        List<LineAnalysisVO> lines = parsed.lines().stream()
            .map(line -> new LineAnalysisVO(line.sourceLine(), line.kind(), line.attributeCodes(), line.valueStatus()))
            .toList();
        return new WarframeRivenAnalysisVO(parsed.rawText(), parsed.rawLines(), weapon.name(),
            type.code(), weapon.candidates(), weapon.confirmed(), rank,
            rankInferred, rankCandidates, masteryRank, displayRows, negativeAny, trends, lines, missing,
            ranges, insights, imageResolver.resolveTextIcon(WarframeTextIconKeys.RIVEN, null));
    }

    /** 每次分析按当前采纳版本构建词表。 */
    private WarframeRivenCardParser cardParser() {
        return new WarframeRivenCardParser(attributeService.definitions(), communityCatalog.rivenAliases());
    }

    /** 武器身份确认独立于卡面行解析和评级。 */
    private WarframeRivenWeaponMatcher weaponMatcher() {
        return new WarframeRivenWeaponMatcher(weaponCatalog, itemResolver, communityCatalog);
    }

    /** 同一张照片的多轮识别共用词表，只校验身份和卡面完整程度。 */
    @Override
    public OcrProfile ocrProfile() {
        WarframeRivenCardParser parser = cardParser();
        WarframeRivenWeaponMatcher matcher = weaponMatcher();
        return new OcrProfile(candidate -> scoreCard(candidate, parser, matcher), COMPLETE_CARD, PHOTO_CROP_START, false);
    }

    /** 评分不请求推荐、市场或配装资料。 */
    private static int scoreCard(OcrTextResult ocr, WarframeRivenCardParser parser, WarframeRivenWeaponMatcher matcher) {
        if (CharSequenceUtil.isBlank(ocr.text()))
            return 0;
        WarframeRivenCardDTO evidence = parser.parse(ocr);
        boolean confirmed = matcher.match(evidence, parser, false).confirmed();
        if (confirmed && evidence.complete())
            return COMPLETE_CARD;
        return (confirmed ? 10 : 0) + Math.min(evidence.valueCount(), 4);
    }

    /** 组合简称拆回正式编码，保留各自的官方参数。 */
    private static List<TrendVO> findTrends(List<AttributeDTO> parsed, String type,
        Map<String, WarframeRivenAttributeDTO> definitions) {
        return parsed.stream().flatMap(attribute -> Arrays.stream(attribute.code().split(","))).distinct()
            .map(definitions::get).filter(Objects::nonNull)
            .map(definition -> new TrendVO(definition.effect(), type, definition.parameters())).toList();
    }

    /** 已确认类别的共享词条在展示边界改名，不改变原文和卡面值。 */
    private static AttributeVO displayAttribute(AttributeDTO attribute, WarframeRivenStatType type,
        WarframeRivenAttributeDTO definition) {
        String name = WarframeRivenCardRules.displayName(attribute.code(), type, attribute.displayName(), definition);
        return new AttributeVO(attribute.code(), name, attribute.value(), attribute.negative(), attribute.compound(),
            attribute.sourceLine(), attribute.valueStatus(), attribute.observedUnit());
    }

    /** 卡型和融合预览使用本地证据，推荐只按确认后的武器身份查询。 */
    private WarframeRivenInsightsVO insights(WeaponMatch weapon, WarframeRivenFamilyDTO family, WarframeRivenStatType type,
        Double disposition, WarframeRivenCardDTO parsed, Map<String, WarframeRivenAttributeDTO> definitions, LayoutDTO card) {
        if (!weapon.confirmed())
            return null;
        String layout = card.hasLayout() ? card.positive().size() + "+" + card.negative().size() + "-" : null;
        List<WeaponVO> compatible = family == null ? List.of()
            : family.compatible().stream()
                .map(row -> new WeaponVO(CharSequenceUtil.blankToDefault(row.nameZh(), row.nameEn()), row.nameEn(),
                    row.iconUrl()))
                .toList();
        List<WarframeRivenInsightsVO.SpliceVO> previews = WarframeRivenCardRules.previews(parsed.attributes(),
            definitions, communityCatalog.rivenSplices(), card, type, disposition);
        Map<String, String> names = definitions.values().stream()
                .collect(Collectors.toUnmodifiableMap(WarframeRivenAttributeDTO::code,
                    row -> WarframeRivenCardRules.displayName(row.code(), type,
                        StrUtil.removePrefix(CharSequenceUtil.blankToDefault(row.effect(), row.code()), "+"), row)));
        String variant = family == null ? null
            : weaponCatalog.recommendationVariant(family).map(WarframeRivenWeaponDTO::nameEn).orElse(null);
        WarframeRivenInsightsQuery query = new WarframeRivenInsightsQuery(family == null ? null : family.selected().nameEn(),
            type, family == null ? null : family.marketSlug(), variant);
        String dpsRepresentativeName = family == null ? null : weaponCatalog.dpsRepresentativeName(family);
        WarframeRivenReferencesVO references = insightsService.references(query, dpsRepresentativeName, names);
        return new WarframeRivenInsightsVO(query.weaponEnglishName(), layout, disposition, compatible, previews,
            references.guidance(), references.dps());
    }

    /**
     * 计算或读取耗时（毫秒）。
     *
     * @param started 开始时刻
     * @return 截至当前的耗时（毫秒）
     */
    private static long elapsedMillis(long started) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
    }
}
