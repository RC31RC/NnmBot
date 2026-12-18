package com.nnm.bot.warframe.persistent.curated.service.reference.impl;

import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import com.nnm.bot.warframe.normalization.WarframeNameSimilarity;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeWikiPageDTO;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeCommunityCatalogService;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeWikiSearchService;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.ToDoubleFunction;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

/** 在社区维护的 Wiki 页名中匹配标题和玩家称呼。 */
@Service
public class WarframeWikiSearchServiceImpl implements WarframeWikiSearchService {
    private static final double EXACT_NAME_SCORE = 4;
    private static final double EXACT_MAPPING_SCORE = 5;
    private static final int MIN_FRAGMENT_LENGTH = 2;
    private static final int MAX_SPELLING_EDITS = 2;
    private static final double MIN_FUZZY_SIMILARITY = 2D / 3;
    private static final double FRAGMENT_SCORE_BASE = 2;
    private static final double SPELLING_SCORE_BASE = 1;
    private static final Pattern NON_ARTICLE_TARGET =
        Pattern.compile("(?i)^(?:special|特殊|特別|特别)[:：]|://|(?:^|/)\\.{1,2}(?:/|$)");
    private static final Comparator<Match> MATCH_ORDER = Comparator.comparingDouble(Match::score).reversed()
        .thenComparing(match -> normalizedPageTitle(match.pageTitle())).thenComparing(Match::pageTitle);

    /** 提供经过核对的 Wiki 页名和玩家别名。 */
    @Resource
    private WarframeCommunityCatalogService warframeCommunityCatalogService;

    @Override
    public List<WarframeWikiPageDTO> search(String searchKeyword) {
        String normalizedKeyword = WarframeNameNormalizer.item(searchKeyword);
        if (normalizedKeyword.isEmpty() || searchKeyword.strip().startsWith("/"))
            return List.of();

        Map<String, List<String>> wikiTitlesBySearchName = warframeCommunityCatalogService.termTargets();
        Map<String, List<String>> wikiTitlesByAlias = resolveCommunityAliases(wikiTitlesBySearchName);
        Map<String, Match> matchesByPageTitle = new HashMap<>();
        ToDoubleFunction<String> nameScoring = candidateName -> nameScore(normalizedKeyword, candidateName);
        collectPageMatches(matchesByPageTitle, wikiTitlesBySearchName, nameScoring);
        collectPageMatches(matchesByPageTitle, wikiTitlesByAlias, nameScoring);
        if (matchesByPageTitle.isEmpty() && normalizedKeyword.length() > MIN_FRAGMENT_LENGTH) {
            ToDoubleFunction<String> prefixScoring = candidateName -> prefixScore(normalizedKeyword, candidateName);
            collectPageMatches(matchesByPageTitle, wikiTitlesBySearchName, prefixScoring);
            collectPageMatches(matchesByPageTitle, wikiTitlesByAlias, prefixScoring);
        }
        return matchesByPageTitle.values().stream().sorted(MATCH_ORDER)
            .map(match -> new WarframeWikiPageDTO(match.pageTitle())).toList();
    }

    /**
     * 把社区别名接到已核对的页面，可经维护过的查询名或规范页名定位。
     *
     * @param wikiTitlesBySearchName 规范化查询名到 Wiki 页名的映射
     * @return 只保留可关联到受管页名的社区别名
     */
    private Map<String, List<String>> resolveCommunityAliases(Map<String, List<String>> wikiTitlesBySearchName) {
        Map<String, List<String>> wikiTitlesByCanonicalName = new HashMap<>();
        wikiTitlesBySearchName.values().stream().flatMap(List::stream).distinct()
            .forEach(pageTitle -> wikiTitlesByCanonicalName
                .computeIfAbsent(WarframeNameNormalizer.item(pageTitle), ignored -> new ArrayList<>()).add(pageTitle));

        Map<String, List<String>> wikiTitlesByAlias = new HashMap<>();
        warframeCommunityCatalogService.aliasTargets().forEach((alias, targetNames) -> {
            List<String> confirmedPageTitles = targetNames.stream().map(WarframeNameNormalizer::item)
                .flatMap(targetName -> wikiTitlesBySearchName
                    .getOrDefault(targetName, wikiTitlesByCanonicalName.getOrDefault(targetName, List.of())).stream())
                .distinct().toList();
            if (!confirmedPageTitles.isEmpty())
                wikiTitlesByAlias.put(alias, confirmedPageTitles);
        });
        return wikiTitlesByAlias;
    }

    /**
     * 给查询名和规范页名评分，同一页的多个称呼保留最高分。
     *
     * @param matchesByPageTitle 按规范跳转目标去重的候选
     * @param wikiTitlesBySearchName 已核对的本地入口与页名
     * @param nameScoring 当前使用的匹配方式
     */
    private static void collectPageMatches(Map<String, Match> matchesByPageTitle,
        Map<String, List<String>> wikiTitlesBySearchName, ToDoubleFunction<String> nameScoring) {
        wikiTitlesBySearchName.forEach((searchName, pageTitles) -> {
            double aliasScore = mappingScore(nameScoring.applyAsDouble(searchName));
            for (String pageTitle : pageTitles) {
                if (!WarframeNameNormalizer.isReadableDisplayName(pageTitle)
                    || NON_ARTICLE_TARGET.matcher(pageTitle.strip()).find())
                    continue;
                String confirmedTitle = pageTitle.strip();
                double pageScore =
                    Math.max(aliasScore, nameScoring.applyAsDouble(WarframeNameNormalizer.item(confirmedTitle)));
                if (pageScore > 0)
                    matchesByPageTitle.merge(normalizedPageTitle(confirmedTitle), new Match(confirmedTitle, pageScore),
                        (left, right) -> MATCH_ORDER.compare(left, right) <= 0 ? left : right);
            }
        });
    }

    /**
     * @param normalizedKeyword 规范化的查询词
     * @param normalizedCandidateName 规范化的候选名称
     * @return 全名、包含片段、拼写纠错或较长首段的匹配分数，未命中返回零
     */
    private static double nameScore(String normalizedKeyword, String normalizedCandidateName) {
        if (normalizedCandidateName.equals(normalizedKeyword))
            return EXACT_NAME_SCORE;
        if (normalizedKeyword.length() >= MIN_FRAGMENT_LENGTH && normalizedCandidateName.contains(normalizedKeyword))
            return FRAGMENT_SCORE_BASE + (double)normalizedKeyword.length() / normalizedCandidateName.length();
        // 两字查询只做精确和包含匹配，避免一次编辑就把大量同字词放进候选。
        if (normalizedKeyword.length() <= MIN_FRAGMENT_LENGTH || normalizedCandidateName.length() < MIN_FRAGMENT_LENGTH)
            return 0;
        double similarity = WarframeNameSimilarity.editScore(normalizedKeyword, normalizedCandidateName,
            MAX_SPELLING_EDITS, MIN_FUZZY_SIMILARITY);
        if (similarity > 0)
            return SPELLING_SCORE_BASE + similarity;
        double prefixCoverage = prefixScore(normalizedKeyword, normalizedCandidateName);
        return prefixCoverage >= MIN_FUZZY_SIMILARITY ? prefixCoverage : 0;
    }

    /**
     * @param normalizedKeyword 已满足最短长度的规范化查询词
     * @param normalizedCandidateName 规范化的候选名称
     * @return 查询词首段在候选中最长匹配的比例
     */
    private static double prefixScore(String normalizedKeyword, String normalizedCandidateName) {
        // 中文俗称没有词间空格，逐步缩短首段可从“暗影福马”回退到“暗影”。
        int longest = 0;
        String prefix = normalizedKeyword.substring(0, MIN_FRAGMENT_LENGTH);
        for (int start = normalizedCandidateName.indexOf(prefix); start >= 0;
            start = normalizedCandidateName.indexOf(prefix, start + 1)) {
            int lengthAtStart = MIN_FRAGMENT_LENGTH;
            while (lengthAtStart < normalizedKeyword.length()
                && start + lengthAtStart < normalizedCandidateName.length()
                && normalizedCandidateName.charAt(start + lengthAtStart) == normalizedKeyword.charAt(lengthAtStart))
                lengthAtStart++;
            longest = Math.max(longest, lengthAtStart);
        }
        return (double)longest / normalizedKeyword.length();
    }

    /**
     * @param score 名称匹配分数
     * @return 完全匹配的本地别名获得优先级，其余保留名称分数
     */
    private static double mappingScore(double score) {
        return score == EXACT_NAME_SCORE ? EXACT_MAPPING_SCORE : score;
    }

    /**
     * @param pageTitle Wiki 标题
     * @return 忽略大小写及 MediaWiki 空格分隔符差异的页面键
     */
    private static String normalizedPageTitle(String pageTitle) {
        return pageTitle.toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    /** 已确认页名及其匹配分数。 */
    private record Match(String pageTitle, double score) {
    }
}
