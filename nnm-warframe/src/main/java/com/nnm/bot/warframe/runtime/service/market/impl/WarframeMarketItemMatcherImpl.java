package com.nnm.bot.warframe.runtime.service.market.impl;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.constant.WarframeDatasetCacheNames;
import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import com.nnm.bot.warframe.normalization.WarframeNameSimilarity;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeItemMatchSource;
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
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.MarketProductScope;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketItemMatchDTO;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketItemMatcher;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;

/** 先在本地交易目录解析身份，再由订单服务访问 Market。 */
@Service
public class WarframeMarketItemMatcherImpl implements WarframeMarketItemMatcher {
    private static final Pattern SET_ENDING = Pattern.compile("(?:一套|套装|(?<=.)套)$");
    private static final Pattern PRIME_PRODUCT_ENDING = Pattern.compile("_prime(?:_set)?$");
    /** 交易目录的基因印记不一定在中文名中写明类型，以商品键为准。 */
    private static final String IMPRINT_SUFFIX = "_imprint";
    private static final String IMPRINT_LABEL = "(?:基因(?:密码)?模板|(?:基因)?(?:印记|切片))";
    private static final Pattern IMPRINT_QUALIFIER =
        Pattern.compile("^" + IMPRINT_LABEL + "|(?:的)?(" + IMPRINT_LABEL + "|片)$");
    private static final String ARCANE_PREFIX = "赋能·";
    private static final Pattern SHORT_ENGLISH = Pattern.compile("[b-df-hj-np-tv-z]{3,}");
    private static final String TRADE_SEARCH_VIEW = "market-trade-search";
    private static final String WEAPON_VARIANTS_VIEW = "market-weapon-variants";
    private static final int SHORT_HOMOPHONE_LENGTH = 2;
    private static final Comparator<Match> MATCH_RANK = Comparator.comparing(Match::intent)
        .thenComparing(Match::quality, Comparator.reverseOrder()).thenComparing(match -> match.entry().kind());
    private static final Comparator<SpellingMatch> SPELLING_RANK = Comparator.comparingDouble(SpellingMatch::score)
        .reversed().thenComparing(match -> match.entry().kind()).thenComparing(match -> slug(match.entry().item()));
    /** 已审核市场商品的轻量名称索引。 */
    @Resource
    private WarframeOfficialLookupService warframeOfficialLookupService;
    /** 展开受管别名、版本后缀与复合名称。 */
    @Resource
    private WarframeItemResolverService warframeItemResolverService;
    /** 与当前官方名称快照一同失效的本地搜索投影。 */
    @Resource
    private WarframeDatasetCache warframeDatasetCache;

    /** 参数分词和最终商品消歧读取同一份派生索引，随商品快照换版。 */
    private TradeIndex tradeIndex() {
        WarframeOfficialNameIndexDTO catalog =
            warframeOfficialLookupService.nameIndex(WarframeOfficialDataDomain.MARKET_ITEM);
        return warframeDatasetCache.project(WarframeDatasetCacheNames.official(WarframeOfficialDataDomain.MARKET_ITEM),
            TRADE_SEARCH_VIEW, catalog, () -> TradeIndex.from(catalog.items().values()));
    }

    /**
     * 在拆页码和平台之前保护最长的连续名称。只用本地目录的完整键，不做别名展开、模糊评分或远程查价。 拍卖使用武器公开名称，不要求武器本体可以交易。
     */
    @Override
    public List<String> groupMarketName(List<String> words, WarframeOfficialDataDomain domain) {
        Predicate<String> knownName = switch (domain) {
            case MARKET_ITEM -> tradeIndex().byName()::containsKey;
            case WEAPON -> {
                WarframeOfficialNameIndexDTO weapons = warframeOfficialLookupService.nameIndex(domain);
                yield key -> !weapons.publicNames(key).isEmpty();
            }
            default -> throw new IllegalArgumentException("市场参数只能按交易商品或武器名称分词");
        };
        List<String> keys = words.stream().map(WarframeNameNormalizer::item).toList();
        int first = 0;
        int length = 1;
        for (int start = 0; start + length < keys.size(); start++) {
            StringBuilder key = new StringBuilder(keys.get(start));
            for (int end = start + 1; end < keys.size(); end++) {
                // 负页码不能借助去标点规范化变成型号。
                if (words.get(end).startsWith("-"))
                    break;
                key.append(keys.get(end));
                if (end - start + 1 > length && knownName.test(key.toString())) {
                    first = start;
                    length = end - start + 1;
                }
            }
        }
        if (length == 1)
            return words;
        List<String> grouped = new ArrayList<>(words.subList(0, first));
        grouped.add(String.join(" ", words.subList(first, first + length)));
        grouped.addAll(words.subList(first + length, words.size()));
        return List.copyOf(grouped);
    }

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
        TradeIndex index = tradeIndex();
        if (raw.indexOf('_') >= 0) {
            List<WarframeOfficialNameDTO> explicit =
                index.bySlug().getOrDefault(raw.toLowerCase(Locale.ROOT), List.of());
            if (!explicit.isEmpty()) {
                WarframeMarketSearchTermDTO evidence =
                    new WarframeMarketSearchTermDTO(raw, WarframeItemMatchSource.INPUT);
                return explicit.stream().map(item -> new WarframeMarketItemMatchDTO(item, evidence)).toList();
            }
        }
        // 先保护完整商品（例如“兽之印记”和各类刀片）。明确指定印记后，不得回到全市场猜一个商品。
        if (index.byName().containsKey(normalized))
            return matchName(raw, index, MarketProductScope.ALL);
        // 仅在部件边界去掉口语连接词，保留完整商品名和别名内部的“的”。
        String part = WarframeNameNormalizer.attachedPart(raw);
        if (!part.isEmpty()) {
            String family = raw.substring(0, raw.length() - part.length()).stripTrailing();
            if (family.length() > 1 && family.endsWith("的"))
                return matchName(family.substring(0, family.length() - 1).stripTrailing() + " " + part, index,
                    MarketProductScope.ALL);
        }
        Matcher qualifier = IMPRINT_QUALIFIER.matcher(raw);
        if (qualifier.find()) {
            boolean shortSuffix = "片".equals(qualifier.group(1));
            String companion = qualifier.replaceFirst("").strip();
            if (!companion.isEmpty()) {
                List<WarframeMarketItemMatchDTO> imprints = matchName(companion, index, MarketProductScope.IMPRINT);
                if (!shortSuffix || !imprints.isEmpty())
                    return imprints;
            }
        }
        Matcher set = SET_ENDING.matcher(raw);
        return set.find() ? matchName(set.replaceFirst("").strip(), index, MarketProductScope.SET)
            : matchName(raw, index, MarketProductScope.ALL);
    }

    /** 保留原有完整名称和片段的优先级。限定类型时，精确、片段和纠错各阶段均只在该类目录内匹配。 */
    private List<WarframeMarketItemMatchDTO> matchName(String name, TradeIndex index, MarketProductScope scope) {
        String baseName = WarframeNameNormalizer.item(name);
        if (baseName.isEmpty())
            return List.of();
        Set<WarframeMarketSearchTermDTO> terms = searchTerms(name);
        // 单独问“猫”沿用战甲别名。“猫印记”等类型查询只列出有对应挂牌的同伴，不逐条加载资料。
        if (scope == MarketProductScope.IMPRINT && baseName.length() == 1
            && WarframeNameNormalizer.hasChinese(baseName)) {
            for (String target : warframeItemResolverService.aliasTargetsBySuffix(baseName))
                addNormalizedTerm(terms, target, WarframeItemMatchSource.ALIAS);
        }
        List<Match> exact = exactMatches(baseName, terms, index, scope);
        if (!exact.isEmpty())
            return winners(exact);

        // 已知游戏物品找不到对应商品时，禁止把它的英文名重新当成无关商品的缩写。
        WarframeItemResolutionDTO identity = warframeItemResolverService.resolvePublicName(name);
        if (scope != MarketProductScope.IMPRINT && identity.found()
            && WarframeOfficialDataDomain.WEAPON.domainCode().equals(identity.item().getDomainCode()))
            return weaponProducts(identity, index, scope == MarketProductScope.SET);
        if (identity.found() || identity.ambiguous())
            return List.of();
        String spelling = expandPrimeForSpelling(baseName);
        boolean expanded = terms.stream()
            .anyMatch(term -> term.source() == WarframeItemMatchSource.ALIAS && !term.text().equals(spelling));
        List<SearchEntry> catalog = switch (scope) {
            case ALL -> index.entries();
            case SET -> index.sets();
            case IMPRINT -> index.imprints();
        };
        // P 也可能是名字的一部分。已识别的版本和部件不参加片段搜索。
        if (!expanded && spelling.equals(baseName)) {
            List<WarframeMarketItemMatchDTO> fragments = fragmentMatches(baseName, catalog);
            if (!fragments.isEmpty())
                return fragments;
        }
        if (baseName.length() < SHORT_HOMOPHONE_LENGTH || !WarframeNameNormalizer.hasChinese(baseName))
            return List.of();
        // 纠正出的别名仍有明确身份。即使目标不能交易，也不能再按同名赋能或无关商品试第二次。
        List<String> aliases = warframeItemResolverService.suggestAliasNames(name);
        if (!aliases.isEmpty())
            return verifyCorrections(aliases, index, scope);
        // P 和部件展开也会产生别名搜索词。允许上面保留限定词的纠错，禁止丢掉限定词继续泛搜。
        if (expanded)
            return List.of();
        if (scope == MarketProductScope.ALL) {
            String shortName = WarframeNameNormalizer.stripArcaneSuffix(baseName);
            List<String> arcanes = WarframeNameSimilarity.closestShortNames(shortName, index.arcaneShortNames());
            if (!arcanes.isEmpty()) {
                // 裸简称保留同词 MOD，显式指定赋能时只核对完整赋能名。
                List<String> names = shortName.equals(baseName) ? arcanes
                    : arcanes.stream().map(arcane -> ARCANE_PREFIX + arcane).toList();
                return verifyCorrections(names, index, scope);
            }
        }
        return correctSpelling(spelling, catalog, index.imprints());
    }

    /** 普通查询与纠错后的复核共用同一套版本、别名、部件和双语展开规则。 */
    private Set<WarframeMarketSearchTermDTO> searchTerms(String name) {
        Set<WarframeMarketSearchTermDTO> terms = new LinkedHashSet<>();
        addNormalizedTerm(terms, name, WarframeItemMatchSource.INPUT);
        for (WarframeMarketSearchTermDTO searchTerm : warframeItemResolverService.marketSearchTerms(name))
            addNormalizedTerm(terms, searchTerm.text(), searchTerm.source());
        return terms;
    }

    /** 仅从倒排索引核实完整名称和可推导的部件，不递归纠错，也不访问行情接口。 */
    private static List<Match> exactMatches(String baseName, Set<WarframeMarketSearchTermDTO> terms, TradeIndex index,
        MarketProductScope scope) {
        List<Match> exact = new ArrayList<>();
        for (WarframeMarketSearchTermDTO term : terms) {
            for (SearchEntry entry : index.byName().getOrDefault(term.text(), List.of())) {
                if ((scope == MarketProductScope.SET && entry.kind() != MarketProductKind.SET)
                    || (scope == MarketProductScope.IMPRINT && !entry.imprint()))
                    continue;
                MarketProductIntent intent = MarketProductIntent.SEARCH;
                if (term.text().equals(entry.primeFamily()) && term.source() != WarframeItemMatchSource.FRAGMENT)
                    intent = MarketProductIntent.PRIME_FAMILY;
                else if (entry.names().contains(baseName))
                    intent = MarketProductIntent.EXACT_NAME;
                MarketNameMatch quality =
                    entry.names().contains(term.text()) ? MarketNameMatch.EXACT : MarketNameMatch.CONTAINS;
                exact.add(new Match(entry, intent, quality, term));
            }
        }
        return exact;
    }

    /** 仅查询当前类别的轻量名称，不将片段命中再当作另一个别名使用。 */
    private static List<WarframeMarketItemMatchDTO> fragmentMatches(String baseName, List<SearchEntry> catalog) {
        boolean abbreviation = SHORT_ENGLISH.matcher(baseName).matches();
        List<Match> fragments = new ArrayList<>();
        WarframeMarketSearchTermDTO original = new WarframeMarketSearchTermDTO(baseName, WarframeItemMatchSource.INPUT);
        for (SearchEntry entry : catalog) {
            if (entry.names().stream().anyMatch(candidate -> candidate.contains(baseName)))
                fragments.add(new Match(entry, MarketProductIntent.SEARCH, MarketNameMatch.CONTAINS, original));
            else if (abbreviation && isAbbreviation(baseName, slug(entry.item())))
                fragments.add(new Match(entry, MarketProductIntent.SEARCH, MarketNameMatch.SUBSEQUENCE, original));
        }
        return fragments.isEmpty() ? List.of() : winners(fragments);
    }

    /** 只回查确定名称。每个近分名称独立复核，不能用某个商品的套装优先级吞并另一个名称。 */
    private List<WarframeMarketItemMatchDTO> verifyCorrections(List<String> suggestions, TradeIndex index,
        MarketProductScope scope) {
        Map<String, WarframeMarketItemMatchDTO> choices = new LinkedHashMap<>();
        for (String suggestion : suggestions) {
            Set<WarframeMarketSearchTermDTO> terms = searchTerms(suggestion);
            if (index.arcaneShortNames().contains(suggestion)
                && terms.stream().noneMatch(term -> term.source() == WarframeItemMatchSource.ALIAS))
                addNormalizedTerm(terms, ARCANE_PREFIX + suggestion, WarframeItemMatchSource.FRAGMENT);
            List<Match> verified = exactMatches(WarframeNameNormalizer.item(suggestion), terms, index, scope);
            if (verified.isEmpty())
                continue;
            WarframeMarketSearchTermDTO evidence =
                new WarframeMarketSearchTermDTO(suggestion, WarframeItemMatchSource.TYPO);
            for (WarframeMarketItemMatchDTO match : winners(verified))
                choices.putIfAbsent(slug(match.item()), new WarframeMarketItemMatchDTO(match.item(), evidence));
        }
        return List.copyOf(choices.values());
    }

    /**
     * 普通名称没有在售本体时，只接受自己的蓝图或官方直属变体的完整商品。 普通交易不需要紫卡倾向和词条，父子关系只从同一版轻量武器索引派生。
     */
    private List<WarframeMarketItemMatchDTO> weaponProducts(WarframeItemResolutionDTO identity, TradeIndex index,
        boolean wantsSet) {
        WarframeOfficialNameIndexDTO weapons =
            warframeOfficialLookupService.nameIndex(WarframeOfficialDataDomain.WEAPON);
        Map<String, List<WarframeOfficialNameDTO>> variants = warframeDatasetCache.project(
            WarframeDatasetCacheNames.official(WarframeOfficialDataDomain.WEAPON), WEAPON_VARIANTS_VIEW, weapons,
            () -> Map.copyOf(weapons.items().values().stream()
                .filter(row -> CharSequenceUtil.isNotBlank(row.parentName())).collect(Collectors
                    .groupingBy(row -> row.parentName().toLowerCase(Locale.ROOT), Collectors.toUnmodifiableList()))));
        String key = identity.item().getSourceKey().toLowerCase(Locale.ROOT);
        List<Match> products = new ArrayList<>();
        Stream
            .concat(Stream.of(identity.item().getOfficialName()),
                variants.getOrDefault(key, List.of()).stream().map(WarframeOfficialNameDTO::officialName))
            .flatMap(label -> WarframeNameNormalizer.itemSearchNames(label).stream()).map(WarframeNameNormalizer::item)
            .filter(CharSequenceUtil::isNotBlank).distinct().forEach(weapon -> {
                for (String suffix : List.of("", "set", "blueprint")) {
                    String product = weapon + suffix;
                    for (SearchEntry entry : index.byName().getOrDefault(product, List.of())) {
                        // 不接受倒排表里的部件简称、去版本名等二次扩展。
                        if (!entry.names().contains(product) || (wantsSet && entry.kind() != MarketProductKind.SET))
                            continue;
                        products.add(new Match(entry, MarketProductIntent.SEARCH, MarketNameMatch.EXACT,
                            new WarframeMarketSearchTermDTO(product, identity.source())));
                    }
                }
            });
        return products.isEmpty() ? List.of() : winners(products);
    }

    /** 保留并列商品，同一商品命中多种拼写时只交付最高优先级的证据。 */
    private static List<WarframeMarketItemMatchDTO> winners(List<Match> matches) {
        matches.sort(MATCH_RANK.thenComparing(match -> slug(match.entry().item()))
            .thenComparing(match -> match.evidence().source()));
        Set<WarframeOfficialNameDTO> selected = new LinkedHashSet<>();
        return matches.stream().takeWhile(match -> MATCH_RANK.compare(matches.getFirst(), match) == 0)
            .filter(match -> selected.add(match.entry().item()))
            .map(match -> new WarframeMarketItemMatchDTO(match.entry().item(), match.evidence())).toList();
    }

    /** 将玩家显式给出的 P 还原到中文商品名的版本位置，避免编辑距离把它作为一个错字删掉。 */
    private static String expandPrimeForSpelling(String name) {
        if (!name.contains("p") || !WarframeNameNormalizer.hasChinese(name))
            return name;
        if (name.startsWith("p") && Character.UnicodeScript.of(name.codePointAt(1)) == Character.UnicodeScript.HAN)
            return name.substring(1) + "prime";
        String part = WarframeNameNormalizer.attachedPart(name);
        String family = name.substring(0, name.length() - part.length());
        return family.endsWith("p") ? family.substring(0, family.length() - 1) + "prime" + part : name;
    }

    /**
     * 用市场名称纠正中文查询。省略的 Prime 版本词不计为错字，部件名称仍参与比较。
     *
     * @param inputName 规范化的原查询，保留显式版本和部件
     * @param catalog 当前交易目录内符合套装请求的候选范围
     * @param imprints 用于保护印记简称中已写明的物种
     * @return 达到纠错阈值的可交易商品，近分的不同名称都供玩家确认
     */
    private static List<WarframeMarketItemMatchDTO> correctSpelling(String inputName, List<SearchEntry> catalog,
        List<SearchEntry> imprints) {
        boolean shortHomophone = inputName.length() == SHORT_HOMOPHONE_LENGTH;
        String part = WarframeNameNormalizer.attachedPart(inputName);
        boolean prime = inputName.contains("prime");
        // 品种和物种常连写。若末字正好是另一组印记在该位置的用字，不把它纠成不同物种。
        int last = inputName.length() - 1;
        boolean knownEnding =
            last >= 2 && part.isEmpty() && imprints.stream().flatMap(entry -> entry.spellings().stream())
                .anyMatch(label -> label.length() > last && label.charAt(last) == inputName.charAt(last));
        List<SpellingMatch> corrections = new ArrayList<>();
        for (SearchEntry entry : catalog) {
            SpellingMatch best = null;
            for (String candidateName : entry.spellings()) {
                if (!candidateName.endsWith(part) || candidateName.contains("prime") != prime)
                    continue;
                double score = shortHomophone && WarframeNameSimilarity.sameChinesePinyin(inputName, candidateName) ? 1
                    : WarframeNameSimilarity.typoScore(inputName, candidateName);
                if (score == 0 && entry.imprint() && part.isEmpty() && candidateName.length() > inputName.length()
                    && (!knownEnding || candidateName.charAt(last) == inputName.charAt(last)))
                    score = WarframeNameSimilarity.prefixTypoScore(inputName, candidateName);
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
            if (bestScore - correction.score() > WarframeNameSimilarity.AMBIGUITY_MARGIN)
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

    /** 仅允许从首字母开始在商品首个单词内省略字母，例如 svgt；不能穿过版本或部件词。 */
    private static boolean isAbbreviation(String term, String slug) {
        if (slug.charAt(0) != term.charAt(0))
            return false;
        int matched = 1;
        for (int index = 1; index < slug.length() && slug.charAt(index) != '_' && matched < term.length(); index++) {
            if (term.charAt(matched) == slug.charAt(index))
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
    private record TradeIndex(Map<String, List<WarframeOfficialNameDTO>> bySlug, Map<String, List<SearchEntry>> byName,
        List<SearchEntry> entries, List<SearchEntry> sets, List<SearchEntry> imprints, Set<String> arcaneShortNames) {
        /**
         * 使用给定数据构造{@code Trade}索引。
         *
         * @param rows 数据行集合
         * @return {@code Trade}索引
         */
        private static TradeIndex from(Collection<WarframeOfficialNameDTO> rows) {
            Map<String, List<WarframeOfficialNameDTO>> bySlug = new HashMap<>();
            Map<String, List<SearchEntry>> byName = new HashMap<>();
            List<SearchEntry> entries = new ArrayList<>();
            Set<String> arcaneShortNames = new LinkedHashSet<>();
            for (WarframeOfficialNameDTO row : rows) {
                String slug = slug(row);
                if (CharSequenceUtil.isBlank(slug))
                    continue;
                String key = slug.toLowerCase(Locale.ROOT);
                List<String> displayNames = Stream.of(row.localizedName(), row.officialName())
                    .map(WarframeNameNormalizer::item).filter(CharSequenceUtil::isNotBlank).distinct().toList();
                List<String> names = Stream.concat(displayNames.stream(), Stream.of(WarframeNameNormalizer.item(slug)))
                    .distinct().toList();
                String base = PRIME_PRODUCT_ENDING.matcher(key).replaceFirst("");
                String primeFamily = key.equals(base) ? null : WarframeNameNormalizer.item(base);
                MarketProductKind kind = MarketProductKind.OTHER;
                if (key.endsWith("_set"))
                    kind = MarketProductKind.SET;
                else if (key.contains("_prime"))
                    kind = MarketProductKind.PRIME;
                Set<String> keys = new LinkedHashSet<>(names);
                if (primeFamily != null)
                    keys.add(primeFamily);
                if (kind == MarketProductKind.SET)
                    keys.add(WarframeNameNormalizer.item(key.substring(0, key.length() - "_set".length())));
                if (key.endsWith(IMPRINT_SUFFIX))
                    keys.add(WarframeNameNormalizer.item(key.substring(0, key.length() - IMPRINT_SUFFIX.length())));
                if (row.localizedName() != null && row.localizedName().startsWith(ARCANE_PREFIX))
                    arcaneShortNames
                        .add(WarframeNameNormalizer.item(row.localizedName().substring(ARCANE_PREFIX.length())));
                for (String display : displayNames) {
                    addProductNames(keys, display, key);
                    if (key.contains("_prime"))
                        addProductNames(keys, display.replace("prime", ""), key);
                }
                List<String> spellings = keys.stream().filter(WarframeNameNormalizer::hasChinese).toList();
                SearchEntry entry = new SearchEntry(row, names, spellings, primeFamily, kind);
                bySlug.computeIfAbsent(key, ignored -> new ArrayList<>()).add(row);
                entries.add(entry);
                for (String lookup : keys)
                    byName.computeIfAbsent(lookup, ignored -> new ArrayList<>()).add(entry);
            }
            bySlug.replaceAll((slug, items) -> List.copyOf(items));
            byName.replaceAll((name, items) -> List.copyOf(items));
            return new TradeIndex(Map.copyOf(bySlug), Map.copyOf(byName), List.copyOf(entries),
                entries.stream().filter(entry -> entry.kind() == MarketProductKind.SET).toList(),
                entries.stream().filter(SearchEntry::imprint).toList(), Set.copyOf(arcaneShortNames));
        }

        /** 仅从目录中真实存在的商品派生简称。部件可省“蓝图”，本体蓝图不可缩成家族名。 */
        private static void addProductNames(Set<String> keys, String display, String slug) {
            keys.add(display);
            if (slug.endsWith("_set") && display.endsWith("一套"))
                keys.add(display.substring(0, display.length() - 2));
            if (slug.endsWith("_prime_blueprint")) {
                if (display.endsWith("蓝图"))
                    keys.add(display.substring(0, display.length() - 2) + "总图");
                return;
            }
            if (!slug.contains("_prime_") || slug.endsWith("_set"))
                return;
            String part = display.replaceFirst("(?:蓝图|blueprint)$", "");
            keys.add(part);
            if (display.endsWith("blueprint"))
                keys.add(part + "蓝图");
            if (part.endsWith("头部神经光元")) {
                String family = part.substring(0, part.length() - "头部神经光元".length());
                for (String suffix : List.of("头", "头部")) {
                    keys.add(family + suffix);
                    keys.add(family + suffix + "蓝图");
                }
            }
        }
    }

    /** 单个市场商品及用于排名的目录字段。 */
    private record SearchEntry(WarframeOfficialNameDTO item, List<String> names, List<String> spellings,
        String primeFamily, MarketProductKind kind) {
        /** 印记的分类与中英文展示名无关。 */
        private boolean imprint() {
            return slug(item).endsWith(IMPRINT_SUFFIX);
        }
    }

    /** 同一商品保留所有搜索词中的最佳匹配等级。 */
    private record Match(SearchEntry entry, MarketProductIntent intent, MarketNameMatch quality,
        WarframeMarketSearchTermDTO evidence) {
    }

    /** 记录命中的具体目录名称，区别不同商品同音与同名商品的版本偏好。 */
    private record SpellingMatch(SearchEntry entry, String correctedName, double score) {
    }
}
