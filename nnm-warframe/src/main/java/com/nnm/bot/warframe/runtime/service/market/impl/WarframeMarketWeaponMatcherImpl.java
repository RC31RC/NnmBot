package com.nnm.bot.warframe.runtime.service.market.impl;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeItemResolverService;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketItemDTO;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketWeaponMatcher;
import jakarta.annotation.Resource;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/** 按显式名称、社区扩展名称和包含匹配的顺序确定候选。 */
@Service
public class WarframeMarketWeaponMatcherImpl implements WarframeMarketWeaponMatcher {
    /** 用已采纳的名称、译名与物品别名扩展输入。 */
    @Resource
    private WarframeItemResolverService itemResolver;

    @Override
    public List<WarframeMarketItemDTO> match(String input, List<WarframeMarketItemDTO> weapons, boolean exactOnly) {
        String name = WarframeNameNormalizer.item(input);
        if (name.isEmpty())
            return List.of();
        List<WarframeMarketItemDTO> exact = matching(weapons, name::equals);
        if (!exact.isEmpty())
            return exact;

        Set<String> terms = itemResolver.auctionWeaponSearchTerms(input).stream().map(WarframeNameNormalizer::item)
            .filter(CharSequenceUtil::isNotBlank).collect(Collectors.toSet());
        terms.add(name);
        exact = matching(weapons, terms::contains);
        return exactOnly || !exact.isEmpty() ? exact : matching(weapons,
            candidate -> terms.stream().anyMatch(term -> term.length() >= 2 && candidate.contains(term)));
    }

    private static List<WarframeMarketItemDTO> matching(List<WarframeMarketItemDTO> weapons,
        Predicate<String> matches) {
        return weapons.stream().filter(item -> CharSequenceUtil.isNotBlank(item.slug()))
            .filter(item -> List.of(item.slug(), item.localizedName("en"), item.localizedName("zh-hans")).stream()
                .map(WarframeNameNormalizer::item).anyMatch(matches))
            .sorted(Comparator.comparing(WarframeMarketItemDTO::slug)).toList();
    }
}
