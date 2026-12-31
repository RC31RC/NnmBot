package com.nnm.bot.warframe.runtime.service.market.impl;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import com.nnm.bot.warframe.normalization.WarframeNameSimilarity;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeItemResolutionDTO;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeItemResolverService;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenFamilyDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenWeaponDTO;
import com.nnm.bot.warframe.persistent.official.service.upgrades.WarframeRivenWeaponService;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.WeaponNameMatch;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionWeaponDTO;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketWeaponMatcher;
import jakarta.annotation.Resource;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;

/** 按紫卡和玄骸各自的规则，在当前拍卖目录中确认武器。 */
@Service
public class WarframeMarketWeaponMatcherImpl implements WarframeMarketWeaponMatcher {
    private static final Comparator<WarframeMarketAuctionWeaponDTO> BY_SLUG =
        Comparator.comparing(WarframeMarketAuctionWeaponDTO::slug);

    /** 只有紫卡拍卖需要将具体变体映射到挂牌武器，不参与玄骸筛选。 */
    @Resource
    private WarframeRivenWeaponService warframeRivenWeaponService;

    /** 用已采纳的名称、译名与物品别名扩展输入。 */
    @Resource
    private WarframeItemResolverService warframeItemResolverService;

    /**
     * 先核对当前目录的完整公开名。只有紫卡订单允许将具体变体归入挂牌族。
     *
     * @param input 玩家提供的武器名称或别名
     * @param weapons 当前业务允许的武器目录
     * @param mode 武器匹配阶段
     * @return 匹配到的Warframe Market竞拍武器DTO列表
     */
    @Override
    public List<WarframeMarketAuctionWeaponDTO> match(String input, List<WarframeMarketAuctionWeaponDTO> weapons,
        WeaponNameMatch mode) {
        String name = WarframeNameNormalizer.item(input);
        if (name.isEmpty())
            return List.of();
        List<WarframeMarketAuctionWeaponDTO> exact = matching(weapons, name::equals);
        if (!exact.isEmpty())
            return exact;

        List<String> labels = warframeItemResolverService.auctionWeaponSearchTerms(input);
        Set<String> terms = labels.stream().map(WarframeNameNormalizer::item).filter(CharSequenceUtil::isNotBlank)
            .collect(Collectors.toSet());
        terms.remove(name);
        if (!terms.isEmpty()) {
            exact = matching(weapons, terms::contains);
            if (!exact.isEmpty())
                return exact;
        }
        if (mode == WeaponNameMatch.RIVEN_EXACT) {
            // 在缩短武器词段之前核实完整变体，避免把 Prime、Wraith 等误作筛选属性。
            return familiesForNames(Stream.concat(Stream.of(input), labels.stream()), weapons);
        }

        // 已确认名称只能精确匹配，不能让战甲别名变成其他武器 slug 中的一小段。
        WarframeItemResolutionDTO identity = warframeItemResolverService.resolvePublicName(input);
        if (identity.found() || identity.ambiguous() || !terms.isEmpty())
            return List.of();
        List<WarframeMarketAuctionWeaponDTO> fragments =
            name.length() < 2 ? List.of() : matching(weapons, candidate -> candidate.contains(name));
        if (mode == WeaponNameMatch.FRAGMENT || !fragments.isEmpty())
            return fragments;
        if (mode == WeaponNameMatch.RIVEN_TYPO) {
            // 拍卖目录通常只有基础武器，先用官方变体名评分，再将已核实路径交给同一套归族规则。
            List<WarframeOfficialNameDTO> variants = warframeItemResolverService.suggestWeaponNames(input);
            if (!variants.isEmpty())
                return listedFamilies(variants.stream().map(WarframeOfficialNameDTO::bkey), weapons);
        }
        // 先保留原有拍卖武器纠错结果，避免同音的非武器别名遮住正式名称。
        List<WarframeMarketAuctionWeaponDTO> corrections = correctTypos(name, weapons);
        if (!corrections.isEmpty())
            return corrections;
        List<String> aliases = warframeItemResolverService.suggestAliasNames(input);
        if (aliases.isEmpty())
            return List.of();
        List<String> corrected = aliases.stream()
            .flatMap(alias -> warframeItemResolverService.auctionWeaponSearchTerms(alias).stream()).distinct().toList();
        Set<String> names = corrected.stream().map(WarframeNameNormalizer::item).collect(Collectors.toSet());
        List<WarframeMarketAuctionWeaponDTO> available = matching(weapons, names::contains);
        if (!available.isEmpty() || mode != WeaponNameMatch.RIVEN_TYPO)
            return available;
        return familiesForNames(corrected.stream(), weapons);
    }

    /** 原词与纠正后的别名必须通过相同的官方武器身份核对，才可使用紫卡挂牌族。 */
    private List<WarframeMarketAuctionWeaponDTO> familiesForNames(Stream<String> names,
        List<WarframeMarketAuctionWeaponDTO> weapons) {
        Stream<String> keys = names.distinct().flatMap(label -> warframeRivenWeaponService.exactNames(label).stream())
            .map(WarframeRivenWeaponDTO::uniqueName);
        return listedFamilies(keys, weapons);
    }

    /** 同族变体合并到一个挂牌，不同挂牌保留歧义。没有在线目录对应项时不改查其他武器。 */
    private List<WarframeMarketAuctionWeaponDTO> listedFamilies(Stream<String> keys,
        List<WarframeMarketAuctionWeaponDTO> weapons) {
        Set<String> slugs = keys.distinct().flatMap(key -> warframeRivenWeaponService.family(key).stream())
            .map(WarframeRivenFamilyDTO::marketSlug).filter(CharSequenceUtil::isNotBlank).collect(Collectors.toSet());
        return weapons.stream().filter(weapon -> slugs.contains(weapon.slug())).sorted(BY_SLUG).toList();
    }

    /**
     * 逐条核对公开名和 slug，保留所有命中的武器，按 slug 稳定展示。
     *
     * @param weapons 当前业务允许的武器目录
     * @param matches 匹配项
     * @return 匹配到的Warframe Market竞拍武器DTO列表
     */
    private static List<WarframeMarketAuctionWeaponDTO> matching(List<WarframeMarketAuctionWeaponDTO> weapons,
        Predicate<String> matches) {
        return weapons.stream().filter(item -> CharSequenceUtil.isNotBlank(item.slug()))
            .filter(item -> names(item).anyMatch(matches)).sorted(BY_SLUG).toList();
    }

    /**
     * 根据武器名称相似度生成可供用户确认的拼写纠正结果。
     *
     * @param name 用于查找或展示的名称
     * @param weapons 当前业务允许的武器目录
     * @return 匹配到的Warframe Market竞拍武器DTO列表
     */
    private static List<WarframeMarketAuctionWeaponDTO> correctTypos(String name,
        List<WarframeMarketAuctionWeaponDTO> weapons) {
        List<Candidate> ranked = weapons.stream().filter(item -> CharSequenceUtil.isNotBlank(item.slug()))
            .map(item -> new Candidate(item,
                names(item).mapToDouble(candidate -> catalogScore(name, candidate)).max().orElse(0)))
            .filter(candidate -> candidate.score() > 0)
            .sorted(Comparator.comparingDouble(Candidate::score).reversed().thenComparing(Candidate::weapon, BY_SLUG))
            .toList();
        if (ranked.isEmpty())
            return List.of();
        double bestScore = ranked.getFirst().score();
        return ranked.stream()
            .takeWhile(candidate -> bestScore - candidate.score() <= WarframeNameSimilarity.AMBIGUITY_MARGIN)
            .map(Candidate::weapon).toList();
    }

    /** 玄骸、走势等目录直接包含变体。仅在原评分未通过时尝试有首尾约束的省写纠错。 */
    private static double catalogScore(String name, String candidate) {
        double score = WarframeNameSimilarity.typoScore(name, candidate);
        return score > 0 ? score : WarframeNameSimilarity.weaponTypoScore(name, candidate);
    }

    /**
     * 返回名称集合。
     *
     * @param warframeMarketAuctionWeapon Warframe Market竞拍武器
     * @return 供调用方继续遍历的结果流
     */
    private static Stream<String> names(WarframeMarketAuctionWeaponDTO warframeMarketAuctionWeapon) {
        return Stream.of(warframeMarketAuctionWeapon.slug(), warframeMarketAuctionWeapon.nameEn(),
            warframeMarketAuctionWeapon.nameZh()).filter(Objects::nonNull).map(WarframeNameNormalizer::item);
    }

    /** 每把武器仅保留最接近输入的目录名称分数。 */
    private record Candidate(WarframeMarketAuctionWeaponDTO weapon, double score) {
    }
}
