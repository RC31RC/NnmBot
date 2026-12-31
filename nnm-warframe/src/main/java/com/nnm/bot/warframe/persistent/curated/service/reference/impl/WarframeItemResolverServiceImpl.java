package com.nnm.bot.warframe.persistent.curated.service.reference.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import com.nnm.bot.warframe.normalization.WarframeNameSimilarity;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeItemMatchSource;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeItemDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeItemNameDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeItemResolutionDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeMarketSearchTermDTO;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeCommunityCatalogService;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeItemResolverService;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeWikiSearchService;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialReferenceKeys;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameIndexDTO;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialLookupService;
import jakarta.annotation.Resource;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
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

    private static final Pattern WORD_BREAK = Pattern.compile("(?U)\\s+");
    /** 中文装备可连写版本；英文名称中的末尾字母 P 不能单独视为版本。 */
    private static final Pattern ITEM_PRIME = Pattern.compile("(?i)(?:\\s+|(?<=\\p{IsHan}))(?:prime|p)$");
    private static final Pattern MOD_PRIME = Pattern.compile("(?i)^p\\s*(?=\\p{IsHan})");
    private static final Pattern PRIME_SUFFIX = Pattern.compile("(?i)(?:\\s+prime|(?<=[^a-z])p)$");
    private static final Pattern NORMALIZED_PRIME_SUFFIX = Pattern.compile("(?:prime|(?<=\\p{IsHan})p)$");

    /** 仅资料查询未命中时补充受管检索词，不参与市场和紫卡候选生成。 */
    @Resource
    private WarframeWikiSearchService warframeWikiSearchService;
    /** 已采纳的官方静态目录。 */
    @Resource
    private WarframeOfficialLookupService warframeOfficialLookupService;
    /** 已采纳的人工别名与术语白名单。 */
    @Resource
    private WarframeCommunityCatalogService warframeCommunityCatalogService;

    /** 整词优先，再从右侧逐个保留限定词，不在任意字符串中替换简称。 */
    @Override
    public WarframeItemNameDTO resolveName(String input) {
        String raw = CharSequenceUtil.trimToEmpty(input);
        if (raw.isEmpty() || raw.startsWith("/"))
            return new WarframeItemNameDTO(raw, List.of(), false);
        return expandName(raw, warframeCommunityCatalogService.aliasTargets());
    }

    /**
     * 只在原名未命中后比较当前快照中的别名键，不展开每个目标，也不改动精确解析。 先取下 Prime 和部件，评分后原样带回，避免把型号或蓝图误当成错字。
     */
    @Override
    public List<String> suggestAliasNames(String input) {
        String key = WarframeNameNormalizer.item(input);
        if (key.length() < 2 || !WarframeNameNormalizer.hasChinese(key) || input.strip().startsWith("/"))
            return List.of();
        return aliasSuggestions(key, warframeCommunityCatalogService.aliasTargets(), true);
    }

    /** 分域查询复用本次别名快照。只有允许查武器时才验证带修饰词的武器变体。 */
    private List<String> aliasSuggestions(String key, Map<String, List<String>> aliases, boolean allowWeapons) {
        if (aliases.isEmpty() || aliases.containsKey(key))
            return List.of();
        String part = WarframeNameNormalizer.attachedPart(key);
        String base = key.substring(0, key.length() - part.length());
        if (aliases.containsKey(base))
            return List.of();
        String stem = NORMALIZED_PRIME_SUFFIX.matcher(base).replaceFirst("");
        if (stem.length() < 2 || aliases.containsKey(stem))
            return List.of();
        List<String> suggestions = WarframeNameSimilarity.closestShortNames(stem, aliases.keySet());
        String suffix = key.substring(stem.length());
        // 仅在连写的整个词未命中时再尝试修正其中的别名。变体修饰词必须原样保留。
        if (allowWeapons && suggestions.isEmpty() && suffix.isEmpty() && stem.length() >= 4)
            return suggestWeaponVariants(stem, aliases);
        return suffix.isEmpty() ? suggestions : suggestions.stream().map(alias -> alias + suffix).toList();
    }

    /** 在首尾尝试别名纠错，只有官方武器及父路径证实了剩余修饰词，才允许这次拆分。 */
    private List<String> suggestWeaponVariants(String key, Map<String, List<String>> aliases) {
        Map<String, Double> scores = new LinkedHashMap<>();
        for (String alias : aliases.keySet()) {
            int boundary = key.length() - alias.length();
            if (alias.length() < 2 || boundary < 2)
                continue;
            double start = WarframeNameSimilarity.shortNameScore(key.substring(0, alias.length()), alias);
            if (start > 0)
                scores.put(alias + key.substring(alias.length()), start);
            double end = WarframeNameSimilarity.shortNameScore(key.substring(boundary), alias);
            if (end > 0)
                scores.put(key.substring(0, boundary) + alias, end);
        }
        return WarframeNameSimilarity.bestKeys(scores).stream().filter(candidate -> {
            Set<WarframeMarketSearchTermDTO> verified = new LinkedHashSet<>();
            addWeaponVariants(verified, candidate, aliases);
            return !verified.isEmpty();
        }).toList();
    }

    /**
     * 仅在原目录查无结果后启用。先核对正式武器名和变体，再复原别名、限定词和简称。 此处只生成检索词。配方、遗物和掉落的收录范围各自独立，不要求它们存在相同的装备主记录。
     */
    @Override
    public WarframeItemNameDTO suggestQueryNames(String input, List<WarframeOfficialDataDomain> domains) {
        String raw = CharSequenceUtil.trimToEmpty(input);
        String key = WarframeNameNormalizer.item(raw);
        WarframeItemNameDTO empty = new WarframeItemNameDTO(raw, List.of(), false);
        if (key.length() < 2 || raw.startsWith("/") || !WarframeNameNormalizer.hasChinese(key))
            return empty;
        Map<String, List<String>> aliases = warframeCommunityCatalogService.aliasTargets();
        if (aliases.containsKey(key))
            return empty;
        // 已有正式武器纠错具有前后锚点。先核对它，避免相似但无关的别名抢占已知武器。
        boolean allowWeapons = domains.contains(WarframeOfficialDataDomain.WEAPON);
        if (allowWeapons) {
            List<String> variants = verifiedWeaponVariants(key, aliases);
            if (!variants.isEmpty())
                return new WarframeItemNameDTO(raw, variants, true);
            List<WarframeOfficialNameDTO> weapons = suggestWeaponNames(raw);
            if (!weapons.isEmpty())
                return new WarframeItemNameDTO(raw, weapons.stream().map(WarframeOfficialNameDTO::localizedName)
                    .filter(Objects::nonNull).distinct().toList(), false);
        }
        List<String> corrections = aliasSuggestions(key, aliases, allowWeapons);
        if (!corrections.isEmpty()) {
            Set<String> names = new LinkedHashSet<>();
            for (String correction : corrections) {
                WarframeItemNameDTO expanded = expandName(correction, aliases);
                if (expanded.alias())
                    names.addAll(expanded.candidates());
                else if (allowWeapons)
                    names.addAll(verifiedWeaponVariants(correction, aliases));
            }
            return new WarframeItemNameDTO(raw, List.copyOf(names), true);
        }
        if (expandName(raw, aliases).alias())
            return empty;
        if (domains.contains(WarframeOfficialDataDomain.ARCANE)) {
            List<String> arcanes = correctedArcaneNames(key);
            if (!arcanes.isEmpty()) {
                // 裸简称纠错后仍可能同时对应 MOD。只有明确指定赋能的查询才收窄到赋能本身。
                if (domains.contains(WarframeOfficialDataDomain.UPGRADE)
                    && key.equals(WarframeNameNormalizer.arcaneShortName(key))) {
                    Set<String> candidates = new LinkedHashSet<>(arcanes);
                    arcanes.stream().map(WarframeNameNormalizer::item).map(WarframeNameNormalizer::arcaneShortName)
                        .flatMap(this::relatedMods).map(WarframeOfficialNameDTO::localizedName).filter(Objects::nonNull)
                        .forEach(candidates::add);
                    return new WarframeItemNameDTO(raw, List.copyOf(candidates), false);
                }
                return new WarframeItemNameDTO(raw, arcanes, false);
            }
        }
        return empty;
    }

    /** 复用拍卖的父武器校验，只保留同一变体的公开中文名，避免把两种语言当成两个选择。 */
    private List<String> verifiedWeaponVariants(String key, Map<String, List<String>> aliases) {
        Set<WarframeMarketSearchTermDTO> terms = new LinkedHashSet<>();
        addWeaponVariants(terms, key, aliases);
        return terms.stream().map(WarframeMarketSearchTermDTO::text).filter(WarframeNameNormalizer::hasChinese)
            .distinct().toList();
    }

    /** 只在已采纳赋能名称中打分。不依赖游戏内物品是否同时有市场挂单。 */
    private List<String> correctedArcaneNames(String key) {
        String shortName = WarframeNameNormalizer.arcaneShortName(key);
        if (shortName.length() < 2)
            return List.of();
        WarframeOfficialNameIndexDTO index = warframeOfficialLookupService.nameIndex(WarframeOfficialDataDomain.ARCANE);
        Map<String, Double> scores = new LinkedHashMap<>();
        for (WarframeOfficialNameDTO row : index.items().values()) {
            String name = row.localizedName();
            if (name == null || !name.startsWith("赋能·"))
                continue;
            String candidate = WarframeNameNormalizer.arcaneShortName(WarframeNameNormalizer.item(name));
            if (shortName.equals(candidate))
                return List.of(name);
            double score = WarframeNameSimilarity.shortNameScore(shortName, candidate);
            if (score > 0)
                scores.put(name, score);
        }
        return WarframeNameSimilarity.bestKeys(scores);
    }

    /** 仅匹配比类名长的别名，避免把同名战甲当成同伴。结果只来自当前别名快照。 */
    @Override
    public List<String> aliasTargetsBySuffix(String suffix) {
        String key = WarframeNameNormalizer.item(suffix);
        if (key.isEmpty())
            return List.of();
        return warframeCommunityCatalogService.aliasTargets().entrySet().stream()
            .filter(entry -> entry.getKey().length() > key.length() && entry.getKey().endsWith(key))
            .flatMap(entry -> entry.getValue().stream()).distinct().sorted().toList();
    }

    /** 同一请求内使用同一版别名，以免目录更新时前缀和完整名称分属两版。 */
    private static WarframeItemNameDTO expandName(String raw, Map<String, List<String>> aliases) {
        List<String> exact = aliases.get(WarframeNameNormalizer.item(raw));
        if (exact != null)
            return new WarframeItemNameDTO(raw, exact, true);

        String separated = WORD_BREAK.matcher(raw).replaceAll(" ");
        // 先保护紧贴“蓝图”的完整别名。例如“石头蓝图”中的“头”属于战甲别名。
        if (separated.endsWith("蓝图")) {
            String base = separated.substring(0, separated.length() - "蓝图".length());
            List<String> targets = aliases.get(WarframeNameNormalizer.item(base));
            if (targets != null)
                return new WarframeItemNameDTO(raw, targets.stream().map(target -> target + " 蓝图").toList(), true);
        }
        String part = WarframeNameNormalizer.attachedPart(separated);
        if (!part.isEmpty())
            separated = separated.substring(0, separated.length() - part.length()) + " " + part;
        // 从最长的独立词组向左查找，命中后只处理一次后缀，禁止把一个别名递归替换成另一个。
        for (int end = separated.length(); end > 0;) {
            String prefix = separated.substring(0, end);
            List<String> targets = end == separated.length() ? null : aliases.get(WarframeNameNormalizer.item(prefix));
            String suffix = separated.substring(end).strip();
            Matcher version = ITEM_PRIME.matcher(prefix);
            if (targets == null && version.find()) {
                String base = prefix.substring(0, version.start()).strip();
                targets = aliases.get(WarframeNameNormalizer.item(base));
                if (targets == null && version.group().strip().equalsIgnoreCase("p"))
                    targets = List.of(base);
                suffix = ("Prime " + suffix).strip();
            }
            if (targets != null) {
                String qualifier = suffix.replaceFirst("(^| )头(?=蓝图$|$)", "$1头部").replaceFirst("(^| )总图$", "$1蓝图");
                return new WarframeItemNameDTO(raw,
                    targets.stream().map(target -> (target + " " + qualifier).strip()).distinct().toList(), true);
            }
            int boundary = prefix.lastIndexOf(' ');
            end = boundary < 0 ? 0 : boundary;
        }
        return new WarframeItemNameDTO(raw, List.of(separated), false);
    }

    /**
     * 无分类的玩家查询才组合完整目录。沿用已有本地化关联，但最终必须复核公开名称； 市场、紫卡和外部协议仍可通过 resolveExact 使用内部业务键。
     */
    @Override
    public WarframeItemResolutionDTO resolvePublicName(String input) {
        String raw = CharSequenceUtil.trimToEmpty(input);
        if (raw.isEmpty() || raw.startsWith("/"))
            return WarframeItemResolutionDTO.notFound();
        SearchIndex index = searchIndex();
        WarframeItemNameDTO name = expandName(raw, index.aliasTargets());
        String key = WarframeNameNormalizer.item(raw);
        // 完整登记的玩家称呼优先于推断出的赋能简称。明确查赋能时仍按该资料域处理。
        List<WarframeOfficialNameDTO> arcanes =
            index.aliasTargets().containsKey(key) ? List.of() : arcaneShortNames(key);
        if (arcanes.isEmpty())
            return resolveCandidates(publicRows(index, name),
                name.alias() ? WarframeItemMatchSource.ALIAS : WarframeItemMatchSource.INPUT);

        // 先交付完整身份和可验证的简称，再列出文字相近的 MOD，防止分页把精确目标挤出首页。
        Stream<WarframeOfficialNameDTO> exact = Stream.concat(publicRows(index, name), arcanes.stream());
        return resolveCandidates(Stream.concat(exact, relatedMods(key)), WarframeItemMatchSource.SHORT_NAME);
    }

    /** 实体查询展示纠错来源。保留 resolvePublicName 的严格契约，市场和自动识别不接受推断身份。 */
    @Override
    public WarframeItemResolutionDTO resolvePlayerName(String input) {
        WarframeItemResolutionDTO exact = resolvePublicName(input);
        if (exact.found() || exact.ambiguous())
            return exact;
        WarframeItemNameDTO suggested = suggestQueryNames(input, List.of(WarframeOfficialDataDomain.WEAPON,
            WarframeOfficialDataDomain.ARCANE, WarframeOfficialDataDomain.UPGRADE));
        if (suggested.candidates().isEmpty())
            return exact;
        return resolveCandidates(publicRows(searchIndex(), suggested), WarframeItemMatchSource.TYPO);
    }

    /** 按展开后的公开名称复核双语身份，防止把内部路径末段当成玩家称呼。 */
    private static Stream<WarframeOfficialNameDTO> publicRows(SearchIndex index, WarframeItemNameDTO name) {
        return name.keys().stream().flatMap(key -> index.nameKeys(key).stream().map(index::item)
            .filter(row -> row != null && row.matchesPublicName(key)));
    }

    /** 用既有赋能索引反查正式全名，避免把任意词尾、其他前缀或内部键当作别名。 */
    private List<WarframeOfficialNameDTO> arcaneShortNames(String key) {
        if (key.length() < 2)
            return List.of();
        WarframeOfficialNameIndexDTO arcanes =
            warframeOfficialLookupService.nameIndex(WarframeOfficialDataDomain.ARCANE);
        boolean chinese = WarframeNameNormalizer.hasChinese(key);
        String shortName = WarframeNameNormalizer.stripArcaneSuffix(key);
        String fullName = (chinese ? "赋能" : "arcane") + shortName;
        return arcanes.publicNames(fullName).stream().filter(row -> {
            String displayName = chinese ? row.localizedName() : row.officialName();
            return displayName != null
                && (chinese ? displayName.startsWith("赋能·")
                    : displayName.regionMatches(true, 0, "Arcane ", 0, "Arcane ".length()))
                && WarframeNameNormalizer.item(displayName).equals(fullName);
        }).toList();
    }

    /** 跨类型使用简称时保留同词 MOD。只有真实赋能简称命中后才检查 MOD 目录。 */
    private Stream<WarframeOfficialNameDTO> relatedMods(String key) {
        WarframeOfficialNameIndexDTO mods = warframeOfficialLookupService.nameIndex(WarframeOfficialDataDomain.UPGRADE);
        return mods.items().values().stream()
            .filter(row -> contains(row.localizedName(), key) || contains(row.officialName(), key))
            .sorted(Comparator.comparing(WarframeOfficialNameDTO::bkey));
    }

    /** 按需取单域索引或跨域名称目录。先查公开原名，正式名称命中时无需加载社区或其他资料。 */
    @Override
    public List<WarframeOfficialNameDTO> searchNames(String input, List<WarframeOfficialDataDomain> domains) {
        String raw = CharSequenceUtil.trimToEmpty(input);
        String key = WarframeNameNormalizer.item(raw);
        if (key.isEmpty() || raw.startsWith("/"))
            return List.of();
        List<WarframeOfficialNameIndexDTO> indexes =
            domains.stream().map(warframeOfficialLookupService::nameIndex).toList();
        List<WarframeOfficialNameDTO> exact = publicMatches(indexes, List.of(key));
        if (domains.contains(WarframeOfficialDataDomain.ARCANE)) {
            List<WarframeOfficialNameDTO> arcanes = arcaneShortNames(key);
            if (!arcanes.isEmpty()) {
                Stream<WarframeOfficialNameDTO> candidates = Stream.concat(exact.stream(), arcanes.stream());
                if (domains.size() > 1) {
                    WarframeItemNameDTO expanded = resolveName(raw);
                    if (expanded.alias()) {
                        List<WarframeOfficialNameDTO> registered = publicMatches(indexes, expanded.keys());
                        if (!registered.isEmpty())
                            return registered;
                    }
                    if (domains.contains(WarframeOfficialDataDomain.UPGRADE))
                        candidates = Stream.concat(candidates, relatedMods(key));
                }
                return candidates.distinct().toList();
            }
        }
        if (!exact.isEmpty())
            return exact;

        WarframeItemNameDTO name = resolveName(raw);
        List<String> keys = name.keys();
        if (name.alias() || !keys.contains(key)) {
            List<WarframeOfficialNameDTO> expanded = publicMatches(indexes, keys);
            // 版本简写本身也会产生展开词，例如把末尾 P 展成 Prime。仍允许纠正前面的别名。
            return expanded.isEmpty() ? publicMatches(indexes, suggestQueryNames(raw, domains).keys()) : expanded;
        }
        // P 前缀只用于 MOD 目录，不能让它改变武器、交易或裂罅的版本选择。
        Matcher mod = MOD_PRIME.matcher(raw);
        int upgrades = domains.indexOf(WarframeOfficialDataDomain.UPGRADE);
        if (upgrades >= 0 && mod.find())
            return indexes.get(upgrades).publicNames(WarframeNameNormalizer.item(raw.substring(mod.end()) + " Prime"));

        // 词条本身不是官方身份。只允许其检索词在当前目录再次精确命中，不用 Wiki 的模糊评分。
        List<String> alternatives = warframeWikiSearchService.equivalentKeys(raw);
        if (!alternatives.isEmpty()) {
            List<WarframeOfficialNameDTO> confirmed = publicMatches(indexes, alternatives);
            if (!confirmed.isEmpty())
                return confirmed;
        }
        String fragment = raw.toLowerCase(Locale.ROOT);
        List<WarframeOfficialNameDTO> fragments = indexes.stream()
            .flatMap(index -> index.items().values().stream()
                .filter(row -> contains(row.localizedName(), fragment) || contains(row.officialName(), fragment))
                .sorted(Comparator.comparing(WarframeOfficialNameDTO::bkey)))
            .toList();
        return fragments.isEmpty() ? publicMatches(indexes, suggestQueryNames(raw, domains).keys()) : fragments;
    }

    /** 复用武器名称快照，只对近分命中项反查公开名。内部键、路径尾段和别名不能独立确认证据。 */
    @Override
    public List<WarframeOfficialNameDTO> suggestWeaponNames(String input) {
        String key = WarframeNameNormalizer.item(input);
        if (!WarframeNameSimilarity.canCorrectWeaponName(key) || input.strip().startsWith("/")
            || warframeCommunityCatalogService.aliasTargets().containsKey(key))
            return List.of();
        WarframeOfficialNameIndexDTO weapons =
            warframeOfficialLookupService.nameIndex(WarframeOfficialDataDomain.WEAPON);
        Map<String, Double> scores = new LinkedHashMap<>();
        for (String candidate : weapons.names().keySet()) {
            double score = WarframeNameSimilarity.weaponTypoScore(key, candidate);
            if (score > 0) {
                for (WarframeOfficialNameDTO row : weapons.publicNames(candidate))
                    scores.merge(WarframeOfficialNameIndexDTO.identity(row.domainCode(), row.bkey()), score, Math::max);
            }
        }
        return WarframeNameSimilarity.bestKeys(scores).stream().map(weapons.items()::get).toList();
    }

    /** 只核对公开名称，同一行命中双语入口时去重。 */
    private static List<WarframeOfficialNameDTO> publicMatches(List<WarframeOfficialNameIndexDTO> indexes,
        List<String> keys) {
        if (indexes.size() == 1 && keys.size() == 1)
            return indexes.getFirst().publicNames(keys.getFirst());
        return indexes.stream().flatMap(index -> keys.stream().flatMap(key -> index.publicNames(key).stream()))
            .distinct().toList();
    }

    /** 官方记录允许单语名称缺失。 */
    private static boolean contains(String name, String fragment) {
        return name != null && name.toLowerCase(Locale.ROOT).contains(fragment);
    }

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
     * 普通市场只接收完整名称和确定的版本。家族、部件、纠错交给商品目录裁决， 不再对一段输入反复执行所有社区替换规则或跨表模糊纠错。
     */
    @Override
    public List<WarframeMarketSearchTermDTO> marketSearchTerms(String input) {
        String raw = CharSequenceUtil.trimToEmpty(input);
        Matcher prefix = MOD_PRIME.matcher(raw);
        if (prefix.find())
            raw = raw.substring(prefix.end()) + " Prime";
        SearchIndex index = searchIndex();
        Set<WarframeMarketSearchTermDTO> terms = new LinkedHashSet<>();
        WarframeItemNameDTO expanded = expandName(raw, index.aliasTargets());
        addMarketNames(terms, expanded, index);
        String rawKey = WarframeNameNormalizer.item(raw);
        if (index.aliasTargets().containsKey(rawKey))
            return List.copyOf(terms);
        if (terms.size() == 1)
            addWeaponVariants(terms, rawKey, index.aliasTargets());
        List<WarframeOfficialNameDTO> arcanes = arcaneShortNames(rawKey);
        if (!arcanes.isEmpty())
            Stream.concat(arcanes.stream(), relatedMods(rawKey)).forEach(row -> {
                addMarketTerm(terms, row.officialName(), WarframeItemMatchSource.FRAGMENT);
                addMarketTerm(terms, row.localizedName(), WarframeItemMatchSource.FRAGMENT);
            });
        String base = PRIME_SUFFIX.matcher(raw).replaceFirst("").strip();
        if (!base.equals(raw) && !base.isEmpty()) {
            Set<WarframeMarketSearchTermDTO> bases = new LinkedHashSet<>();
            WarframeItemNameDTO name = expandName(base, index.aliasTargets());
            addMarketNames(bases, name, index);
            if (!name.alias() && WarframeNameNormalizer.hasChinese(base)) {
                String key = WarframeNameNormalizer.item(base);
                index.aliasTargets().forEach((alias, targets) -> {
                    if (alias.startsWith(key) && !NORMALIZED_PRIME_SUFFIX.matcher(alias).find())
                        targets.stream().filter(target -> !WarframeNameNormalizer.item(target).endsWith("prime"))
                            .forEach(target -> addMarketTerm(bases, target, WarframeItemMatchSource.FRAGMENT));
                });
            }
            for (WarframeMarketSearchTermDTO term : bases) {
                addMarketTerm(terms, term.text() + " Prime", term.source());
                addMarketTerm(terms, "Primed " + term.text(), term.source());
            }
        }
        return List.copyOf(terms);
    }

    /** 拍卖限定实际武器目录；不做普通商品的套装推断和 MOD 前缀转换。 */
    @Override
    public List<String> auctionWeaponSearchTerms(String input) {
        SearchIndex index = searchIndex();
        Set<WarframeMarketSearchTermDTO> terms = new LinkedHashSet<>();
        WarframeItemNameDTO name = expandName(input.strip(), index.aliasTargets());
        addMarketNames(terms, name, index);
        String key = WarframeNameNormalizer.item(input);
        if (terms.size() == 1 && !index.aliasTargets().containsKey(key))
            addWeaponVariants(terms, key, index.aliasTargets());
        return terms.stream().map(WarframeMarketSearchTermDTO::text).distinct().toList();
    }

    /**
     * 变体词可以出现在武器别名前后。只按输入边界查别名，并要求正式武器名和父路径同时吻合。 不为“亡魂”“信条”等每个版本维护另一份对应表。
     */
    private void addWeaponVariants(Set<WarframeMarketSearchTermDTO> terms, String key,
        Map<String, List<String>> aliases) {
        if (aliases.isEmpty() || key.length() < 2)
            return;
        WarframeOfficialNameIndexDTO weapons = null;
        for (int split = 1; split < key.length(); split++) {
            String left = key.substring(0, split);
            String right = key.substring(split);
            if (!aliases.containsKey(left) && !aliases.containsKey(right))
                continue;
            if (weapons == null)
                weapons = warframeOfficialLookupService.nameIndex(WarframeOfficialDataDomain.WEAPON);
            addVerifiedVariants(terms, weapons, aliases.getOrDefault(left, List.of()), right);
            addVerifiedVariants(terms, weapons, aliases.getOrDefault(right, List.of()), left);
        }
    }

    /** 仅把已核对过的同族完整名称交给目标交易目录。 */
    private static void addVerifiedVariants(Set<WarframeMarketSearchTermDTO> terms,
        WarframeOfficialNameIndexDTO weapons, List<String> targets, String modifier) {
        for (String target : targets) {
            for (WarframeOfficialNameDTO base : weapons.publicNames(WarframeNameNormalizer.item(target))) {
                Stream.of(base.localizedName(), base.officialName()).filter(Objects::nonNull)
                    .map(WarframeNameNormalizer::item).flatMap(label -> Stream.of(modifier + label, label + modifier))
                    .flatMap(label -> weapons.publicNames(label).stream())
                    .filter(candidate -> base.bkey().equalsIgnoreCase(candidate.parentName())).forEach(candidate -> {
                        addMarketTerm(terms, candidate.officialName(), WarframeItemMatchSource.ALIAS);
                        addMarketTerm(terms, candidate.localizedName(), WarframeItemMatchSource.ALIAS);
                    });
            }
        }
    }

    /** 每个别名只展开一遍。双语名只来自对应公开身份，禁止将近似项扩展为高优先级搜索词。 */
    private static void addMarketNames(Set<WarframeMarketSearchTermDTO> terms, WarframeItemNameDTO name,
        SearchIndex index) {
        WarframeItemMatchSource source = name.alias() ? WarframeItemMatchSource.ALIAS : WarframeItemMatchSource.INPUT;
        name.candidates().forEach(candidate -> addMarketTerm(terms, candidate, source));
        publicRows(index, name).forEach(row -> {
            addMarketTerm(terms, row.officialName(), source);
            addMarketTerm(terms, row.localizedName(), source);
            addMarketTerm(terms, row.marketSlug(), source);
        });
    }

    /** 名称投影可能只有单语文本。 */
    private static void addMarketTerm(Set<WarframeMarketSearchTermDTO> terms, String text,
        WarframeItemMatchSource source) {
        if (CharSequenceUtil.isNotBlank(text))
            terms.add(new WarframeMarketSearchTermDTO(text.strip(), source));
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

        return resolveKeys(index, WarframeNameSimilarity.bestKeys(scores), WarframeItemMatchSource.TYPO);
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
        return resolveCandidates(keys.stream().map(index::item).filter(Objects::nonNull), source);
    }

    /** 同一业务身份的多个命中入口只展示一次，不以得分或遍历顺序裁决不同身份。 */
    private static WarframeItemResolutionDTO resolveCandidates(Stream<WarframeOfficialNameDTO> candidates,
        WarframeItemMatchSource source) {
        Stream<WarframeItemDTO> identities = candidates.distinct().map(WarframeItemResolverServiceImpl::toItem);
        List<WarframeItemDTO> matches =
            (source == WarframeItemMatchSource.SHORT_NAME ? identities : identities.sorted(itemComparator())).toList();
        if (matches.size() == 1)
            return WarframeItemResolutionDTO.resolved(matches.getFirst(), source);
        return matches.isEmpty() ? WarframeItemResolutionDTO.notFound()
            : WarframeItemResolutionDTO.ambiguous(matches, source);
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
