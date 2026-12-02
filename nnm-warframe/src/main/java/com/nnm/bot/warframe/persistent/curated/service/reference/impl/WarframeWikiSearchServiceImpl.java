package com.nnm.bot.warframe.persistent.curated.service.reference.impl;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeWikiPageDTO;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeCommunityCatalogService;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeWikiSearchService;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameIndexDTO;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialLookupService;
import jakarta.annotation.Resource;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.ToDoubleFunction;
import org.apache.commons.text.similarity.LevenshteinDistance;
import org.springframework.stereotype.Service;

/** Wiki 搜索允许按相似度推荐页面，保留候选供玩家选择。 */
@Service
public class WarframeWikiSearchServiceImpl implements WarframeWikiSearchService {
    private static final double EXACT_NAME_SCORE = 4;
    private static final double EXACT_MAPPING_SCORE = 5;
    private static final int MIN_FRAGMENT_LENGTH = 2;
    private static final LevenshteinDistance EDIT_DISTANCE = new LevenshteinDistance(2);
    private static final Comparator<Match> MATCH_ORDER =
        Comparator.comparingDouble(Match::score).reversed().thenComparing(match -> pageKey(match.page().pageName()))
            .thenComparing(match -> match.page().title()).thenComparing(match -> match.page().pageName());

    /** 提供已采纳的官方名称和页名投影。 */
    @Resource
    private WarframeOfficialLookupService officialLookup;

    /** 提供社区物品别名与可以直接定位页面的 Wiki 映射。 */
    @Resource
    private WarframeCommunityCatalogService communityCatalog;

    @Override
    public List<WarframeWikiPageDTO> search(String keyword) {
        String input = WarframeNameNormalizer.item(keyword);
        if (input.isEmpty())
            return List.of();
        List<WarframeOfficialNameIndexDTO> indexes = Arrays.stream(WarframeOfficialDataDomain.values())
            .filter(domain -> domain.itemIndex() || domain == WarframeOfficialDataDomain.ITEM_LOCALIZATION
                || domain == WarframeOfficialDataDomain.MARKET_ITEM
                || domain == WarframeOfficialDataDomain.RIVEN_WEAPON)
            .map(officialLookup::nameIndex).toList();
        Map<String, Match> matches = new HashMap<>();
        if (keyword.strip().startsWith("/")) {
            indexes.forEach(index -> index.names().getOrDefault(input, List.of()).stream().map(index.items()::get)
                .filter(row -> row != null && keyword.strip().equalsIgnoreCase(row.bkey()))
                .forEach(row -> add(matches, page(row), EXACT_NAME_SCORE)));
        } else {
            Map<String, List<String>> terms = communityCatalog.termTargets();
            Map<String, List<String>> aliases = communityCatalog.aliasTargets();
            collect(matches, indexes, terms, aliases, name -> directScore(input, name));
            if (matches.isEmpty() && input.length() > MIN_FRAGMENT_LENGTH)
                collect(matches, indexes, terms, aliases, name -> fuzzyScore(input, name));
        }
        return matches.values().stream().sorted(MATCH_ORDER).map(Match::page).toList();
    }

    private static void collect(Map<String, Match> matches, List<WarframeOfficialNameIndexDTO> indexes,
        Map<String, List<String>> terms, Map<String, List<String>> aliases, ToDoubleFunction<String> score) {
        terms.forEach((name, targets) -> targets.forEach(target -> {
            double rank = Math.max(mappingScore(score.applyAsDouble(name)),
                score.applyAsDouble(WarframeNameNormalizer.item(target)));
            add(matches, new WarframeWikiPageDTO(target, target), rank);
        }));
        aliases.forEach((name, targets) -> {
            double rank = score.applyAsDouble(name);
            if (rank <= 0)
                return;
            for (String target : targets) {
                String key = WarframeNameNormalizer.item(target);
                indexes.forEach(index -> index.names().getOrDefault(key, List.of()).stream().map(index.items()::get)
                    .forEach(row -> add(matches, page(row), mappingScore(rank))));
            }
        });
        for (WarframeOfficialNameIndexDTO index : indexes) {
            for (WarframeOfficialNameDTO row : index.items().values()) {
                double rank = Math.max(score.applyAsDouble(WarframeNameNormalizer.item(row.officialName())),
                    score.applyAsDouble(WarframeNameNormalizer.item(row.localizedName())));
                if (rank > 0)
                    add(matches, page(row), rank);
            }
        }
    }

    private static double directScore(String input, String name) {
        if (name.equals(input))
            return EXACT_NAME_SCORE;
        if (input.length() >= MIN_FRAGMENT_LENGTH && name.contains(input))
            return 2 + (double)input.length() / name.length();
        return 0;
    }

    private static double fuzzyScore(String input, String name) {
        if (name.length() < MIN_FRAGMENT_LENGTH)
            return 0;
        int distance = EDIT_DISTANCE.apply(input, name);
        int length = Math.max(input.length(), name.length());
        if (distance >= 0 && distance * 3 <= length)
            return 1 + (1 - (double)distance / length);
        // 中文俗称没有词间空格，逐步缩短首段可从“暗影福马”回退到“暗影”。
        int longest = 0;
        String prefix = input.substring(0, MIN_FRAGMENT_LENGTH);
        for (int start = name.indexOf(prefix); start >= 0; start = name.indexOf(prefix, start + 1)) {
            int lengthAtStart = MIN_FRAGMENT_LENGTH;
            while (lengthAtStart < input.length() && start + lengthAtStart < name.length()
                && name.charAt(start + lengthAtStart) == input.charAt(lengthAtStart))
                lengthAtStart++;
            longest = Math.max(longest, lengthAtStart);
        }
        return (double)longest / input.length();
    }

    private static double mappingScore(double score) {
        return score == EXACT_NAME_SCORE ? EXACT_MAPPING_SCORE : score;
    }

    private static WarframeWikiPageDTO page(WarframeOfficialNameDTO row) {
        String pageName = CharSequenceUtil.firstNonBlank(row.wikiSlug(), row.officialName());
        return new WarframeWikiPageDTO(CharSequenceUtil.firstNonBlank(row.localizedName(), pageName), pageName);
    }

    private static void add(Map<String, Match> matches, WarframeWikiPageDTO page, double score) {
        if (score <= 0 || !WarframeNameNormalizer.isReadableDisplayName(page.pageName()))
            return;
        Match candidate = new Match(page, score);
        matches.merge(pageKey(page.pageName()), candidate,
            (left, right) -> MATCH_ORDER.compare(left, right) <= 0 ? left : right);
    }

    private static String pageKey(String name) {
        return name.strip().toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    /** 一个页面保留参与排序的最高分。 */
    private record Match(WarframeWikiPageDTO page, double score) {
    }
}
