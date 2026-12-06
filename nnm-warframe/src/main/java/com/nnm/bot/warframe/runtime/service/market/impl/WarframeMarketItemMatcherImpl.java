package com.nnm.bot.warframe.runtime.service.market.impl;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.constant.WarframeDatasetCacheNames;
import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import com.nnm.bot.warframe.normalization.WarframeNameSimilarity;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeItemMatchSource;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeItemDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeItemResolutionDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeMarketSearchTermDTO;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeItemResolverService;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameIndexDTO;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialLookupService;
import com.nnm.bot.warframe.runtime.cache.dataset.WarframeDatasetCache;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.MarketNameMatch;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.MarketProductIntent;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.MarketProductKind;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketItemMatchDTO;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketItemMatcher;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;

/** 先在本地交易目录解析身份，再由订单服务访问 Market。 */
@Service
public class WarframeMarketItemMatcherImpl implements WarframeMarketItemMatcher {
    private static final Pattern SET_ENDING = Pattern.compile("(?:一套|套装)$");
    private static final Pattern PRIME_PRODUCT_ENDING = Pattern.compile("_prime(?:_set)?$");
    private static final String TRADE_SEARCH_VIEW = "market-trade-search";
    private static final int SHORT_HOMOPHONE_LENGTH = 2;
    private static final double SPELLING_AMBIGUITY_MARGIN = 0.04D;
    private static final Comparator<Match> MATCH_RANK = Comparator.comparing(Match::intent)
        .thenComparing(Match::quality, Comparator.reverseOrder()).thenComparing(match -> match.entry().kind());
    private static final Comparator<SpellingMatch> SPELLING_RANK = Comparator.comparingDouble(SpellingMatch::score)
        .reversed().thenComparing(match -> match.entry().kind()).thenComparing(match -> slug(match.entry().item()));
    /** 已审核市场商品的轻量名称索引。 */
    @Resource
    private WarframeOfficialLookupService officialLookup;
    /** 展开受管别名、版本后缀与复合名称。 */
    @Resource
    private WarframeItemResolverService itemResolver;
    /** 与当前官方名称快照一同失效的本地搜索投影。 */
    @Resource
    private WarframeDatasetCache datasetCache;

    /**
     * 解析当前市场目录中的可交易商品，保留同等可信的候选供命令展示。
     *
     * @param input 玩家输入的商品名称、别名或市场 slug
     * @return 按匹配优先级解析出的市场商品及匹配依据
     */
    @Override
    public List<WarframeMarketItemMatchDTO> match(String input) {
        String raw = CharSequenceUtil.trimToEmpty(input);
        String normalized = WarframeNameNormalizer.item(raw);
        if (normalized.isEmpty())
            return List.of();
        WarframeOfficialNameIndexDTO warframeOfficialNameIndex =
            officialLookup.nameIndex(WarframeOfficialDataDomain.MARKET_ITEM);
        TradeIndex index = datasetCache.project(
            WarframeDatasetCacheNames.official(WarframeOfficialDataDomain.MARKET_ITEM), TRADE_SEARCH_VIEW,
            warframeOfficialNameIndex, () -> TradeIndex.from(warframeOfficialNameIndex.items().values()));
        if (raw.indexOf('_') >= 0) {
            List<WarframeOfficialNameDTO> explicit =
                index.bySlug().getOrDefault(raw.toLowerCase(Locale.ROOT), List.of());
            if (!explicit.isEmpty()) {
                WarframeMarketSearchTermDTO evidence = new WarframeMarketSearchTermDTO(raw, WarframeItemMatchSource.INPUT);
                return explicit.stream().map(item -> new WarframeMarketItemMatchDTO(item, evidence)).toList();
            }
        }
        boolean wantsSet = SET_ENDING.matcher(raw).find();
        String name = SET_ENDING.matcher(raw).replaceFirst("").strip();
        String baseName = WarframeNameNormalizer.item(name);
        if (baseName.isEmpty())
            return List.of();
        Set<WarframeMarketSearchTermDTO> terms = new LinkedHashSet<>();
        terms.add(new WarframeMarketSearchTermDTO(baseName, WarframeItemMatchSource.INPUT));
        for (WarframeMarketSearchTermDTO searchTerm : itemResolver.marketSearchTerms(name))
            addNormalizedTerm(terms, searchTerm.text(), searchTerm.source());
        WarframeItemResolutionDTO resolution = itemResolver.resolve(raw);
        if (resolution.found()) {
            WarframeItemDTO item = resolution.item();
            addNormalizedTerm(terms, item.getOfficialName(), resolution.source());
            addNormalizedTerm(terms, item.getLocalizedName(), resolution.source());
            addNormalizedTerm(terms, item.getMarketSlug(), resolution.source());
        }

        List<SearchEntry> catalog = wantsSet ? index.sets() : index.entries();
        // 只扩展唯一的目录前缀，并沿用该前缀的来源。
        List<WarframeMarketSearchTermDTO> prefixes = terms.stream()
            .map(term -> new WarframeMarketSearchTermDTO(term.text().replace("prime", ""), term.source()))
            .filter(term -> term.text().length() >= 2).distinct().toList();
        List<SearchEntry> expanded = catalog.stream().filter(entry -> entry.withoutPrime().stream()
            .anyMatch(candidate -> prefixes.stream().anyMatch(prefix -> candidate.startsWith(prefix.text()))))
            .limit(2).toList();
        if (expanded.size() == 1) {
            SearchEntry entry = expanded.getFirst();
            WarframeItemMatchSource source = prefixes.stream().filter(prefix ->
                entry.withoutPrime().stream().anyMatch(candidate -> candidate.startsWith(prefix.text())))
                .map(WarframeMarketSearchTermDTO::source).min(Comparator.naturalOrder()).orElseThrow();
            entry.names().forEach(candidate -> terms.add(new WarframeMarketSearchTermDTO(candidate, source)));
        }

        // 只有原输入和精确别名可以直接触发 Prime 家族优先。纠错保留独立的评分和消歧规则。
        Set<WarframeMarketSearchTermDTO> exactTerms = new LinkedHashSet<>();
        WarframeMarketSearchTermDTO originalTerm = new WarframeMarketSearchTermDTO(normalized, WarframeItemMatchSource.INPUT);
        exactTerms.add(originalTerm);
        for (WarframeMarketSearchTermDTO exactTerm : itemResolver.exactMarketSearchTerms(raw))
            addNormalizedTerm(exactTerms, exactTerm.text(), exactTerm.source());
        List<Match> ranked = catalog.stream().map(entry -> {
            TermMatch bestTerm = bestEvidence(entry.names(), terms);
            if (bestTerm == null)
                return null;
            WarframeMarketSearchTermDTO primeFamilyTerm = entry.primeFamily() == null ? null : exactTerms.stream()
                .filter(term -> term.text().equals(entry.primeFamily())).findFirst().orElse(null);
            if (primeFamilyTerm != null)
                return new Match(entry, MarketProductIntent.PRIME_FAMILY, bestTerm.quality(), primeFamilyTerm);
            if (entry.names().contains(normalized))
                return new Match(entry, MarketProductIntent.EXACT_NAME, bestTerm.quality(), originalTerm);
            return new Match(entry, MarketProductIntent.SEARCH, bestTerm.quality(), bestTerm.term());
        }).filter(Objects::nonNull)
            .sorted(MATCH_RANK.thenComparing(match -> slug(match.entry().item()))).toList();
        List<WarframeMarketItemMatchDTO> bestMatches = ranked.isEmpty() ? List.of()
            : ranked.stream().takeWhile(match -> MATCH_RANK.compare(ranked.getFirst(), match) == 0)
                .map(match -> new WarframeMarketItemMatchDTO(match.entry().item(), match.evidence())).toList();
        // 通用词库只纠正出武器族时，由可交易目录确定版本和部件。
        if (bestMatches.size() != 1 && baseName.length() >= SHORT_HOMOPHONE_LENGTH
            && WarframeNameNormalizer.hasChinese(baseName)
            && ranked.stream().noneMatch(match -> bestEvidence(match.entry().names(), exactTerms) != null)) {
            List<WarframeMarketItemMatchDTO> correctedMatches = correctSpelling(baseName, catalog);
            if (!correctedMatches.isEmpty())
                return correctedMatches;
        }
        if (!bestMatches.isEmpty())
            return bestMatches;
        // 唯一的通用解析结果可提供显式市场身份；套装请求仍要求目录确认。
        if (!wantsSet && resolution.found() && CharSequenceUtil.isNotBlank(resolution.item().getMarketSlug())) {
            WarframeItemDTO warframeItem = resolution.item();
            WarframeOfficialNameDTO marketItem = new WarframeOfficialNameDTO(warframeItem.getId(),
                warframeItem.getSourceKey(), warframeItem.getDomainCode(), warframeItem.getOfficialName(),
                warframeItem.getLocalizedName(), warframeItem.getParentName(), warframeItem.getProductCategory(),
                warframeItem.getWikiSlug(), warframeItem.getMarketSlug());
            return List.of(new WarframeMarketItemMatchDTO(marketItem,
                new WarframeMarketSearchTermDTO(warframeItem.getMarketSlug(), resolution.source())));
        }
        return List.of();
    }

    /**
     * 用市场名称纠正中文查询。省略的 Prime 版本词不计为错字，部件名称仍参与比较。
     *
     * @param inputName 规范化的原查询，保留显式版本和部件
     * @param catalog 当前交易目录内符合套装请求的候选范围
     * @return 达到纠错阈值的可交易商品，近分的不同名称都供玩家确认
     */
    private static List<WarframeMarketItemMatchDTO> correctSpelling(String inputName, List<SearchEntry> catalog) {
        boolean shortHomophone = inputName.length() == SHORT_HOMOPHONE_LENGTH;
        List<SpellingMatch> corrections = new ArrayList<>();
        for (SearchEntry entry : catalog) {
            SpellingMatch best = null;
            for (String candidateName : entry.spellings()) {
                double score = shortHomophone && WarframeNameSimilarity.sameChinesePinyin(inputName, candidateName)
                    ? 1 : WarframeNameSimilarity.typoScore(inputName, candidateName);
                if (score > 0 && (best == null || score > best.score()))
                    best = new SpellingMatch(entry, candidateName, score);
            }
            if (best != null)
                corrections.add(best);
        }
        if (corrections.isEmpty())
            return List.of();
        corrections.sort(SPELLING_RANK);
        double bestScore = corrections.getFirst().score();
        Map<String, MarketProductKind> preferredKindByName = new HashMap<>();
        List<WarframeMarketItemMatchDTO> results = new ArrayList<>();
        for (SpellingMatch correction : corrections) {
            if (bestScore - correction.score() > SPELLING_AMBIGUITY_MARGIN)
                break;
            MarketProductKind kind = correction.entry().kind();
            MarketProductKind preferredKind = preferredKindByName.putIfAbsent(correction.correctedName(), kind);
            if (preferredKind == null || preferredKind == kind)
                results.add(new WarframeMarketItemMatchDTO(correction.entry().item(),
                    new WarframeMarketSearchTermDTO(correction.correctedName(), WarframeItemMatchSource.TYPO)));
        }
        return List.copyOf(results);
    }

    /**
     * 保留参与目录评分的规范化搜索词及其来源。
     *
     * @param terms 查询候选词
     * @param text 补充的候选名称
     * @param source 补充名称的匹配依据
     */
    private static void addNormalizedTerm(Set<WarframeMarketSearchTermDTO> terms, String text,
        WarframeItemMatchSource source) {
        String normalizedText = WarframeNameNormalizer.item(text);
        if (CharSequenceUtil.isNotBlank(normalizedText))
            terms.add(new WarframeMarketSearchTermDTO(normalizedText, source));
    }

    /**
     * 按原有的精确、包含、子序列顺序选出商品的匹配强度。同强度时只择取证据，不改变商品排名。
     *
     * @param names 商品的规范化目录名称
     * @param terms 查询的候选词及其来源
     * @return 最高强度的匹配依据，无匹配时为空
     */
    private static TermMatch bestEvidence(List<String> names, Set<WarframeMarketSearchTermDTO> terms) {
        TermMatch best = null;
        for (String name : names) {
            for (WarframeMarketSearchTermDTO term : terms) {
                MarketNameMatch quality;
                if (name.equals(term.text())) {
                    if (term.source() == WarframeItemMatchSource.INPUT)
                        return new TermMatch(term, MarketNameMatch.EXACT);
                    quality = MarketNameMatch.EXACT;
                } else if (name.contains(term.text())) {
                    quality = MarketNameMatch.CONTAINS;
                } else if ((best == null || best.quality() == MarketNameMatch.SUBSEQUENCE)
                    && isSubsequence(term.text(), name)) {
                    quality = MarketNameMatch.SUBSEQUENCE;
                } else {
                    continue;
                }
                if (best == null || quality.compareTo(best.quality()) > 0
                    || (quality == best.quality() && term.source().compareTo(best.term().source()) < 0))
                    best = new TermMatch(term, quality);
            }
        }
        return best;
    }

    /**
     * 判断检索字符能否保持顺序地在候选名称中找到。
     *
     * @param term 术语
     * @param candidate 候选
     * @return 检查通过时返回 true
     */
    private static boolean isSubsequence(String term, String candidate) {
        int matched = 0;
        for (int index = 0; index < candidate.length() && matched < term.length(); index++) {
            if (term.charAt(matched) == candidate.charAt(index))
                matched++;
        }
        return matched == term.length();
    }

    /**
     * 返回路由短名。
     *
     * @param warframeOfficialName Warframe官方名称
     * @return 路由短名文本
     */
    private static String slug(WarframeOfficialNameDTO warframeOfficialName) {
        return CharSequenceUtil.blankToDefault(warframeOfficialName.marketSlug(), warframeOfficialName.bkey());
    }

    /** 显式 slug 查索引，简称评分复用每版交易目录的归一化名称。 */
    private record TradeIndex(Map<String, List<WarframeOfficialNameDTO>> bySlug, List<SearchEntry> entries,
        List<SearchEntry> sets) {
        /**
         * 使用给定数据构造{@code Trade}索引。
         *
         * @param rows 数据行集合
         * @return {@code Trade}索引
         */
        private static TradeIndex from(Collection<WarframeOfficialNameDTO> rows) {
            Map<String, List<WarframeOfficialNameDTO>> bySlug = new HashMap<>();
            List<SearchEntry> entries = new ArrayList<>();
            for (WarframeOfficialNameDTO row : rows) {
                String slug = slug(row);
                if (CharSequenceUtil.isBlank(slug))
                    continue;
                String key = slug.toLowerCase(Locale.ROOT);
                List<String> displayNames = Stream.of(row.localizedName(), row.officialName())
                    .map(WarframeNameNormalizer::item).filter(CharSequenceUtil::isNotBlank).distinct().toList();
                List<String> names = Stream.concat(displayNames.stream(), Stream.of(WarframeNameNormalizer.item(slug)))
                    .distinct().toList();
                List<String> withoutPrime =
                    displayNames.stream().map(name -> name.replace("prime", "")).distinct().toList();
                String base = PRIME_PRODUCT_ENDING.matcher(key).replaceFirst("");
                String primeFamily = key.equals(base) ? null : WarframeNameNormalizer.item(base);
                MarketProductKind kind = MarketProductKind.OTHER;
                if (key.endsWith("_set"))
                    kind = MarketProductKind.SET;
                else if (key.contains("_prime"))
                    kind = MarketProductKind.PRIME;
                Stream<String> spellingNames = displayNames.stream();
                if (primeFamily != null || kind == MarketProductKind.PRIME)
                    spellingNames = Stream.concat(spellingNames, withoutPrime.stream());
                List<String> spellings = spellingNames.filter(WarframeNameNormalizer::hasChinese).distinct().toList();
                bySlug.computeIfAbsent(key, ignored -> new ArrayList<>()).add(row);
                entries.add(new SearchEntry(row, names, withoutPrime, spellings, primeFamily, kind));
            }
            bySlug.replaceAll((slug, items) -> List.copyOf(items));
            return new TradeIndex(Map.copyOf(bySlug), List.copyOf(entries),
                entries.stream().filter(entry -> entry.kind() == MarketProductKind.SET).toList());
        }
    }

    /** 单个市场商品及用于排名的目录字段。 */
    private record SearchEntry(WarframeOfficialNameDTO item, List<String> names, List<String> withoutPrime,
        List<String> spellings, String primeFamily, MarketProductKind kind) {
    }

    /** 同一商品保留所有搜索词中的最佳匹配等级。 */
    private record Match(SearchEntry entry, MarketProductIntent intent, MarketNameMatch quality,
        WarframeMarketSearchTermDTO evidence) {
    }

    /** 查询候选词对当前目录名称的匹配强度。 */
    private record TermMatch(WarframeMarketSearchTermDTO term, MarketNameMatch quality) {
    }

    /** 记录命中的具体目录名称，区别不同商品同音与同名商品的版本偏好。 */
    private record SpellingMatch(SearchEntry entry, String correctedName, double score) {
    }
}
