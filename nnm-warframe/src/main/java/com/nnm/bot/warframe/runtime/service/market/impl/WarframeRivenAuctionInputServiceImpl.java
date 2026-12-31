package com.nnm.bot.warframe.runtime.service.market.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.text.CharSequenceUtil;
import cn.hutool.core.util.BooleanUtil;
import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeCommunityCatalogService;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenAttributeDTO;
import com.nnm.bot.warframe.persistent.official.service.upgrades.WarframeRivenAttributeService;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.MarketErrorCode;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.WeaponNameMatch;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionWeaponDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeRivenAuctionParseDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeRivenAuctionParseDTO.AmbiguousWeaponDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeRivenAuctionParseDTO.InvalidDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeRivenAuctionParseDTO.ResolvedDTO;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketWeaponMatcher;
import com.nnm.bot.warframe.runtime.service.market.WarframeRivenAuctionInputService;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

import static com.nnm.bot.warframe.runtime.constant.WarframeRivenAnalysisConstants.MAX_NEGATIVE_STATS;
import static com.nnm.bot.warframe.runtime.constant.WarframeRivenAnalysisConstants.MAX_POSITIVE_STATS;

/** 在当前拍卖武器目录中确定武器名与词条的边界，并校验紫卡筛选条件。 */
@Service
public class WarframeRivenAuctionInputServiceImpl implements WarframeRivenAuctionInputService {
    private static final String NEGATIVE_PREFIX = "负";
    private static final Pattern NEGATIVE_BOUNDARY = Pattern.compile("(?=有负|(?<!有)负)");
    private static final Set<String> ANY_NEGATIVE_TOKENS = Set.of("负任意", "负面任意", "有负");
    private static final Set<String> RESERVED_ATTRIBUTE_CODES = Set.of("has", "none");

    /** 匹配传入拍卖目录中的武器。 */
    @Resource
    private WarframeMarketWeaponMatcher warframeMarketWeaponMatcher;
    /** 提供已审核的单词条和组合别名。 */
    @Resource
    private WarframeCommunityCatalogService warframeCommunityCatalogService;
    /** 提供可校验的词条编码和官方名称。 */
    @Resource
    private WarframeRivenAttributeService warframeRivenAttributeService;

    /**
     * 先尝试武器精确和片段匹配，再纠错并保留词条边界。确认唯一武器后才校验词条。
     *
     * @param tokens 由命令语法拆出的武器名和词段，页码已经解析
     * @param weapons 当前紫卡拍卖武器目录
     * @return 已确认的查询条件、并列武器候选或需要玩家修改的条件错误
     */
    @Override
    public WarframeRivenAuctionParseDTO parse(List<String> tokens, List<WarframeMarketAuctionWeaponDTO> weapons) {
        NameMatch initial = findName(tokens, List.of(0), weapons,
            List.of(WeaponNameMatch.RIVEN_EXACT, WeaponNameMatch.FRAGMENT), Set.of());
        if (initial != null && initial.candidates().size() > 1)
            return new AmbiguousWeaponDTO(initial.candidates(), initial.filters(tokens));

        List<WarframeRivenAttributeDTO> definitions = warframeRivenAttributeService.definitions();
        Map<String, Set<List<String>>> attributes =
            tokens.size() > 1 || initial == null ? attributeIndex(definitions) : Map.of();
        List<String> keywords =
            attributes.keySet().stream().sorted(Comparator.comparingInt(String::length).reversed()).toList();
        NameMatch match = initial;
        if (match == null) {
            List<Integer> starts = new ArrayList<>();
            starts.add(0);
            for (int index = 1; index < tokens.size(); index++) {
                if (parseAttributes(tokens.subList(0, index), attributes, keywords).error() == null)
                    starts.add(index);
            }
            match = findName(tokens, starts.subList(1, starts.size()), weapons,
                List.of(WeaponNameMatch.RIVEN_EXACT, WeaponNameMatch.FRAGMENT), attributes.keySet());
            if (match == null) {
                WarframeRivenAuctionParseDTO joined =
                    parseJoinedName(tokens, weapons, definitions, attributes, keywords);
                if (joined != null)
                    return joined;
                match = findName(tokens, starts, weapons, List.of(WeaponNameMatch.RIVEN_TYPO), attributes.keySet());
            }
        }
        if (match == null)
            return new InvalidDTO(MarketErrorCode.RIVEN_AUCTION_WEAPON_NOT_FOUND, null);
        List<String> filters = match.filters(tokens);
        if (match.candidates().size() > 1)
            return new AmbiguousWeaponDTO(match.candidates(), filters);
        AttributeFilters parsed = parseAttributes(filters, attributes, keywords);
        return parsed.error() != null ? parsed.error() : new ResolvedDTO(match.candidates().getFirst(),
            parsed.positive(), parsed.negative(), parsed.requireNegative(), definitions);
    }

    /** 武器和筛选词连成首个词段时，从最长名称起验证武器身份和剩余的完整词条。 */
    private WarframeRivenAuctionParseDTO parseJoinedName(List<String> tokens,
        List<WarframeMarketAuctionWeaponDTO> weapons, List<WarframeRivenAttributeDTO> definitions,
        Map<String, Set<List<String>>> attributes, List<String> keywords) {
        String first = tokens.getFirst();
        if (first.length() < 2)
            return null;
        List<String> filters = new ArrayList<>(tokens);
        for (int boundary = first.offsetByCodePoints(first.length(), -1); boundary > 0;
            boundary = first.offsetByCodePoints(boundary, -1)) {
            String suffix = first.substring(boundary);
            String attributeStart = WarframeNameNormalizer.item(suffix);
            if (!startsNegativeFilter(attributeStart) && keywords.stream().noneMatch(attributeStart::startsWith))
                continue;
            filters.set(0, suffix);
            AttributeFilters parsed = parseAttributes(filters, attributes, keywords);
            if (parsed.error() != null)
                continue;
            // 只有后缀能完整解析为筛选项时才对前缀纠错，防止把属性吞进武器名。
            String weaponName = first.substring(0, boundary);
            List<WarframeMarketAuctionWeaponDTO> candidates =
                warframeMarketWeaponMatcher.match(weaponName, weapons, WeaponNameMatch.RIVEN_EXACT);
            if (candidates.isEmpty() && weaponName.length() >= 2 && WarframeNameNormalizer.hasChinese(weaponName))
                candidates = warframeMarketWeaponMatcher.match(weaponName, weapons, WeaponNameMatch.RIVEN_TYPO);
            if (candidates.size() == 1) {
                return new ResolvedDTO(candidates.getFirst(), parsed.positive(), parsed.negative(),
                    parsed.requireNegative(), definitions);
            }
            if (candidates.size() > 1)
                return new AmbiguousWeaponDTO(candidates, filters);
        }
        return null;
    }

    /** 在允许的词段边界内尝试武器匹配，沿用最长名称和原有候选顺序。 */
    private NameMatch findName(List<String> tokens, List<Integer> starts, List<WarframeMarketAuctionWeaponDTO> weapons,
        List<WeaponNameMatch> matchModes, Set<String> attributes) {
        for (WeaponNameMatch mode : matchModes) {
            for (int start : starts) {
                String[] remaining = tokens.subList(start, tokens.size()).toArray(String[]::new);
                int boundary = mode == WeaponNameMatch.RIVEN_TYPO && remaining.length > 1
                    ? fuzzyNameEnd(remaining, remaining.length, attributes) : remaining.length;
                for (; boundary > 0; boundary--) {
                    List<WarframeMarketAuctionWeaponDTO> candidates = warframeMarketWeaponMatcher
                        .match(String.join(" ", Arrays.copyOf(remaining, boundary)), weapons, mode);
                    if (!candidates.isEmpty())
                        return new NameMatch(start, start + boundary, candidates);
                }
            }
        }
        return null;
    }

    /** 武器对应的词段位置和已排序的候选。 */
    private record NameMatch(int start, int end, List<WarframeMarketAuctionWeaponDTO> candidates) {
        /** 词条可以放在武器前后，选定候选时只替换命中的武器词段。 */
        private List<String> filters(List<String> tokens) {
            List<String> filters = new ArrayList<>(tokens.subList(0, start));
            filters.addAll(tokens.subList(end, tokens.size()));
            return filters;
        }
    }

    /** 按同一套词条语法识别武器前后的词段，保留复合词、负面修饰及歧义校验。 */
    private static AttributeFilters parseAttributes(List<String> tokens, Map<String, Set<List<String>>> attributes,
        List<String> keywords) {
        // 连写条件中的「负」和「有负」都开启新的词段，按词段确定筛选作用域。
        String[] parts = tokens.stream().flatMap(NEGATIVE_BOUNDARY::splitAsStream).toArray(String[]::new);
        int end = parts.length;
        List<String> positive = new ArrayList<>();
        List<String> negative = new ArrayList<>();
        boolean requireNegative = false;
        for (int index = 0; index < end; index++) {
            String token = parts[index];
            if (ANY_NEGATIVE_TOKENS.contains(token)) {
                requireNegative = true;
                continue;
            }
            boolean isNegative = token.startsWith(NEGATIVE_PREFIX);
            String remaining = WarframeNameNormalizer.item(token.replaceFirst("^负面?", ""));
            if (CharSequenceUtil.isEmpty(remaining)) {
                if (!isNegative || index + 1 >= end || startsNegativeFilter(parts[index + 1])) {
                    return AttributeFilters.invalid(MarketErrorCode.RIVEN_NEGATIVE_ATTRIBUTE_EMPTY, null);
                }
                remaining = WarframeNameNormalizer.item(parts[++index]);
                if (CharSequenceUtil.isEmpty(remaining))
                    return AttributeFilters.invalid(MarketErrorCode.RIVEN_NEGATIVE_ATTRIBUTE_EMPTY, null);
            }
            while (CharSequenceUtil.isNotEmpty(remaining)) {
                // 完整名称可跨空格，但不能吞掉下一个负面标记；同一记录内的多编码仍表示组合。
                StringBuilder lookahead = new StringBuilder(remaining);
                for (int next = index + 1; next < end && !startsNegativeFilter(parts[next]); next++) {
                    lookahead.append(WarframeNameNormalizer.item(parts[next]));
                }
                String rest = lookahead.toString();
                String keyword = keywords.stream().filter(rest::startsWith).findFirst().orElse(null);
                if (keyword == null) {
                    return AttributeFilters.invalid(MarketErrorCode.RIVEN_AUCTION_ATTRIBUTE_UNKNOWN, token);
                }
                Set<List<String>> mappings = attributes.get(keyword);
                if (mappings.size() > 1) {
                    return AttributeFilters.invalid(MarketErrorCode.RIVEN_AUCTION_ATTRIBUTE_AMBIGUOUS, token);
                }
                (isNegative ? negative : positive).addAll(mappings.iterator().next());
                int consumed = keyword.length();
                while (consumed > remaining.length()) {
                    consumed -= remaining.length();
                    remaining = WarframeNameNormalizer.item(parts[++index]);
                }
                // 负面作用域延续到当前词段末尾；跨词名称解析完后，下个独立词段重新判定正负。
                remaining = remaining.substring(consumed);
            }
        }
        if (new LinkedHashSet<>(positive).size() != positive.size() || positive.size() > MAX_POSITIVE_STATS
            || negative.size() > MAX_NEGATIVE_STATS || positive.stream().anyMatch(negative::contains)) {
            return AttributeFilters.invalid(MarketErrorCode.RIVEN_AUCTION_ATTRIBUTES_INVALID, null);
        }
        return new AttributeFilters(positive, negative, requireNegative, null);
    }

    /** 判断词段是否开启一个指定负面词条或任意负面筛选。 */
    private static boolean startsNegativeFilter(String token) {
        return token.startsWith(NEGATIVE_PREFIX) || ANY_NEGATIVE_TOKENS.contains(token);
    }

    /** 已识别的词条条件，或者阻止查询的解析错误。 */
    private record AttributeFilters(List<String> positive, List<String> negative, boolean requireNegative,
        InvalidDTO error) {
        /** 将无法解析的词段保留在错误结果中。 */
        private static AttributeFilters invalid(MarketErrorCode code, String token) {
            return new AttributeFilters(List.of(), List.of(), false, new InvalidDTO(code, token));
        }
    }

    /** 仅在纠错阶段从武器候选前缀排除已识别词条，词条仍由原解析流程校验。 */
    private static int fuzzyNameEnd(String[] parts, int end, Set<String> attributes) {
        int boundary = end;
        for (int index = 1; index < end; index++) {
            if (startsNegativeFilter(parts[index])) {
                boundary = index;
                break;
            }
        }
        String trailingName = "";
        for (int index = boundary - 1; index > 0; index--) {
            trailingName = WarframeNameNormalizer.item(parts[index]) + trailingName;
            if (attributes.contains(trailingName)) {
                boundary = index;
                trailingName = "";
            }
        }
        return boundary;
    }

    /**
     * 属性编码、完整名称和管理员维护的黑话共用索引，并保留同名冲突。
     *
     * @param definitions 本次命令与展示阶段共用的属性定义快照。
     * @return 可识别的词条及每个词条的候选编码组合。
     */
    private Map<String, Set<List<String>>> attributeIndex(List<WarframeRivenAttributeDTO> definitions) {
        Map<String, Set<List<String>>> index = new LinkedHashMap<>();
        Set<String> validCodes = new LinkedHashSet<>();
        definitions.forEach(record -> {
            String code = record.code();
            if (BooleanUtil.isTrue(record.searchOnly()) || CharSequenceUtil.isBlank(code)
                || RESERVED_ATTRIBUTE_CODES.contains(code))
                return;
            validCodes.add(code);
            addAttribute(index, code, code);
            addAttribute(index, record.effect(), code);
        });
        warframeCommunityCatalogService.rivenAliases().forEach(record -> {
            String code = record.details().attributeCode();
            List<String> codes = attributeCodes(code);
            // 组合必须整条有效，不能将错误编码滤除后变成另一种查询条件。
            if (CollUtil.isEmpty(codes) || !validCodes.containsAll(codes))
                return;
            addAttribute(index, record.details().aliasName(), record.details().attributeCode());
        });
        return index;
    }

    /**
     * 同名不同编码保留为歧义；组合顺序不影响条件语义。
     *
     * @param index 本次解析或查找使用的业务索引；按已经确认的业务身份组织。
     * @param name 当前业务对象的名称。
     * @param code 当前数据集或业务对象的稳定代码。
     */
    private static void addAttribute(Map<String, Set<List<String>>> index, String name, String code) {
        if (CharSequenceUtil.isNotBlank(name) && CharSequenceUtil.isNotBlank(code)) {
            List<String> codes = attributeCodes(code);
            String keyword = WarframeNameNormalizer.item(name);
            if (CollUtil.isNotEmpty(codes) && CharSequenceUtil.isNotEmpty(keyword)) {
                index.computeIfAbsent(keyword, ignored -> new LinkedHashSet<>()).add(codes);
            }
        }
    }

    /**
     * 只接受来源明确提供的逗号分隔编码，不从别名文本推测组合。
     *
     * @param code 当前数据集或业务对象的稳定代码。
     * @return 按当前条件筛选或转换后的数据集合。
     */
    private static List<String> attributeCodes(String code) {
        return code == null ? List.of() : Arrays.stream(code.split("[,+]")).map(CharSequenceUtil::trim)
            .filter(value -> CharSequenceUtil.isNotEmpty(value)).sorted().toList();
    }
}
