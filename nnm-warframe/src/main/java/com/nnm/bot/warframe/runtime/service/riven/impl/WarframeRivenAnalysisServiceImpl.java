package com.nnm.bot.warframe.runtime.service.riven.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.text.CharSequenceUtil;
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
import java.util.function.Predicate;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** 紫卡 OCR 业务解析；正式属性来自官方定义，人工别名与组合来自白名单。 */
@Service
@Slf4j
public class WarframeRivenAnalysisServiceImpl implements WarframeRivenAnalysisService {

    /** 查找紫卡分析配图。 */
    @Resource
    private WarframeImageResolver warframeImageResolver;

    private static final int COMPLETE_CARD = 100;
    /** 手机竖图复读时保留靠下的 64% 画面，包括卡名及段位。 */
    private static final double PHOTO_CROP_START = .36;

    /** 与 WM 共用已采纳的物品与别名索引，按装备身份确认卡名。 */
    @Resource
    private WarframeItemResolverService warframeItemResolverService;
    /** 管理端已采纳的词条别名与融合配方。 */
    @Resource
    private WarframeCommunityCatalogService warframeCommunityCatalogService;

    /** 读取官方词条定义及不同武器类别的数值系数。 */
    @Resource
    private WarframeRivenAttributeService warframeRivenAttributeService;
    /** 已采纳的武器族、具体变体与官方倾向。 */
    @Resource
    private WarframeRivenWeaponService warframeRivenWeaponService;
    /** 在命令准备阶段读取已确认武器的独立热门和配装资料。 */
    @Resource
    private WarframeRivenInsightsService warframeRivenInsightsService;

    /**
     * 保留原始证据，以多条实际数值共同推断缺失等级，并换算满级参考数值。
     *
     * @param ocrTextResult 文字识别。
     * @return 紫卡识别、属性分析与参考数值的展示结果。
     */
    @Override
    public WarframeRivenAnalysisVO analyze(OcrTextResult ocrTextResult) {
        long started = System.nanoTime();
        WarframeRivenWeaponMatcher rivenWeaponMatcher = createWeaponMatcher();
        WarframeRivenCardParser rivenCardParser = createCardParser(rivenWeaponMatcher);
        WarframeRivenCardDTO rivenCard = rivenCardParser.parse(ocrTextResult);
        WeaponMatch weaponMatch = rivenWeaponMatcher.match(rivenCard, rivenCardParser, true);
        // 武器确认后才读取武器族、类别和倾向。未确认时仍输出识别到的原始属性。
        LayoutDTO layout = rivenCard.layout();
        Integer rank = layout.rank();
        Integer masteryRank = rivenCard.masteryRank();
        boolean negativeAny = rivenCard.negativeAny();
        WarframeRivenFamilyDTO weaponFamily = weaponMatch.confirmed() && CharSequenceUtil.isNotBlank(weaponMatch.key())
            ? warframeRivenWeaponService.family(weaponMatch.key()).orElse(null) : null;
        WarframeRivenStatType weaponType = weaponFamily == null ? WarframeRivenStatType.UNKNOWN
            : WarframeRivenStatType.resolve(weaponFamily, warframeCommunityCatalogService.mappingTargets());
        Map<String, WarframeRivenAttributeDTO> definitions = rivenCardParser.definitions();
        Double disposition = weaponFamily == null || weaponFamily.disposition() == null ? null
            : weaponFamily.disposition().doubleValue();
        // 只在各条数值共同指向唯一等级时采用推算值，保留原始卡面证据。
        List<Integer> rankCandidates = rank == null
            ? WarframeRivenCardRules.possibleRanks(rivenCard.attributes(), definitions, layout, weaponType, disposition)
            : List.of();
        boolean rankInferred = rankCandidates.size() == 1;
        if (rankInferred) {
            rank = rankCandidates.getFirst();
            layout = layout.withRank(rank);
            rankCandidates = List.of();
        }
        // 评级只接收已识别属性，隐藏负面仅计入卡型并在展示时补行。
        List<TrendVO> trends = rivenCard.attributes().stream()
            .flatMap(attribute -> Arrays.stream(attribute.code().split(","))).distinct().map(definitions::get)
            .filter(Objects::nonNull)
            .map(definition -> new TrendVO(definition.effect(), weaponType.code(), definition.parameters())).toList();
        List<ReferenceRangeVO> ranges = WarframeRivenCardRules.ranges(rivenCard.attributes(), definitions, layout,
            weaponType, disposition, weaponMatch.key());
        log.info("紫卡本地解析结束 武器已确认={} 词条数={} 卡型齐备={} 解析耗时ms={}", weaponMatch.confirmed(), rivenCard.attributes().size(),
            layout.hasLayout(), TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
        WarframeRivenInsightsVO cardInsights =
            buildCardInsights(weaponMatch, weaponFamily, weaponType, disposition, rivenCard, definitions, layout);
        List<String> missing = new ArrayList<>();
        if (CharSequenceUtil.isBlank(weaponMatch.name())) {
            missing.add("weapon");
            if (CollUtil.isEmpty(weaponMatch.candidates())) {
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
        if (CollUtil.isEmpty(rivenCard.attributes()) && !negativeAny) {
            missing.add("attributes");
        }
        if (rivenCard.ambiguous()) {
            missing.add("attributesAmbiguous");
        }
        List<AttributeVO> displayRows = new ArrayList<>();
        for (AttributeDTO attribute : rivenCard.attributes()) {
            String name = WarframeRivenCardRules.displayName(attribute.code(), weaponType, attribute.displayName(),
                definitions.get(attribute.code()));
            displayRows.add(new AttributeVO(attribute.code(), name, attribute.value(), attribute.negative(),
                attribute.compound(), attribute.sourceLine(), attribute.valueStatus(), attribute.observedUnit()));
        }
        if (layout.hiddenNegative())
            displayRows.add(new AttributeVO(null, "隐藏词条", null, true, false, "???", null, null));
        List<LineAnalysisVO> lines = rivenCard.lines().stream()
            .map(line -> new LineAnalysisVO(line.sourceLine(), line.kind(), line.attributeCodes(), line.valueStatus()))
            .toList();
        return new WarframeRivenAnalysisVO(rivenCard.rawText(), rivenCard.rawLines(), weaponMatch.name(),
            weaponType.code(), weaponMatch.candidates(), weaponMatch.confirmed(), rank, rankInferred, rankCandidates,
            masteryRank, displayRows, negativeAny, trends, lines, missing, ranges, cardInsights,
            warframeImageResolver.resolveTextIcon(WarframeTextIconKeys.RIVEN, null));
    }

    /** 每次分析按当前采纳版本构建词表。 */
    private WarframeRivenCardParser createCardParser(WarframeRivenWeaponMatcher rivenWeaponMatcher) {
        return new WarframeRivenCardParser(warframeRivenAttributeService.definitions(),
            warframeCommunityCatalogService.rivenAliases(), name -> !rivenWeaponMatcher.exactWeapons(name).isEmpty());
    }

    /** 武器身份确认独立于卡面行解析和评级。 */
    private WarframeRivenWeaponMatcher createWeaponMatcher() {
        return new WarframeRivenWeaponMatcher(warframeRivenWeaponService, warframeItemResolverService,
            warframeCommunityCatalogService);
    }

    /** 同一张照片的多轮识别共用词表，只校验身份和卡面完整程度。 */
    @Override
    public OcrProfile ocrProfile() {
        WarframeRivenWeaponMatcher rivenWeaponMatcher = createWeaponMatcher();
        WarframeRivenCardParser rivenCardParser = createCardParser(rivenWeaponMatcher);
        return new OcrProfile(ocrTextResult -> {
            if (CharSequenceUtil.isBlank(ocrTextResult.text()))
                return 0;
            WarframeRivenCardDTO rivenCard = rivenCardParser.parse(ocrTextResult);
            boolean confirmed = rivenWeaponMatcher.match(rivenCard, rivenCardParser, false).confirmed();
            if (confirmed && rivenCard.complete())
                return COMPLETE_CARD;
            return (confirmed ? 10 : 0) + Math.min(rivenCard.valueCount(), 4);
        }, COMPLETE_CARD, PHOTO_CROP_START, false,
            original -> missingNegativeReview(original, rivenCardParser, rivenWeaponMatcher));
    }

    /** 仅当无负面卡型无法解释正面数值，而带负面的系数可以解释时，才复核一次。 */
    private Predicate<OcrTextResult> missingNegativeReview(OcrTextResult original, WarframeRivenCardParser parser,
        WarframeRivenWeaponMatcher matcher) {
        WarframeRivenCardDTO card = parser.parse(original);
        LayoutDTO layout = card.layout();
        if (!card.photo() || !card.complete() || layout.negativeCount() != 0 || card.invalidRank())
            return null;
        WeaponMatch weapon = matcher.match(card, parser, false);
        if (!weapon.confirmed() || CharSequenceUtil.isBlank(weapon.key()))
            return null;
        WarframeRivenFamilyDTO family = warframeRivenWeaponService.family(weapon.key()).orElse(null);
        if (family == null || family.disposition() == null)
            return null;
        WarframeRivenStatType type =
            WarframeRivenStatType.resolve(family, warframeCommunityCatalogService.mappingTargets());
        double disposition = family.disposition().doubleValue();
        Map<String, WarframeRivenAttributeDTO> definitions = parser.definitions();
        if (!WarframeRivenCardRules.possibleRanks(card.attributes(), definitions, layout, type, disposition).isEmpty()
            || !WarframeRivenCardRules.corroboratesPhotoWeapon(card.attributes(), definitions,
                layout.withHiddenNegative(), type, disposition))
            return null;

        // 假设只用于触发复读。武器、原词条和倍率必须保持一致，不能靠系数虚构负面。
        return result -> {
            WarframeRivenCardDTO detail = parser.parse(result);
            if (!detail.complete() || detail.invalidRank() || detail.layout().negative().size() != 1
                || !layout.positive().equals(detail.layout().positive())
                || !Objects.equals(card.masteryRank(), detail.masteryRank())
                || !Objects.equals(layout.rank(), detail.layout().rank())
                || !weapon.key().equals(matcher.match(detail, parser, false).key()))
                return false;
            for (AttributeDTO row : card.attributes()) {
                if (detail.attributes().stream()
                    .noneMatch(item -> item.code().equals(row.code()) && Objects.equals(item.value(), row.value())
                        && Objects.equals(item.observedUnit(), row.observedUnit())))
                    return false;
            }
            return WarframeRivenCardRules.corroboratesPhotoWeapon(detail.attributes(), definitions, detail.layout(),
                type, disposition);
        };
    }

    /** 卡型和融合预览使用本地证据，推荐只按确认后的武器身份查询。 */
    private WarframeRivenInsightsVO buildCardInsights(WeaponMatch weaponMatch, WarframeRivenFamilyDTO weaponFamily,
        WarframeRivenStatType weaponType, Double disposition, WarframeRivenCardDTO rivenCard,
        Map<String, WarframeRivenAttributeDTO> definitions, LayoutDTO layout) {
        if (!weaponMatch.confirmed())
            return null;
        String layoutLabel = layout.hasLayout() ? layout.positive().size() + "+" + layout.negativeCount() + "-" : null;
        List<WeaponVO> compatible = weaponFamily == null ? List.of()
            : weaponFamily.compatible().stream()
                .map(row -> new WeaponVO(CharSequenceUtil.blankToDefault(row.nameZh(), row.nameEn()), row.nameEn(),
                    row.iconUrl()))
                .toList();
        List<SpliceVO> previews = WarframeRivenCardRules.previews(rivenCard.attributes(), definitions,
            warframeCommunityCatalogService.rivenSplices(), layout, weaponType, disposition);
        Map<String, String> names = WarframeRivenCardRules.attributeDisplayNames(definitions, weaponType);
        String variant = weaponFamily == null ? null : warframeRivenWeaponService.recommendationVariant(weaponFamily)
            .map(WarframeRivenWeaponDTO::nameEn).orElse(null);
        WarframeRivenInsightsQuery query =
            new WarframeRivenInsightsQuery(weaponFamily == null ? null : weaponFamily.selected().nameEn(), weaponType,
                weaponFamily == null ? null : weaponFamily.marketSlug(), variant);
        String dpsRepresentativeName =
            weaponFamily == null ? null : warframeRivenWeaponService.dpsRepresentativeName(weaponFamily);
        WarframeRivenReferencesVO references =
            warframeRivenInsightsService.references(query, dpsRepresentativeName, names);
        return new WarframeRivenInsightsVO(query.weaponEnglishName(), layoutLabel, disposition, compatible, previews,
            references.guidance(), references.dps());
    }
}
