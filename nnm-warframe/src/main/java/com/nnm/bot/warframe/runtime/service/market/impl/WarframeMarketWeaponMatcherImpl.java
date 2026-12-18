package com.nnm.bot.warframe.runtime.service.market.impl;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import com.nnm.bot.warframe.normalization.WarframeNameSimilarity;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeItemResolverService;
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
    /** 同一纠错阶段保留与最高分接近的候选。 */
    private static final double TYPO_SCORE_MARGIN = .04;
    private static final Comparator<WarframeMarketAuctionWeaponDTO> BY_SLUG =
        Comparator.comparing(WarframeMarketAuctionWeaponDTO::slug);

    /** 用已采纳的名称、译名与物品别名扩展输入。 */
    @Resource
    private WarframeItemResolverService warframeItemResolverService;

    /**
     * 返回符合当前条件的匹配结果集合。
     *
     * @param input 输入
     * @param weapons 武器
     * @param mode 模式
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

        Set<String> terms = warframeItemResolverService.auctionWeaponSearchTerms(input).stream()
            .map(WarframeNameNormalizer::item).filter(CharSequenceUtil::isNotBlank).collect(Collectors.toSet());
        terms.add(name);
        exact = matching(weapons, terms::contains);
        if (mode == WeaponNameMatch.EXACT || !exact.isEmpty())
            return exact;
        List<WarframeMarketAuctionWeaponDTO> fragments = matching(weapons,
            candidate -> terms.stream().anyMatch(term -> term.length() >= 2 && candidate.contains(term)));
        return mode == WeaponNameMatch.FRAGMENT || !fragments.isEmpty() ? fragments : correctTypos(name, weapons);
    }

    /**
     * 返回符合当前条件的{@code matching}集合。
     *
     * @param weapons 武器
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
     * @param weapons 武器
     * @return 匹配到的Warframe Market竞拍武器DTO列表
     */
    private static List<WarframeMarketAuctionWeaponDTO> correctTypos(String name,
        List<WarframeMarketAuctionWeaponDTO> weapons) {
        List<Candidate> ranked = weapons.stream().filter(item -> CharSequenceUtil.isNotBlank(item.slug()))
            .map(item -> new Candidate(item,
                names(item).mapToDouble(candidate -> WarframeNameSimilarity.typoScore(name, candidate)).max()
                    .orElse(0)))
            .filter(candidate -> candidate.score() > 0)
            .sorted(Comparator.comparingDouble(Candidate::score).reversed().thenComparing(Candidate::weapon, BY_SLUG))
            .toList();
        if (ranked.isEmpty())
            return List.of();
        double bestScore = ranked.getFirst().score();
        return ranked.stream().takeWhile(candidate -> bestScore - candidate.score() <= TYPO_SCORE_MARGIN)
            .map(Candidate::weapon).toList();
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
