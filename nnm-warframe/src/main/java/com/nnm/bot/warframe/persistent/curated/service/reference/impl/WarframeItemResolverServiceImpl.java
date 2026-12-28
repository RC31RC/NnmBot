package com.nnm.bot.warframe.persistent.curated.service.reference.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.constant.WarframeDatasetCacheNames;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeCommunityDataset;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeItemMatchSource;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityRecordDTO.AliasDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityRecordDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeItemDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeItemResolutionDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeMarketSearchTermDTO;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeCommunityCatalogService;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeItemResolverService;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialReferenceKeys;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameIndexDTO;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialLookupService;
import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import com.nnm.bot.warframe.normalization.WarframeNameSimilarity;
import com.nnm.bot.warframe.runtime.cache.dataset.WarframeDatasetCache;
import jakarta.annotation.Resource;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;

/**
 * 按“社区白名单 -> 官方名称/译名 -> 高置信模糊候选”解析物品。
 *
 * <p>
 * 名称快照按官方独立主表保存，社区名称跳板分别保存；每次查询只组合只读视图。命中缓存不读取数据库，启动不强制加载全部数据。
 * </p>
 */
@Service
public class WarframeItemResolverServiceImpl implements WarframeItemResolverService {

    /** 与最佳匹配的分差在此范围内时保留歧义。 */
    private static final double FUZZY_AMBIGUITY_MARGIN = 0.04D;
    private static final String ALIAS_REPLACEMENT_VIEW = "alias-replacements";
    private static final Pattern PRIME_SUFFIX = Pattern.compile("(?i)(?:\\s+prime|(?<=[^a-z])p)$");
    private static final Pattern INFIX_PRIME = Pattern.compile("(?i)(?<=\\p{IsHan})p(?=\\p{IsHan})");
    private static final Pattern NORMALIZED_PRIME_SUFFIX = Pattern.compile("(?:prime|(?<=\\p{IsHan})p)$");

    /** 已采纳的官方静态目录。 */
    @Resource
    private WarframeOfficialLookupService warframeOfficialLookupService;
    /** 已采纳的人工别名与术语白名单。 */
    @Resource
    private WarframeCommunityCatalogService warframeCommunityCatalogService;
    /** 缓存社区目录对应的已编译替换规则。 */
    @Resource
    private WarframeDatasetCache warframeDatasetCache;

    /**
     * 通用物品搜索允许中文简称和高置信纠错；不代表 OCR 已确认原文身份。
     *
     * @param input 待解析或校验的输入。
     * @return 游戏资料物品解析状态对象。
     */
    public WarframeItemResolutionDTO resolve(String input) {
        String normalized = WarframeNameNormalizer.item(input);
        if (CharSequenceUtil.isBlank(normalized)) {
            return WarframeItemResolutionDTO.notFound();
        }

        SearchIndex index = searchIndex();
        WarframeItemResolutionDTO exact = exactResolution(index, input, normalized);
        if (CharSequenceUtil.trim(input).startsWith("/") || exact.found() || exact.ambiguous()) {
            return exact;
        }

        // 中文玩家经常省略物品前缀，例如“电池”。参考项目不会把这种输入
        // 直接判定为未找到，而是从词库返回候选，让命令层决定直达或提示补全。
        WarframeItemResolutionDTO localizedContains = resolveLocalizedContains(index, normalized);
        if (localizedContains.found() || localizedContains.ambiguous()) {
            return localizedContains;
        }

        return fuzzyResolve(index, normalized);
    }

    /**
     * 仅确认完整路径、名称或已采纳别名，不用子串或模糊纠错确认武器变体。
     *
     * @param input 待解析或校验的输入。
     * @return 游戏资料物品解析状态对象。
     */
    public WarframeItemResolutionDTO resolveExact(String input) {
        String normalized = WarframeNameNormalizer.item(input);
        return CharSequenceUtil.isBlank(normalized) ? WarframeItemResolutionDTO.notFound()
            : exactResolution(searchIndex(), input, normalized);
    }

    /**
     * 社区映射优先于官方名称，歧义不得被后续匹配掩盖。
     *
     * @param index 本次解析或查找使用的业务索引；按已经确认的业务身份组织。
     * @param input 待解析或校验的输入。
     * @param normalized 规范化。
     * @return 游戏资料物品解析状态对象。
     */
    private static WarframeItemResolutionDTO exactResolution(SearchIndex index, String input, String normalized) {
        String raw = CharSequenceUtil.trim(input);
        if (raw.startsWith("/")) {
            return resolveKeys(index,
                index.nameKeys(normalized).stream().filter(key -> raw.equals(index.item(key).bkey())).toList(),
                WarframeItemMatchSource.INPUT);
        }
        WarframeItemResolutionDTO aliases =
            resolveKeys(index, index.aliasKeys(normalized), WarframeItemMatchSource.ALIAS);
        if (aliases.found() || aliases.ambiguous())
            return aliases;
        return resolveKeys(index, index.nameKeys(normalized), WarframeItemMatchSource.INPUT);
    }

    /**
     * 结合官方名称、译名与社区别名生成市场查询候选词。
     *
     * <p>
     * Warframe Market 的词库不是官方导出表的简单别名表。这里保留原始输入，并补充物品别名、Prime 变体和常见部件英文词，供 WM 目录做候选评分；Wiki 专用术语不参与该链路。
     * </p>
     *
     * @param input 待解析或校验的输入。
     * @return 按当前条件筛选或转换后的数据集合。
     */
    public List<WarframeMarketSearchTermDTO> marketSearchTerms(String input) {
        String raw = CharSequenceUtil.trimToEmpty(input);
        if (CharSequenceUtil.isBlank(raw))
            return List.of();

        Set<WarframeMarketSearchTermDTO> terms = new LinkedHashSet<>();
        terms.add(new WarframeMarketSearchTermDTO(raw, WarframeItemMatchSource.INPUT));
        Map<String, List<String>> aliases = warframeCommunityCatalogService.aliasTargets();
        aliases.getOrDefault(WarframeNameNormalizer.item(raw), List.of())
            .forEach(aliasTarget -> addMarketTerm(terms, aliasTarget, WarframeItemMatchSource.ALIAS));
        List<AliasReplacement> replacements = aliasReplacements();
        addResolvedMarketTerms(terms, raw, replacements);
        String base = PRIME_SUFFIX.matcher(raw).replaceFirst("").strip();
        if (!base.equals(raw) && !base.isBlank()) {
            String key = WarframeNameNormalizer.item(base);
            Set<WarframeMarketSearchTermDTO> bases = new LinkedHashSet<>();
            aliases.getOrDefault(key, List.of())
                .forEach(aliasTarget -> addMarketTerm(bases, aliasTarget, WarframeItemMatchSource.ALIAS));
            if (bases.isEmpty() && WarframeNameNormalizer.hasChinese(key)) {
                aliases.entrySet().stream()
                    .filter(entry -> entry.getKey().startsWith(key)
                        && !NORMALIZED_PRIME_SUFFIX.matcher(entry.getKey()).find())
                    .flatMap(entry -> entry.getValue().stream())
                    .filter(name -> !WarframeNameNormalizer.item(name).endsWith("prime"))
                    .forEach(aliasTarget -> addMarketTerm(bases, aliasTarget, WarframeItemMatchSource.FRAGMENT));
            }
            addResolvedMarketTerms(bases, base, replacements);
            terms.add(new WarframeMarketSearchTermDTO(base + " Prime", WarframeItemMatchSource.INPUT));
            terms.add(new WarframeMarketSearchTermDTO("Primed " + base, WarframeItemMatchSource.INPUT));
            for (WarframeMarketSearchTermDTO baseTerm : bases) {
                terms.add(new WarframeMarketSearchTermDTO(baseTerm.text() + " Prime", baseTerm.source()));
                terms.add(new WarframeMarketSearchTermDTO("Primed " + baseTerm.text(), baseTerm.source()));
            }
        }
        return List.copyOf(terms);
    }

    /**
     * 展开复合别名并保留官方物品解析的匹配阶段。
     *
     * @param terms 已收集的市场候选词
     * @param input 原查询或拆掉 Prime 后缀后的名称
     * @param replacements 当前目录中的别名替换规则
     */
    private void addResolvedMarketTerms(Set<WarframeMarketSearchTermDTO> terms, String input,
        List<AliasReplacement> replacements) {
        String expanded = replaceAliases(input, replacements);
        WarframeItemMatchSource expansionSource =
            input.equals(expanded) ? WarframeItemMatchSource.INPUT : WarframeItemMatchSource.ALIAS;
        addMarketTerm(terms, expanded, expansionSource);
        WarframeItemResolutionDTO resolution = resolve(expanded);
        if (resolution.found()) {
            WarframeItemMatchSource source =
                resolution.source() == WarframeItemMatchSource.INPUT ? expansionSource : resolution.source();
            addMarketTerm(terms, resolution.item().getOfficialName(), source);
            addMarketTerm(terms, resolution.item().getLocalizedName(), source);
        }
    }

    /**
     * 收录非空名称，同一个名称可以保留多条命中依据。
     *
     * @param terms 已收集的市场候选词
     * @param text 候选名称
     * @param source 命中来源
     */
    private static void addMarketTerm(Set<WarframeMarketSearchTermDTO> terms, String text,
        WarframeItemMatchSource source) {
        if (CharSequenceUtil.isNotBlank(text))
            terms.add(new WarframeMarketSearchTermDTO(text.trim(), source));
    }

    /** {@inheritDoc} */
    @Override
    public List<WarframeMarketSearchTermDTO> exactMarketSearchTerms(String input) {
        String raw = CharSequenceUtil.trimToEmpty(input);
        List<AliasReplacement> replacements = aliasReplacements();
        SearchIndex index = searchIndex();
        Set<WarframeMarketSearchTermDTO> terms = new LinkedHashSet<>();
        addExactMarketTerms(terms, raw, replacements, index);
        String base = CharSequenceUtil.trim(PRIME_SUFFIX.matcher(raw).replaceFirst(""));
        if (!base.equals(raw) && CharSequenceUtil.isNotBlank(base)) {
            Set<WarframeMarketSearchTermDTO> bases = new LinkedHashSet<>();
            addExactMarketTerms(bases, base, replacements, index);
            for (WarframeMarketSearchTermDTO baseTerm : bases)
                addMarketTerm(terms, baseTerm.text() + " Prime", baseTerm.source());
        }
        return List.copyOf(terms);
    }

    /** {@inheritDoc} */
    @Override
    public List<String> auctionWeaponSearchTerms(String input) {
        return exactMarketSearchTerms(input).stream().map(WarframeMarketSearchTermDTO::text).distinct().toList();
    }

    /**
     * 收录原查询、完整名称的其他译名及已采纳别名，并标明是否经过别名展开。
     *
     * @param terms 已收集的候选词
     * @param input 待展开的查询
     * @param replacements 本次使用的社区别名规则
     * @param index 本次使用的只读名称索引
     */
    private static void addExactMarketTerms(Set<WarframeMarketSearchTermDTO> terms, String input,
        List<AliasReplacement> replacements, SearchIndex index) {
        addMarketTerm(terms, input, WarframeItemMatchSource.INPUT);
        String expanded = replaceAliases(input, replacements);
        addMarketTerm(terms, expanded,
            input.equals(expanded) ? WarframeItemMatchSource.INPUT : WarframeItemMatchSource.ALIAS);
        String normalizedInput = WarframeNameNormalizer.item(input);
        for (String name : Stream.of(input, expanded).map(WarframeNameNormalizer::item).distinct().toList()) {
            Map<String, WarframeItemMatchSource> keysBySource = new LinkedHashMap<>();
            WarframeItemMatchSource inputSource =
                normalizedInput.equals(name) ? WarframeItemMatchSource.INPUT : WarframeItemMatchSource.ALIAS;
            index.nameKeys(name).forEach(key -> keysBySource.putIfAbsent(key, inputSource));
            index.aliasKeys(name).forEach(key -> keysBySource.putIfAbsent(key, WarframeItemMatchSource.ALIAS));
            keysBySource.forEach((key, source) -> {
                WarframeOfficialNameDTO item = index.item(key);
                if (item != null) {
                    addMarketTerm(terms, item.officialName(), source);
                    addMarketTerm(terms, item.localizedName(), source);
                }
            });
        }
    }

    /** 显式预热名称索引；启动时不强制装载全部表，按需调用。 */
    @Override
    public void warmUp() {
        searchIndex();
    }

    /**
     * 组合独立快照的只读视图；不复制全量官方记录，也不缓存跨来源解析结果。
     *
     * @return 仅在本次查询有效的名称关联视图。
     */
    private SearchIndex searchIndex() {
        List<WarframeOfficialNameIndexDTO> official = Arrays.stream(WarframeOfficialDataDomain.values())
            .filter(WarframeOfficialDataDomain::itemIndex).map(warframeOfficialLookupService::nameIndex).toList();
        WarframeOfficialNameIndexDTO localizations =
            warframeOfficialLookupService.nameIndex(WarframeOfficialDataDomain.ITEM_LOCALIZATION);
        return new SearchIndex(official, localizations, warframeCommunityCatalogService.aliasTargets());
    }

    /**
     * 将本地化名称关联回真实业务对象，不把文本词条变成缺少属性的物品候选。
     *
     * @param official 本次读取的独立业务表名称索引。
     * @param localizations 同一请求读取的独立本地化索引。
     * @param name 已规范化的名称。
     * @return 能对应实际业务记录的候选身份流。
     */
    private static Stream<String> localizedKeys(List<WarframeOfficialNameIndexDTO> official,
        WarframeOfficialNameIndexDTO localizations, String name) {
        return localizations.names().getOrDefault(name, List.of()).stream().map(localizations.items()::get)
            .filter(Objects::nonNull).flatMap(row -> WarframeOfficialReferenceKeys.candidates(row.bkey()).stream())
            .flatMap(bkey -> official.stream().map(index -> {
                if (index.items().isEmpty())
                    return null;
                String domain = index.items().values().iterator().next().domainCode();
                String key = WarframeOfficialNameIndexDTO.identity(domain, bkey);
                return index.items().containsKey(key) ? key : null;
            }).filter(Objects::nonNull));
    }

    /**
     * 只在本次查询补齐缺失名称，完整属性仍由原业务主表及其子树提供。
     *
     * @param row 真实业务记录的轻量名称投影。
     * @param localizations 独立本地化表索引，不缓存跨表派生结果。
     * @return 保留原业务身份及详情路由的名称投影。
     */
    private static WarframeOfficialNameDTO localize(WarframeOfficialNameDTO row,
        WarframeOfficialNameIndexDTO localizations) {
        if (WarframeNameNormalizer.hasChinese(row.localizedName()))
            return row;
        for (String bkey : WarframeOfficialReferenceKeys.candidates(row.bkey())) {
            WarframeOfficialNameDTO text = localizations.items().get(
                WarframeOfficialNameIndexDTO.identity(WarframeOfficialDataDomain.ITEM_LOCALIZATION.domainCode(), bkey));
            if (text != null && CharSequenceUtil.isNotBlank(text.localizedName()))
                return new WarframeOfficialNameDTO(row.databaseId(), row.bkey(), row.domainCode(), row.officialName(),
                    text.localizedName(), row.parentName(), row.productCategory(), row.wikiSlug(), row.marketSlug());
        }
        return row;
    }

    /**
     * 多目标黑话不替换；最长的唯一别名优先，避免截断复合名称。
     *
     * @return 当前社区快照对应的预编译规则。
     */
    private List<AliasReplacement> aliasReplacements() {
        List<WarframeCommunityRecordDTO<AliasDTO>> source = warframeCommunityCatalogService.aliases();
        if (source.isEmpty())
            return List.of();
        return warframeDatasetCache.project(WarframeDatasetCacheNames.community(WarframeCommunityDataset.ALIAS),
            ALIAS_REPLACEMENT_VIEW, source, () -> compileAliases(source));
    }

    /**
     * 编译别名集合。
     *
     * @param source 来源
     * @return 匹配到的别名{@code Replacement}列表
     */
    private static List<AliasReplacement> compileAliases(List<WarframeCommunityRecordDTO<AliasDTO>> source) {
        List<AliasDTO> aliases = source.stream().map(WarframeCommunityRecordDTO::details).filter(
            alias -> CharSequenceUtil.isNotBlank(alias.aliasName()) && CharSequenceUtil.isNotBlank(alias.targetName()))
            .sorted(Comparator.comparingInt((AliasDTO alias) -> alias.aliasName().length()).reversed()).toList();
        Map<String, Set<String>> targets = new LinkedHashMap<>();
        for (AliasDTO alias : aliases) {
            targets.computeIfAbsent(WarframeNameNormalizer.item(alias.aliasName()), ignored -> new LinkedHashSet<>())
                .add(WarframeNameNormalizer.item(alias.targetName()));
        }
        // 逐个替换必须保持最长别名优先，避免短别名截断复合黑话。
        return aliases.stream().filter(alias -> targets.get(WarframeNameNormalizer.item(alias.aliasName())).size() == 1)
            .map(WarframeItemResolverServiceImpl::compileAlias).toList();
    }

    /**
     * 按完整空白词边界替换，源与目标都作字面文本处理。
     *
     * @param alias 人工维护的来源名称和目标名称。
     * @return 可跨调用复用的字面文本替换。
     */
    private static AliasReplacement compileAlias(AliasDTO alias) {
        String source = alias.aliasName();
        boolean chinese =
            source.codePoints().anyMatch(code -> Character.UnicodeScript.of(code) == Character.UnicodeScript.HAN);
        String pattern = chinese ? Pattern.quote(source) : "(?<!\\S)" + Pattern.quote(source) + "(?!\\S)";
        return new AliasReplacement(Pattern.compile(pattern, Pattern.CASE_INSENSITIVE),
            Matcher.quoteReplacement(alias.targetName()));
    }

    /**
     * 替换别名集合。
     *
     * @param input 输入
     * @param replacements {@code replacements}
     * @return {@code replace}别名集合文本
     */
    private static String replaceAliases(String input, List<AliasReplacement> replacements) {
        String result = INFIX_PRIME.matcher(input).replaceAll(" Prime ");
        for (AliasReplacement replacement : replacements)
            result = replacement.pattern().matcher(result).replaceAll(replacement.target());
        return result;
    }

    /** 单一可确定目标的社区文本替换。 */
    private record AliasReplacement(Pattern pattern, String target) {
    }

    /**
     * 中文省略前缀属于一般搜索便利能力，精确 OCR 确认不会调用此方法。
     *
     * @param index 本次解析或查找使用的业务索引；按已经确认的业务身份组织。
     * @param normalizedInput 规范化输入。
     * @return 游戏资料物品解析状态对象。
     */
    private static WarframeItemResolutionDTO resolveLocalizedContains(SearchIndex index, String normalizedInput) {
        // 各表的键已带领域前缀。直接遍历所属表，避免每个键都重新在全部索引中定位一次。
        List<String> candidates =
            index.official().stream().flatMap(domain -> domain.items().entrySet().stream()).filter(entry -> {
                String name = localize(entry.getValue(), index.localizations()).localizedName();
                return CharSequenceUtil.isNotBlank(name) && WarframeNameNormalizer.item(name).contains(normalizedInput);
            }).map(Map.Entry::getKey).toList();
        return resolveKeys(index, candidates, WarframeItemMatchSource.FRAGMENT);
    }

    /**
     * 返回高分附近的全部候选，不因数据库返回顺序选中某个变体。
     *
     * @param index 本次解析或查找使用的业务索引；按已经确认的业务身份组织。
     * @param input 待解析或校验的输入。
     * @return 游戏资料物品解析状态对象。
     */
    private WarframeItemResolutionDTO fuzzyResolve(SearchIndex index, String input) {
        if (input.codePointCount(0, input.length()) <= 2) {
            return WarframeItemResolutionDTO.notFound();
        }

        Map<String, Double> scores = new LinkedHashMap<>();
        // 先计算名称相似度，只有达标的名称才关联到业务记录。同名跨表候选仍按各自身份保留。
        for (WarframeOfficialNameIndexDTO domain : index.official()) {
            collectFuzzyScores(domain.names().keySet(), domain.names()::get, input, scores);
        }
        collectFuzzyScores(index.localizations().names().keySet(),
            name -> localizedKeys(index.official(), index.localizations(), name).toList(), input, scores);
        collectFuzzyScores(index.aliasTargets().keySet(), index::aliasKeys, input, scores);
        if (CollUtil.isEmpty(scores)) {
            return WarframeItemResolutionDTO.notFound();
        }

        double bestScore = scores.values().stream().mapToDouble(Double::doubleValue).max().orElse(0D);
        List<String> candidateKeys =
            scores.entrySet().stream().filter(entry -> bestScore - entry.getValue() <= FUZZY_AMBIGUITY_MARGIN)
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed().thenComparing(Map.Entry::getKey))
                .map(Map.Entry::getKey).toList();
        return resolveKeys(index, candidateKeys, WarframeItemMatchSource.TYPO);
    }

    /**
     * 对每个身份保留最佳文本分数；分数不是统计置信度。
     *
     * @param terms 当前来源的规范化名称。
     * @param lookup 评分达标后按名称查找当前来源对应的业务身份。
     * @param input 待解析或校验的输入。
     * @param scores 评分。
     */
    private static void collectFuzzyScores(Set<String> terms, Function<String, List<String>> lookup, String input,
        Map<String, Double> scores) {
        for (String candidate : terms) {
            double score = WarframeNameSimilarity.typoScore(input, candidate);
            if (score == 0) {
                continue;
            }
            for (String key : lookup.apply(candidate)) {
                scores.merge(key, score, Math::max);
            }
        }
    }

    /**
     * 将索引身份投影为完整候选，并在来源选择后保留同名歧义。
     *
     * @param index 本次解析或查找使用的业务索引；按已经确认的业务身份组织。
     * @param keys 待处理的查找键集合
     * @param source 产生这些候选键的匹配阶段
     * @return 游戏资料物品解析状态对象
     */
    private static WarframeItemResolutionDTO resolveKeys(SearchIndex index, List<String> keys,
        WarframeItemMatchSource source) {
        if (CollUtil.isEmpty(keys)) {
            return WarframeItemResolutionDTO.notFound();
        }
        List<WarframeItemDTO> matches = keys.stream().map(index::item).filter(Objects::nonNull).distinct()
            .map(WarframeItemResolverServiceImpl::toItem).sorted(itemComparator()).toList();
        List<WarframeItemDTO> prioritized = prioritize(matches);
        if (prioritized.size() == 1) {
            return WarframeItemResolutionDTO.resolved(prioritized.getFirst(), source);
        }
        return CollUtil.isEmpty(prioritized) ? WarframeItemResolutionDTO.notFound()
            : WarframeItemResolutionDTO.ambiguous(prioritized, source);
    }

    /**
     * 维护同身份择优在官方目录读取时完成；名称碰撞不通过遗留来源等级消歧。
     *
     * @param matches 匹配集合。
     * @return 按当前条件筛选或转换后的数据集合。
     */
    private static List<WarframeItemDTO> prioritize(List<WarframeItemDTO> matches) {
        return matches;
    }

    /**
     * 稳定候选顺序只用于展示，不代表来源优先级。
     *
     * @return 比较器对象。
     */
    private static Comparator<WarframeItemDTO> itemComparator() {
        return Comparator
            .comparing(
                (WarframeItemDTO warframeItem) -> CharSequenceUtil.blankToDefault(warframeItem.getLocalizedName(), ""))
            .thenComparing(item -> CharSequenceUtil.blankToDefault(item.getOfficialName(), ""))
            .thenComparing(item -> CharSequenceUtil.blankToDefault(item.getSourceKey(), ""));
    }

    /**
     * 仅为命中候选构造可交付 DTO，调用方不能修改缓存中的不可变名称投影。
     *
     * @param row 轻量名称投影。
     * @return 当前查询独有的物品结果。
     */
    private static WarframeItemDTO toItem(WarframeOfficialNameDTO row) {
        WarframeItemDTO item = new WarframeItemDTO();
        item.setId(row.databaseId());
        item.setSourceKey(row.bkey());
        item.setDomainCode(row.domainCode());
        item.setOfficialName(row.officialName());
        item.setLocalizedName(row.localizedName());
        item.setParentName(row.parentName());
        item.setProductCategory(row.productCategory());
        item.setWikiSlug(row.wikiSlug());
        item.setMarketSlug(row.marketSlug());
        return item;
    }

    /** 本次查询的来源隔离索引视图，不另外复制或缓存合并目录。 */
    private record SearchIndex(List<WarframeOfficialNameIndexDTO> official, WarframeOfficialNameIndexDTO localizations,
        Map<String, List<String>> aliasTargets) {

        /** 按领域限定的身份查找单条记录，只为实际候选补齐译名。 */
        private WarframeOfficialNameDTO item(String key) {
            return official.stream().map(domain -> domain.items().get(key)).filter(Objects::nonNull).findFirst()
                .map(row -> localize(row, localizations)).orElse(null);
        }

        /** 合并同一规范名称下的官方名称和本地化引用，保留不同身份。 */
        private List<String> nameKeys(String name) {
            Stream<String> matches =
                official.stream().flatMap(domain -> domain.names().getOrDefault(name, List.of()).stream());
            return Stream.concat(matches, localizedKeys(official, localizations, name)).distinct().toList();
        }

        /** 只展开本次命中的社区别名，保留多目标歧义。 */
        private List<String> aliasKeys(String alias) {
            return aliasTargets.getOrDefault(alias, List.of()).stream()
                .flatMap(target -> nameKeys(WarframeNameNormalizer.item(target)).stream()).distinct().toList();
        }
    }
}
