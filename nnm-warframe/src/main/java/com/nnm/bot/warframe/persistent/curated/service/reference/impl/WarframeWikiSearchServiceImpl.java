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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.ToDoubleFunction;
import java.util.regex.Pattern;
import java.util.stream.Stream;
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

    // 两张目录分别更新。只复用同一对不可变快照派生的索引，避免每条消息重建全部正式页和别名。
    private WikiIndex wikiIndex;

    /** 物品解析和自动读正文共用精确身份，不能把唯一的拼写建议当成精确命中。 */
    @Override
    public List<String> findExactTitles(String searchKeyword) {
        String keyword = WarframeNameNormalizer.item(searchKeyword);
        if (keyword.isEmpty() || searchKeyword.strip().startsWith("/"))
            return List.of();
        return exactTitles(currentIndex(), keyword);
    }

    /** 复用同一次快照，既排除入口歧义，也排除反查名称同时指向其他页的情况。 */
    @Override
    public List<String> equivalentKeys(String searchKeyword) {
        String key = WarframeNameNormalizer.item(searchKeyword);
        if (key.isEmpty() || searchKeyword.strip().startsWith("/"))
            return List.of();
        WikiIndex index = currentIndex();
        List<String> titles = exactTitles(index, key);
        if (titles.size() != 1)
            return List.of();
        String canonical = WarframeNameNormalizer.item(titles.getFirst());
        return Stream.concat(Stream.of(canonical), index.termsByTitle().getOrDefault(canonical, List.of()).stream())
            .distinct().filter(term -> exactTitles(index, term).equals(titles)).toList();
    }

    /** 正式标题和入口共同参与精确消歧。 */
    private static List<String> exactTitles(WikiIndex index, String keyword) {
        Map<String, String> titles = new LinkedHashMap<>();
        for (Map<String, List<String>> source : List.of(index.searchNames(), index.canonicalNames(), index.aliases())) {
            for (String title : source.getOrDefault(keyword, List.of())) {
                if (isArticle(title))
                    titles.putIfAbsent(normalizedPageTitle(title.strip()), title.strip());
            }
        }
        return titles.values().stream().sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    /** 普通命令和未精确命中的资料查询保留原有候选排序。 */
    @Override
    public List<WarframeWikiPageDTO> search(String searchKeyword) {
        String normalizedKeyword = WarframeNameNormalizer.item(searchKeyword);
        if (normalizedKeyword.isEmpty() || searchKeyword.strip().startsWith("/"))
            return List.of();

        WikiIndex index = currentIndex();
        // 官方「赋能·名称」与社区「名称赋能」可对应同一篇文章，先查已确认的标题，避免模糊拼写抢占。
        String shortName = WarframeNameNormalizer.arcaneShortName(normalizedKeyword);
        if (!shortName.equals(normalizedKeyword) && !shortName.isEmpty()
            && exactTitles(index, normalizedKeyword).isEmpty()) {
            List<String> titles = exactTitles(index, shortName + "赋能");
            if (!titles.isEmpty())
                return titles.stream().map(WarframeWikiPageDTO::new).toList();
        }
        Map<String, Match> matchesByPageTitle = new HashMap<>();
        ToDoubleFunction<String> nameScoring = candidateName -> nameScore(normalizedKeyword, candidateName);
        collectPageMatches(matchesByPageTitle, index, nameScoring);
        // 两字写法不做全站编辑距离搜索。只对照已绑定页面的别名和赋能简称，纠错不改变精确读取授权。
        if (matchesByPageTitle.isEmpty() && WarframeNameNormalizer.hasChinese(shortName)) {
            List<String> names = WarframeNameSimilarity.closestShortNames(shortName, index.shortTitles().keySet());
            if (!names.isEmpty())
                return names.stream().flatMap(name -> index.shortTitles().get(name).stream())
                    .filter(WarframeWikiSearchServiceImpl::isArticle).distinct().sorted(String.CASE_INSENSITIVE_ORDER)
                    .map(WarframeWikiPageDTO::new).toList();
        }
        if (matchesByPageTitle.isEmpty() && normalizedKeyword.length() > MIN_FRAGMENT_LENGTH) {
            ToDoubleFunction<String> prefixScoring = candidateName -> prefixScore(normalizedKeyword, candidateName);
            collectPageMatches(matchesByPageTitle, index, prefixScoring);
        }
        return matchesByPageTitle.values().stream().sorted(MATCH_ORDER)
            .map(match -> new WarframeWikiPageDTO(match.pageTitle())).toList();
    }

    /** 只持有最近一版名称投影；构建时串行化发布，后续打分和分页不持锁。 */
    private synchronized WikiIndex currentIndex() {
        Map<String, List<String>> wikiTitlesBySearchName = warframeCommunityCatalogService.termTargets();
        Map<String, List<String>> aliasTargets = warframeCommunityCatalogService.aliasTargets();
        if (wikiIndex != null && wikiIndex.searchNames() == wikiTitlesBySearchName
            && wikiIndex.aliasTargets() == aliasTargets)
            return wikiIndex;
        // 同一个词可能既是 A 页的别名，又是 B 页的正式名。保留两条路径，交给调用方判断歧义。
        Map<String, List<String>> wikiTitlesByCanonicalName = new HashMap<>();
        wikiTitlesBySearchName.values().stream().flatMap(List::stream).distinct()
            .forEach(pageTitle -> wikiTitlesByCanonicalName
                .computeIfAbsent(WarframeNameNormalizer.item(pageTitle), ignored -> new ArrayList<>()).add(pageTitle));

        Map<String, List<String>> wikiTitlesByAlias = new HashMap<>();
        aliasTargets.forEach((alias, targetNames) -> {
            List<String> confirmedPageTitles = targetNames.stream().map(WarframeNameNormalizer::item)
                .flatMap(
                    targetName -> Stream.concat(wikiTitlesBySearchName.getOrDefault(targetName, List.of()).stream(),
                        wikiTitlesByCanonicalName.getOrDefault(targetName, List.of()).stream()))
                .distinct().toList();
            if (!confirmedPageTitles.isEmpty())
                wikiTitlesByAlias.put(alias, confirmedPageTitles);
        });
        // 只反向登记与正式标题不同的词，例如中英文资料使用不同的来源短名。
        Map<String, List<String>> termsByTitle = new HashMap<>();
        wikiTitlesBySearchName.forEach((key, titles) -> {
            if (titles.size() == 1) {
                String title = WarframeNameNormalizer.item(titles.getFirst());
                if (!title.equals(key))
                    termsByTitle.computeIfAbsent(title, ignored -> new ArrayList<>()).add(key);
            }
        });
        Map<String, List<String>> shortTitles = new HashMap<>(wikiTitlesByAlias);
        wikiTitlesByCanonicalName.forEach((key, titles) -> {
            String shortName = WarframeNameNormalizer.arcaneShortName(key);
            if (!shortName.equals(key) && shortName.length() >= MIN_FRAGMENT_LENGTH)
                shortTitles.merge(shortName, titles,
                    (left, right) -> Stream.concat(left.stream(), right.stream()).distinct().toList());
        });
        wikiIndex = new WikiIndex(wikiTitlesBySearchName, aliasTargets, wikiTitlesByCanonicalName, wikiTitlesByAlias,
            termsByTitle, shortTitles);
        return wikiIndex;
    }

    /** 保留受管站内文章，排除内部路径、特殊页和外部 URL。 */
    private static boolean isArticle(String title) {
        return WarframeNameNormalizer.isReadableDisplayName(title) && !NON_ARTICLE_TARGET.matcher(title.strip()).find();
    }

    /**
     * 正式标题只在构建索引时规范化。查询时按已规范化的名称评分，同页多个入口只取最高分。
     *
     * @param matchesByPageTitle 按正式页名去重的候选
     * @param index 当前 Wiki 与社区别名的共同快照
     * @param nameScoring 当前采用完整名称匹配或前缀匹配
     */
    private static void collectPageMatches(Map<String, Match> matchesByPageTitle, WikiIndex index,
        ToDoubleFunction<String> nameScoring) {
        for (Map<String, List<String>> source : List.of(index.searchNames(), index.aliases(), index.canonicalNames())) {
            boolean explicitMapping = source != index.canonicalNames();
            source.forEach((searchName, pageTitles) -> {
                double score = nameScoring.applyAsDouble(searchName);
                if (score <= 0)
                    return;
                double pageScore = explicitMapping ? mappingScore(score) : score;
                for (String pageTitle : pageTitles) {
                    if (!isArticle(pageTitle))
                        continue;
                    String confirmedTitle = pageTitle.strip();
                    matchesByPageTitle.merge(normalizedPageTitle(confirmedTitle), new Match(confirmedTitle, pageScore),
                        (left, right) -> MATCH_ORDER.compare(left, right) <= 0 ? left : right);
                }
            });
        }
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

    /** 前两项是社区目录原始快照，其余项是仅限本服务读取的派生索引。 */
    private record WikiIndex(Map<String, List<String>> searchNames, Map<String, List<String>> aliasTargets,
        Map<String, List<String>> canonicalNames, Map<String, List<String>> aliases,
        Map<String, List<String>> termsByTitle, Map<String, List<String>> shortTitles) {
    }

    /** 已确认页名及其匹配分数。 */
    private record Match(String pageTitle, double score) {
    }
}
