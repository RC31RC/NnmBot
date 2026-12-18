package com.nnm.bot.warframe.runtime.service.riven.impl;

import com.nnm.bot.warframe.runtime.parser.riven.WarframeRivenAttributeText;
import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeRivenSpliceFamily;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityRecordDTO.RivenSpliceDTO;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeCommunityCatalogService;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenAttributeDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenFamilyDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenWeaponDTO;
import com.nnm.bot.warframe.persistent.official.service.image.WarframeImageResolver;
import com.nnm.bot.warframe.persistent.official.service.upgrades.WarframeRivenAttributeService;
import com.nnm.bot.warframe.persistent.official.service.upgrades.WarframeRivenWeaponService;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.WeaponNameMatch;
import com.nnm.bot.warframe.runtime.constant.WarframeRivenAnalysisConstants.SpliceLayout;
import com.nnm.bot.warframe.runtime.constant.WarframeRivenErrorCode;
import com.nnm.bot.warframe.runtime.constant.WarframeRivenStatType;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionWeaponDTO;
import com.nnm.bot.warframe.runtime.pojo.query.riven.WarframeRivenInsightsQuery;
import com.nnm.bot.warframe.runtime.pojo.query.riven.WarframeRivenSpliceQuery;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenReferencesVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenSpliceVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenSpliceVO.DirectionVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenSpliceVO.RecipeVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenSpliceVO.StatVO;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketWeaponMatcher;
import com.nnm.bot.warframe.runtime.service.riven.WarframeRivenInsightsService;
import com.nnm.bot.warframe.runtime.service.riven.WarframeRivenSpliceService;
import jakarta.annotation.Resource;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/** 复用市场武器名匹配，以受管类别和配方确认融合方向。 */
@Service
public class WarframeRivenSpliceServiceImpl implements WarframeRivenSpliceService {
    private static final int MAX_WEAPON_NAME_LENGTH = 200;

    /** 提供已采纳的武器变体及其紫卡类别。 */
    @Resource
    private WarframeRivenWeaponService warframeRivenWeaponService;
    /** 与 zk 共用中文名、英文名和别名匹配。 */
    @Resource
    private WarframeMarketWeaponMatcher warframeMarketWeaponMatcher;
    /** 读取已审核的融合配方。 */
    @Resource
    private WarframeCommunityCatalogService warframeCommunityCatalogService;
    /** 读取原料和结果词条的名称。 */
    @Resource
    private WarframeRivenAttributeService warframeRivenAttributeService;
    /** 按官方词条说明的标记解析元素图标。 */
    @Resource
    private WarframeImageResolver warframeImageResolver;
    /** 读取日刷新发布的市场热门词条和 WFSim 排行。 */
    @Resource
    private WarframeRivenInsightsService warframeRivenInsightsService;

    /** {@inheritDoc} 先确认融合方向，再按同一武器族读取已发布的推荐。 */
    @Override
    public WarframeRivenSpliceVO find(WarframeRivenSpliceQuery warframeRivenSpliceQuery) {
        String weaponName = warframeRivenSpliceQuery.weaponName();
        BusinessAssert.isTrue(
            CharSequenceUtil.isNotBlank(weaponName) && weaponName.strip().length() <= MAX_WEAPON_NAME_LENGTH,
            WarframeRivenErrorCode.SPLICE_WEAPON_QUERY_INVALID);
        WarframeRivenFamilyDTO family = selectWeapon(weaponName.strip());
        WarframeRivenStatType rivenType =
            WarframeRivenStatType.resolve(family, warframeCommunityCatalogService.mappingTargets());
        WarframeRivenSpliceFamily recipeFamily = WarframeRivenCardRules.spliceFamily(rivenType);
        BusinessAssert.isTrue(recipeFamily != null, WarframeRivenErrorCode.SPLICE_WEAPON_TYPE_UNAVAILABLE);

        List<RivenSpliceDTO> recipes = warframeCommunityCatalogService.rivenSplices();
        BusinessAssert.isTrue(!recipes.isEmpty(), WarframeRivenErrorCode.SPLICE_CATALOG_UNAVAILABLE);
        // 配方范围决定能否融合。缺失的数值系数仅影响数值估算，仍应展示已审核的方向。
        Map<String, WarframeRivenAttributeDTO> definitions =
            WarframeRivenAttributeText.indexCardDefinitions(warframeRivenAttributeService.definitions());
        Map<String, String> attributeNames = WarframeRivenCardRules.attributeDisplayNames(definitions, rivenType);
        List<RivenSpliceDTO> applicable =
            recipes.stream().filter(recipe -> recipeFamily.getCode().equals(recipe.weaponFamily())
                || WarframeRivenSpliceFamily.ANY.getCode().equals(recipe.weaponFamily())).toList();
        List<DirectionVO> directions =
            directions(family, rivenType, warframeRivenSpliceQuery.layout(), applicable, definitions, attributeNames);
        WarframeRivenWeaponDTO weapon = family.selected();
        String displayName = CharSequenceUtil.firstNonBlank(weapon.nameZh(), weapon.nameEn(), weapon.uniqueName());
        String variant =
            warframeRivenWeaponService.recommendationVariant(family).map(WarframeRivenWeaponDTO::nameEn).orElse(null);
        // 武器名查询没有实际卡面。推荐只用武器族、变体和已发布的榜单。
        WarframeRivenInsightsQuery query =
            new WarframeRivenInsightsQuery(weapon.nameEn(), rivenType, family.marketSlug(), variant);
        WarframeRivenReferencesVO references = warframeRivenInsightsService.references(query,
            warframeRivenWeaponService.dpsRepresentativeName(family), attributeNames);
        return new WarframeRivenSpliceVO(displayName, warframeRivenSpliceQuery.layout().label(), directions,
            references);
    }

    /** 同族变体共用适用类别，跨族重名时请用户确认具体武器。 */
    private WarframeRivenFamilyDTO selectWeapon(String weaponName) {
        List<WarframeRivenFamilyDTO> families = warframeRivenWeaponService.families();
        BusinessAssert.isTrue(!families.isEmpty(), WarframeRivenErrorCode.SPLICE_CATALOG_UNAVAILABLE);
        Map<String, WarframeRivenFamilyDTO> familiesByWeapon =
            families.stream().collect(Collectors.toMap(family -> family.selected().uniqueName(), Function.identity()));
        List<WarframeMarketAuctionWeaponDTO> weapons = families.stream().map(family -> {
            WarframeRivenWeaponDTO selected = family.selected();
            return new WarframeMarketAuctionWeaponDTO(
                CharSequenceUtil.blankToDefault(family.marketSlug(), selected.uniqueName()), selected.uniqueName(),
                selected.nameEn(), selected.nameZh());
        }).toList();
        List<WarframeMarketAuctionWeaponDTO> matches =
            warframeMarketWeaponMatcher.match(weaponName, weapons, WeaponNameMatch.TYPO);
        BusinessAssert.isTrue(!matches.isEmpty(), WarframeRivenErrorCode.SPLICE_WEAPON_NOT_FOUND);
        BusinessAssert.isTrue(
            matches.stream().map(match -> familiesByWeapon.get(match.gameRef()).compatible()).distinct().count() == 1,
            WarframeRivenErrorCode.SPLICE_WEAPON_AMBIGUOUS);
        WarframeMarketAuctionWeaponDTO selected = matches.stream()
            .min(Comparator
                .comparingInt((WarframeMarketAuctionWeaponDTO weapon) -> CharSequenceUtil.length(weapon.nameEn()))
                .thenComparing(WarframeMarketAuctionWeaponDTO::gameRef))
            .orElseThrow();
        return familiesByWeapon.get(selected.gameRef());
    }

    /** 元素配方按两个可查询的原料双向归组，其他配方沿用目录顺序。每种词条只解析一次。 */
    private List<DirectionVO> directions(WarframeRivenFamilyDTO family, WarframeRivenStatType type, SpliceLayout layout,
        List<RivenSpliceDTO> recipes, Map<String, WarframeRivenAttributeDTO> definitions, Map<String, String> names) {
        Double disposition = family.disposition() == null ? null : family.disposition().doubleValue();
        Map<String, StatVO> stats = new LinkedHashMap<>();
        Set<String> elements = new LinkedHashSet<>();
        Map<StatVO, Set<RecipeVO>> groups = new LinkedHashMap<>();
        for (RivenSpliceDTO recipe : recipes) {
            for (String key : List.of(recipe.firstAttribute(), recipe.secondAttribute(), recipe.resultAttribute())) {
                if (stats.containsKey(key))
                    continue;
                WarframeRivenAttributeDTO definition = definitions.get(key);
                String token = WarframeRivenCardRules.damageIcon(definition, type);
                if (token != null)
                    elements.add(key);
                stats.put(key,
                    new StatVO(key, names.getOrDefault(key, key),
                        token == null ? null : warframeImageResolver.resolveTextIcon(token, null),
                        WarframeRivenCardRules.positiveRange(definition, type, disposition, layout)));
            }
            StatVO source = stats.get(recipe.firstAttribute());
            StatVO partner = stats.get(recipe.secondAttribute());
            StatVO result = stats.get(recipe.resultAttribute());
            groups.computeIfAbsent(source, ignored -> new LinkedHashSet<>()).add(new RecipeVO(partner, result));
            if (elements.contains(source.code()) && elements.contains(partner.code()))
                groups.computeIfAbsent(partner, ignored -> new LinkedHashSet<>()).add(new RecipeVO(source, result));
        }
        return groups.entrySet().stream().map(group -> new DirectionVO(group.getKey(), List.copyOf(group.getValue())))
            .toList();
    }
}
