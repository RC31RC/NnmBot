package com.nnm.bot.warframe.runtime.service.riven.impl;

import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeCommunityMappingScope;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeRivenSpliceFamily;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityRecordDTO.RivenSpliceDTO;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeCommunityCatalogService;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenAttributeDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenFamilyDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenWeaponDTO;
import com.nnm.bot.warframe.persistent.official.service.upgrades.WarframeRivenAttributeService;
import com.nnm.bot.warframe.persistent.official.service.upgrades.WarframeRivenWeaponService;
import com.nnm.bot.warframe.runtime.cache.WarframeRivenSharedCache;
import com.nnm.bot.warframe.runtime.constant.WarframeRivenErrorCode;
import com.nnm.bot.warframe.runtime.constant.WarframeRivenStatType;
import com.nnm.bot.warframe.runtime.parser.riven.WarframeRivenAttributeText;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketGuidanceDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketReportDTO.AttributeDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenReviewBasisDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenReviewBasisDTO.SnapshotDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenReviewBasisDTO.FamilyDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenReviewDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenReviewedBoardDTO;
import com.nnm.bot.warframe.runtime.pojo.query.riven.WarframeRivenInsightsQuery;
import com.nnm.bot.warframe.runtime.service.riven.WarframeRivenReviewService;
import jakarta.annotation.Resource;
import java.net.URI;
import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;

/** 仅接受目录中已确认的武器和词条，核验过程不访问外部网站。 */
@Service
public class WarframeRivenReviewServiceImpl implements WarframeRivenReviewService {
    /** 原生基础元素只有正面，融合产物同样不能作为负面。 */
    private static final Set<String> ELEMENTS = Set.of("heat_damage", "electric_damage", "toxin_damage", "cold_damage");
    /** 家族身份和代表变体。 */
    @Resource
    private WarframeRivenWeaponService warframeRivenWeaponService;
    /** 官方卡面参数。 */
    @Resource
    private WarframeRivenAttributeService warframeRivenAttributeService;
    /** 武器类别与融合方向。 */
    @Resource
    private WarframeCommunityCatalogService warframeCommunityCatalogService;
    /** 复用市场族键规则。 */
    @Resource
    private WarframeRivenMarketGuidance warframeRivenMarketGuidance;
    /** 读取原榜、原子更新核验结果。 */
    @Resource
    private WarframeRivenSharedCache warframeRivenSharedCache;
    /** 核验完成时间。 */
    @Resource
    private Clock clock;

    /** {@inheritDoc} */
    @Override
    public Map<String, FamilyDTO> catalog() {
        Map<String, FamilyDTO> catalog = new TreeMap<>();
        Map<WarframeCommunityMappingScope, Map<String, List<String>>> mappings =
            warframeCommunityCatalogService.mappingTargets();
        for (WarframeRivenFamilyDTO family : warframeRivenWeaponService.families()) {
            if (family.marketSlug() == null || family.marketSlug().isBlank())
                continue;
            WarframeRivenStatType type = WarframeRivenStatType.resolve(family, mappings);
            if (type == WarframeRivenStatType.UNKNOWN)
                continue;
            List<String> variants = catalog
                .computeIfAbsent(family.marketSlug(), ignored -> new FamilyDTO(new ArrayList<>(), type.code())).names();
            Stream.of(family.selected().nameZh(), family.selected().nameEn())
                .filter(value -> value != null && !value.isBlank() && !variants.contains(value)).forEach(variants::add);
        }
        catalog.values().removeIf(entry -> entry.names().isEmpty());
        return catalog;
    }

    /** 维护时不用融合查询的容错匹配，重名或相似武器不能被误写。 */
    private WarframeRivenInsightsQuery resolve(String name) {
        List<WarframeRivenFamilyDTO> matches = warframeRivenWeaponService.families().stream()
            .filter(family -> family.marketSlug() != null && !family.marketSlug().isBlank())
            .filter(family -> name.equalsIgnoreCase(family.marketSlug())
                || name.equalsIgnoreCase(family.selected().nameZh())
                || name.equalsIgnoreCase(family.selected().nameEn()))
            .toList();
        BusinessAssert.isTrue(!matches.isEmpty(), WarframeRivenErrorCode.SPLICE_WEAPON_NOT_FOUND);
        BusinessAssert.isTrue(matches.stream().map(WarframeRivenFamilyDTO::marketSlug).distinct().count() == 1,
            WarframeRivenErrorCode.SPLICE_WEAPON_AMBIGUOUS);
        WarframeRivenFamilyDTO family = matches.getFirst();
        WarframeRivenStatType type =
            WarframeRivenStatType.resolve(family, warframeCommunityCatalogService.mappingTargets());
        BusinessAssert.isTrue(type != WarframeRivenStatType.UNKNOWN,
            WarframeRivenErrorCode.SPLICE_WEAPON_TYPE_UNAVAILABLE);
        String variant =
            warframeRivenWeaponService.recommendationVariant(family).map(WarframeRivenWeaponDTO::nameEn).orElse(null);
        return WarframeRivenInsightsQuery.forMarketFamily(family, type, variant);
    }

    /** {@inheritDoc} */
    @Override
    public WarframeRivenReviewBasisDTO basis(String slug) {
        return loadBasis(resolve(slug));
    }

    /** 依据已采纳参数和配方区分原生与融合词条。原榜与发布日期必须来自同一轮。 */
    private WarframeRivenReviewBasisDTO loadBasis(WarframeRivenInsightsQuery query) {
        WarframeRivenStatType type = query.statType();
        WarframeRivenSpliceFamily category = WarframeRivenCardRules.spliceFamily(type);
        Map<String, WarframeRivenAttributeDTO> definitions =
            WarframeRivenAttributeText.indexCardDefinitions(warframeRivenAttributeService.definitions());
        Map<String, String> names = WarframeRivenCardRules.attributeDisplayNames(definitions, type);
        Map<String, String> positive = new LinkedHashMap<>();
        Map<String, String> negative = new LinkedHashMap<>();
        definitions.forEach((code, definition) -> {
            if (definition.parameters().stream()
                .noneMatch(parameter -> type.modPath().equals(parameter.rivenUniqueName())))
                return;
            if (!Boolean.TRUE.equals(definition.negativeOnly()))
                positive.put(code, names.get(code));
            if (!ELEMENTS.contains(code))
                negative.put(code, names.get(code));
        });
        // 同一个成品可能有多条配方，先排除全部成品，再按本武器适用的方向补入正面。
        List<RivenSpliceDTO> recipes = warframeCommunityCatalogService.rivenSplices();
        for (RivenSpliceDTO recipe : recipes) {
            negative.remove(recipe.resultAttribute());
            positive.remove(recipe.resultAttribute());
        }
        for (RivenSpliceDTO recipe : recipes) {
            String code = recipe.resultAttribute();
            if (category != null && names.containsKey(code) && (category.getCode().equals(recipe.weaponFamily())
                || WarframeRivenSpliceFamily.ANY.getCode().equals(recipe.weaponFamily())))
                positive.put(code, names.get(code));
        }
        String key = warframeRivenMarketGuidance.guidanceKey(query);
        SnapshotDTO snapshot = warframeRivenSharedCache.marketSnapshot(key);
        String previous = warframeRivenSharedCache.reviewed(query.marketSlug())
            .map(WarframeRivenReviewedBoardDTO::operation).orElse("");
        return new WarframeRivenReviewBasisDTO(query.marketSlug(), snapshot.round(), previous, snapshot.market(),
            positive, negative,
            recipes.stream()
                .filter(
                    recipe -> ELEMENTS.contains(recipe.firstAttribute()) && ELEMENTS.contains(recipe.secondAttribute()))
                .map(RivenSpliceDTO::resultAttribute).filter(positive::containsKey).distinct().toList(),
            snapshot.statistics());
    }

    /** {@inheritDoc} 手工输入和已授权的结构化委托共用最终校验。 */
    @Override
    public String publish(WarframeRivenReviewDTO review) {
        WarframeRivenInsightsQuery query = resolve(review.weapon().strip());
        WarframeRivenReviewBasisDTO basis = loadBasis(query);
        if (review.round() != null) {
            BusinessAssert.isTrue(review.weapon().equals(basis.slug()) && !review.round().isBlank()
                && review.reason().strip().length() >= 12 && review.reason().length() <= 500
                && !review.sources().isEmpty() && review.sources().size() <= 6
                && review.operation().matches("[a-f0-9]{32}"), WarframeRivenErrorCode.REVIEW_INVALID);
            BusinessAssert.isTrue(
                basis.statistics() != null && basis.statistics().listings() > 0 && basis.market() != null
                    && !basis.market().positive().isEmpty() && !basis.market().negative().isEmpty()
                    && review.round().equals(basis.round()) && review.previous().equals(basis.previous()),
                WarframeRivenErrorCode.REVIEW_CONFLICT);
        }
        // 负面榜只列可接受的代价。确认有害时允许留空，无需把缺少证据的备选补上。
        BusinessAssert.isTrue(
            review.positive().size() == WarframeRivenMarketRanking.DISPLAY_LIMIT
                && review.negative().size() <= WarframeRivenMarketRanking.DISPLAY_LIMIT,
            WarframeRivenErrorCode.REVIEW_INVALID);
        // 委托核验可保留证据不足的原始名次，不能把整榜标成全部确认。
        String notice = review.round() == null ? "市场热门词条已核验" : "综合挂牌与分项核验";
        WarframeRivenMarketGuidanceDTO board = new WarframeRivenMarketGuidanceDTO(
            codes(review.positive(), basis.positive()), codes(review.negative(), basis.negative()), notice);
        if (review.round() != null) {
            long hosts = review.sources().stream().map(WarframeRivenReviewServiceImpl::host).distinct().count();
            BusinessAssert.isTrue(hosts >= 2 || (review.sources().size() == 1 && singlePromotion(basis, board)),
                WarframeRivenErrorCode.REVIEW_INVALID);
        }
        // 依据只用于本次准入，原榜轮次只参与原子比较。任务详情由发起端保存。
        WarframeRivenReviewedBoardDTO publishedBoard =
            new WarframeRivenReviewedBoardDTO(board, review.operation(), clock.instant());
        BusinessAssert.isTrue(warframeRivenSharedCache.publishReview(basis.slug(),
            warframeRivenMarketGuidance.guidanceKey(query), basis.previous(), review.round(), publishedBoard),
            WarframeRivenErrorCode.REVIEW_CONFLICT);
        return basis.slug();
    }

    /** 单篇攻略只能上调一项有当轮需求的正属性。首个差异即插入位置，其余顺移，负面不变。 */
    static boolean singlePromotion(WarframeRivenReviewBasisDTO basis, WarframeRivenMarketGuidanceDTO board) {
        List<String> original = basis.market().positive();
        if (!board.negative().equals(basis.market().negative()) || original.size() != board.positive().size()) {
            return false;
        }
        for (int index = 0; index < original.size(); index++) {
            String code = board.positive().get(index);
            if (original.get(index).equals(code)) {
                continue;
            }
            AttributeDTO demand = basis.statistics().positive().get(code);
            if (basis.combinedElements().contains(code) || demand == null || demand.sellers() < 2
                || demand.highListings() < 1) {
                return false;
            }
            List<String> expected = new ArrayList<>(original);
            expected.remove(code);
            expected.add(index, code);
            return expected.subList(0, original.size()).equals(board.positive());
        }
        return false;
    }

    /** 只校验 HTTPS 来源并提取去重用的域名，不请求网页或持久化链接。 */
    private static String host(String source) {
        URI uri;
        try {
            uri = URI.create(source);
        } catch (IllegalArgumentException invalid) {
            throw new BusinessException(WarframeRivenErrorCode.REVIEW_INVALID, invalid);
        }
        BusinessAssert.isTrue(source.length() <= 512 && "https".equals(uri.getScheme()) && uri.getHost() != null
            && uri.getUserInfo() == null, WarframeRivenErrorCode.REVIEW_INVALID);
        return uri.getHost().toLowerCase(Locale.ROOT).replaceFirst("^www\\.", "");
    }

    /** 同一侧先解析再去重；不同流派允许对同一词条有相反偏好。 */
    private static List<String> codes(List<String> values, Map<String, String> allowed) {
        List<String> codes = new ArrayList<>();
        for (String value : values) {
            List<String> matches = allowed.entrySet().stream()
                .filter(entry -> entry.getKey().equals(value.strip()) || value.strip().equals(entry.getValue()))
                .map(Map.Entry::getKey).toList();
            BusinessAssert.isTrue(matches.size() == 1 && !codes.contains(matches.getFirst()),
                WarframeRivenErrorCode.REVIEW_INVALID);
            codes.add(matches.getFirst());
        }
        return List.copyOf(codes);
    }
}
