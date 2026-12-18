package com.nnm.bot.warframe.runtime.service.riven.impl;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeItemDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeItemResolutionDTO;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeCommunityCatalogService;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeItemResolverService;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenFamilyDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenWeaponDTO;
import com.nnm.bot.warframe.persistent.official.service.upgrades.WarframeRivenWeaponService;
import com.nnm.bot.warframe.runtime.constant.WarframeRivenStatType;
import com.nnm.bot.warframe.runtime.parser.riven.WarframeRivenCardParser;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenCardDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenCardDTO.LayoutDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenCardDTO.TitleDTO;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static com.nnm.bot.warframe.runtime.constant.WarframeRivenAnalysisConstants.MAX_POSITIVE_STATS;

/** 按紫卡目录和物品身份确认武器。近似标题需额外通过词缀和数值校验。 */
final class WarframeRivenWeaponMatcher {
    private final WarframeRivenWeaponService warframeRivenWeaponService;
    private final WarframeItemResolverService warframeItemResolverService;
    private final WarframeCommunityCatalogService warframeCommunityCatalogService;
    /** 只在当前卡面处理期间共享标题分行和身份确认的精确查询。 */
    private final Map<String, List<WarframeRivenWeaponDTO>> exactMatches = new LinkedHashMap<>();

    /** 每次分析和每张图的 OCR 复读独立持有，不把匹配结果带到下一张图。 */
    WarframeRivenWeaponMatcher(WarframeRivenWeaponService warframeRivenWeaponService,
        WarframeItemResolverService warframeItemResolverService,
        WarframeCommunityCatalogService warframeCommunityCatalogService) {
        this.warframeRivenWeaponService = warframeRivenWeaponService;
        this.warframeItemResolverService = warframeItemResolverService;
        this.warframeCommunityCatalogService = warframeCommunityCatalogService;
    }

    /** 同名候选全部保留，切分标题不代表已经确认身份。 */
    List<WarframeRivenWeaponDTO> exactWeapons(String name) {
        return exactMatches.computeIfAbsent(name, warframeRivenWeaponService::exactNames);
    }

    /** 物品目录的装备过滤条件，只用于排除同名非武器物品，不能作为评级类别。 */
    private static final Set<String> WEAPON_DOMAINS = Set.of("exportweapons", "exportrailjackweapons");
    private static final Set<String> WEAPON_CATEGORIES = Set.of("weapon", "primary", "secondary", "sentinelweapons",
        "melee", "近战", "近战武器", "pistol", "pistols", "手枪", "shotgun", "shotguns", "霰弹枪", "rifle", "步枪",
        "archwing", "arch-gun", "archgun", "spaceguns", "spacemelee");

    /** 复读时跳过无助于确认身份的候选查询，最终分析保留未确认的候选。 */
    WeaponMatch match(WarframeRivenCardDTO rivenCard, WarframeRivenCardParser warframeRivenCardParser,
        boolean includeCandidates) {
        boolean photoTitle = rivenCard.photo() && !rivenCard.titles().isEmpty()
            && rivenCard.titles().stream().allMatch(title -> !title.affix().isEmpty());
        boolean verifyTitle = photoTitle && rivenCard.masteryRank() != null && !rivenCard.invalidRank() && rivenCard.complete()
            && rivenCard.layout().positive().size() == MAX_POSITIVE_STATS;
        WeaponMatch weapon = resolveCatalogWeapon(rivenCard, includeCandidates || verifyTitle);
        if (photoTitle && (includeCandidates || verifyTitle) && !weapon.confirmed() && weapon.candidates().isEmpty())
            return verifyPhotoCorrection(rivenCard, warframeRivenCardParser, verifyTitle);
        return weapon;
    }

    /** 先查完整卡名，未命中再按原文由长至短核对物品目录。 */
    private WeaponMatch resolveCatalogWeapon(WarframeRivenCardDTO rivenCard, boolean includeFuzzyCandidates) {
        List<String> headers = rivenCard.titles().stream().map(TitleDTO::name).distinct().toList();
        // 先在紫卡目录中精确确认，避免普通同名物品干扰卡名。
        List<WarframeRivenWeaponDTO> exact = headers.stream()
            .flatMap(header -> exactWeapons(header).stream()).distinct().toList();
        if (exact.size() > 1)
            return new WeaponMatch("", "", exact.stream()
                .map(row -> CharSequenceUtil.blankToDefault(row.nameZh(), row.nameEn())).distinct().toList(), false);
        if (exact.size() == 1) {
            WarframeRivenWeaponDTO weapon = exact.getFirst();
            String name = CharSequenceUtil.blankToDefault(weapon.nameZh(), weapon.nameEn());
            return new WeaponMatch(name, weapon.uniqueName(), List.of(name), true);
        }
        LinkedHashSet<String> unresolved = new LinkedHashSet<>();
        LinkedHashSet<String> candidates = new LinkedHashSet<>();
        Map<String, WarframeItemDTO> confirmed = new LinkedHashMap<>();
        boolean ambiguous = false;
        // 有明确卡名时只把卡名交给物品解析器，省去对词条、段位和洗练次数的名称查询。
        for (List<String> prefixes : rivenCard.weaponPrefixes()) {
            boolean matched = false;
            for (String candidate : prefixes) {
                WarframeItemResolutionDTO resolution = warframeItemResolverService.resolveExact(candidate);
                if (resolution.found() && isWeapon(resolution.item())) {
                    WarframeItemDTO warframeItem = resolution.item();
                    confirmed.putIfAbsent(
                        CharSequenceUtil.blankToDefault(warframeItem.getSourceKey(), warframeItem.getOfficialName()),
                        warframeItem);
                    matched = true;
                    break;
                } else if (resolution.ambiguous()
                    && resolution.candidates().stream().anyMatch(WarframeRivenWeaponMatcher::isWeapon)) {
                    addWeaponCandidates(candidates, resolution.candidates());
                    ambiguous = true;
                    matched = true;
                    // 较长变体存在歧义时不能回退成较短基础武器。
                    break;
                }
            }
            if (!matched && includeFuzzyCandidates)
                unresolved.addAll(prefixes);
        }
        if (confirmed.size() == 1 && !ambiguous) {
            WarframeItemDTO best = confirmed.values().iterator().next();
            String name = CharSequenceUtil.blankToDefault(best.getLocalizedName(), best.getOfficialName());
            return new WeaponMatch(name, best.getSourceKey(), List.of(name), true);
        }
        // 未确认时只在紫卡武器名称内寻找少量近似候选，避免对数值和词条逐个扫描全物品目录。
        if (confirmed.isEmpty() && !unresolved.isEmpty())
            candidates.addAll(warframeRivenWeaponService
                .ocrCandidates(unresolved.stream().limit(6).toList()));
        addWeaponCandidates(candidates, List.copyOf(confirmed.values()));
        return new WeaponMatch("", "", List.copyOf(candidates), false);
    }

    /** 目录提供唯一的卡名纠错候选时，核对词缀或隐藏布局，并验证所有可见数值。 */
    private WeaponMatch verifyPhotoCorrection(WarframeRivenCardDTO rivenCard,
        WarframeRivenCardParser warframeRivenCardParser, boolean verifyTitle) {
        List<TitleDTO> titles = rivenCard.titles();
        LayoutDTO layout = rivenCard.layout();
        List<WarframeRivenWeaponDTO> matches = titles.stream().map(TitleDTO::name).distinct()
            .flatMap(name -> warframeRivenWeaponService.titleCorrectionCandidates(name).stream()).distinct().toList();
        List<String> candidates = matches.stream().map(row -> CharSequenceUtil.blankToDefault(row.nameZh(), row.nameEn()))
            .distinct().toList();
        TitleDTO title = titles.getFirst();
        if (verifyTitle && matches.size() == 1 && titles.stream().allMatch(title::sameText)
            && (title.masked() ? layout.hiddenNegative()
                : warframeRivenCardParser.matchesPositiveAffix(title.affix(), layout.positive()))) {
            WarframeRivenWeaponDTO weapon = matches.getFirst();
            WarframeRivenFamilyDTO family = warframeRivenWeaponService.family(weapon.uniqueName()).orElse(null);
            WarframeRivenStatType type =
                WarframeRivenStatType.resolve(family, warframeCommunityCatalogService.mappingTargets());
            if (family != null && family.disposition() != null
                && WarframeRivenCardRules.corroboratesPhotoWeapon(rivenCard.attributes(),
                    warframeRivenCardParser.definitions(), layout, type, family.disposition().doubleValue())) {
                return new WeaponMatch(candidates.getFirst(), weapon.uniqueName(), candidates, true);
            }
        }
        return new WeaponMatch("", "", candidates, false);
    }

    /** 只把已采纳的武器类型用于确认，MOD、资源和纯翻译词条不能成为武器。 */
    private static boolean isWeapon(WarframeItemDTO warframeItemDTO) {
        return WEAPON_DOMAINS
            .contains(CharSequenceUtil.trimToEmpty(warframeItemDTO.getDomainCode()).toLowerCase(Locale.ROOT))
            || WEAPON_CATEGORIES
                .contains(CharSequenceUtil.trimToEmpty(warframeItemDTO.getProductCategory()).toLowerCase(Locale.ROOT));
    }

    /** 候选名称保留来源译文或英文名，不把单一模糊结果自动升级为确认。 */
    private static void addWeaponCandidates(Set<String> names, List<WarframeItemDTO> items) {
        items.stream().filter(WarframeRivenWeaponMatcher::isWeapon)
            .map(item -> CharSequenceUtil.blankToDefault(item.getLocalizedName(), item.getOfficialName()))
            .filter(CharSequenceUtil::isNotBlank).forEach(names::add);
    }

    /** 武器匹配只确认身份，类别由已确认的紫卡族统一提供。 */
    record WeaponMatch(String name, String key, List<String> candidates, boolean confirmed) {
    }
}
