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
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenCardDTO.AttributeDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenCardDTO.LayoutDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenCardDTO.TitleDTO;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static com.nnm.bot.warframe.runtime.constant.WarframeRivenAnalysisConstants.MAX_POSITIVE_STATS;

/** 按紫卡目录和物品身份确认武器。近似标题需额外通过词缀和数值校验。 */
record WarframeRivenWeaponMatcher(WarframeRivenWeaponService weaponCatalog, WarframeItemResolverService itemResolver,
    WarframeCommunityCatalogService communityCatalog) {

    /** 物品目录的装备过滤条件，只用于排除同名非武器物品，不能作为评级类别。 */
    private static final Set<String> WEAPON_DOMAINS = Set.of("exportweapons", "exportrailjackweapons");
    private static final Set<String> WEAPON_CATEGORIES = Set.of("weapon", "primary", "secondary", "sentinelweapons",
        "melee", "近战", "近战武器", "pistol", "pistols", "手枪", "shotgun", "shotguns", "霰弹枪", "rifle", "步枪",
        "archwing", "arch-gun", "archgun", "spaceguns", "spacemelee");

    /** 复读时跳过无助于确认身份的候选查询，最终分析保留未确认的候选。 */
    WeaponMatch match(WarframeRivenCardDTO card, WarframeRivenCardParser parser, boolean includeCandidates) {
        boolean photoTitle = card.photo() && card.masteryRank() != null
            && card.titles().stream().anyMatch(title -> !title.affix().isEmpty());
        boolean verifyTitle = photoTitle && !card.invalidRank() && card.complete()
            && card.layout().positive().size() == MAX_POSITIVE_STATS;
        WeaponMatch weapon = findWeapon(card, includeCandidates || verifyTitle);
        if (photoTitle && (includeCandidates || verifyTitle) && !weapon.confirmed() && weapon.candidates().isEmpty())
            return recoverPhotoWeapon(card.titles(), card.attributes(), parser, card.layout(), verifyTitle);
        return weapon;
    }

    /** 先查完整卡名，未命中再按原文由长至短核对物品目录。 */
    private WeaponMatch findWeapon(WarframeRivenCardDTO card, boolean includeFuzzyCandidates) {
        List<String> headers = card.titles().stream().map(TitleDTO::name).distinct().toList();
        // 照片标题具有紫卡词缀证据。先在紫卡目录中精确确认，避免普通同名物品干扰卡名。
        List<WarframeRivenWeaponDTO> exact = headers.stream()
            .flatMap(header -> weaponCatalog.exactNames(header).stream()).distinct().toList();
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
        for (List<String> prefixes : card.weaponPrefixes()) {
            boolean matched = false;
            for (String candidate : prefixes) {
                WarframeItemResolutionDTO resolution = itemResolver.resolveExact(candidate);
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
            candidates.addAll(weaponCatalog
                .ocrCandidates(Stream.concat(headers.stream(), unresolved.stream()).distinct().limit(6).toList()));
        addWeaponCandidates(candidates, List.copyOf(confirmed.values()));
        return new WeaponMatch("", "", List.copyOf(candidates), false);
    }

    /** 目录提供唯一的卡名纠错候选时，用完整词缀和实测数值交叉确认。 */
    private WeaponMatch recoverPhotoWeapon(List<TitleDTO> titles, List<AttributeDTO> rows, WarframeRivenCardParser parser,
        LayoutDTO layout, boolean verifyTitle) {
        List<TitleDTO> completeTitles = titles.stream().filter(title -> !title.affix().isEmpty()).toList();
        List<WarframeRivenWeaponDTO> matches = completeTitles.stream().map(TitleDTO::name).distinct()
            .flatMap(name -> weaponCatalog.titleCorrectionCandidates(name).stream()).distinct().toList();
        List<String> candidates = matches.stream().map(row -> CharSequenceUtil.blankToDefault(row.nameZh(), row.nameEn()))
            .distinct().toList();
        if (verifyTitle && matches.size() == 1
            && completeTitles.stream().allMatch(completeTitles.getFirst()::sameText)
            && parser.matchesPositiveAffix(completeTitles.getFirst().affix(), layout.positive())) {
            WarframeRivenWeaponDTO weapon = matches.getFirst();
            WarframeRivenFamilyDTO family = weaponCatalog.family(weapon.uniqueName()).orElse(null);
            WarframeRivenStatType type = WarframeRivenStatType.resolve(family, communityCatalog.mappingTargets());
            if (family != null && family.disposition() != null && WarframeRivenCardRules.corroboratesPhotoWeapon(
                rows, parser.definitions(), layout, type, family.disposition().doubleValue())) {
                return new WeaponMatch(candidates.getFirst(), weapon.uniqueName(), candidates, true);
            }
        }
        return new WeaponMatch("", "", candidates, false);
    }

    /** 只把已采纳的武器类型用于确认，MOD、资源和纯翻译词条不能成为武器。 */
    private static boolean isWeapon(WarframeItemDTO item) {
        return WEAPON_DOMAINS.contains(CharSequenceUtil.trimToEmpty(item.getDomainCode()).toLowerCase(Locale.ROOT))
            || WEAPON_CATEGORIES.contains(CharSequenceUtil.trimToEmpty(item.getProductCategory()).toLowerCase(Locale.ROOT));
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
