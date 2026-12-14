package com.nnm.bot.warframe.runtime.parser.riven;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityRecordDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenAttributeDTO;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static com.nnm.bot.warframe.runtime.constant.WarframeRivenAnalysisConstants.MAX_POSITIVE_STATS;
import static com.nnm.bot.warframe.runtime.parser.riven.WarframeRivenCardText.normalize;

/** 词条别名用于匹配，正式编码提供属性语义，正式词缀用于识别卡名。 */
record WarframeRivenAttributeIndex(Map<Pattern, List<AttributeMapping>> byAlias,
    Map<String, WarframeRivenAttributeDTO> byCode, Set<String> prefixes, Set<String> suffixes) {

    private static final String FIRE_RATE_LABEL = "射速";

    /** 每份词表只编译一次别名表达式，多个 OCR 候选共享。 */
    static WarframeRivenAttributeIndex build(List<WarframeRivenAttributeDTO> definitions,
        List<WarframeCommunityRecordDTO<WarframeCommunityRecordDTO.RivenAliasDTO>> aliases) {
        Map<String, List<AttributeMapping>> result = new LinkedHashMap<>();
        Map<String, WarframeRivenAttributeDTO> byCode = new LinkedHashMap<>();
        Set<String> prefixes = new LinkedHashSet<>();
        Set<String> suffixes = new LinkedHashSet<>();
        for (WarframeRivenAttributeDTO details : definitions) {
            if (!WarframeRivenAttributeText.cardAttribute(details)) {
                continue;
            }
            byCode.putIfAbsent(details.code(), details);
            if (CharSequenceUtil.isNotBlank(details.prefix()))
                prefixes.add(normalize(details.prefix()));
            if (CharSequenceUtil.isNotBlank(details.suffix()))
                suffixes.add(normalize(details.suffix()));
            addMapping(result, details.code(), details.code(), details.effect());
            addMapping(result, WarframeRivenAttributeText.unsignedEffectName(details.effect()), details.code(), details.effect());
            addMapping(result, details.effectEn(), details.code(), details.effect());
            // 卡面可能换行显示弓类倍率说明，射速本身仍是完整词条名。
            if (WarframeRivenAttributeText.SHARED_FIRE_RATE.equals(details.code())) {
                addMapping(result, FIRE_RATE_LABEL, details.code(), details.effect());
                details.parameters().stream().map(WarframeRivenAttributeText::percentCardLabel).distinct()
                    .forEach(label -> addMapping(result, label, details.code(), label));
            }
        }
        for (WarframeCommunityRecordDTO<WarframeCommunityRecordDTO.RivenAliasDTO> record : aliases) {
            WarframeCommunityRecordDTO.RivenAliasDTO details = record.details();
            List<String> codes = codes(details.attributeCode());
            if (CollUtil.isEmpty(codes) || !byCode.keySet().containsAll(codes)) {
                continue;
            }
            String display = codes.size() == 1 && byCode.containsKey(codes.getFirst())
                ? byCode.get(codes.getFirst()).effect() : details.aliasName();
            addMapping(result, details.aliasName(), details.attributeCode(), display);
        }
        Map<Pattern, List<AttributeMapping>> compiled = new LinkedHashMap<>();
        result.forEach((alias, mappings) -> compiled.put(aliasPattern(alias), List.copyOf(mappings)));
        return new WarframeRivenAttributeIndex(Collections.unmodifiableMap(compiled), Collections.unmodifiableMap(byCode),
            Set.copyOf(prefixes), Set.copyOf(suffixes));
    }

    /** 英文简称按单词匹配，允许 OCR 在别名词间省略空格。 */
    private static Pattern aliasPattern(String alias) {
        String start = asciiLetter(alias.charAt(0)) ? "(?<![a-z_])" : "";
        String end = asciiLetter(alias.charAt(alias.length() - 1)) ? "(?![a-z_])" : "";
        String expression =
            Arrays.stream(alias.split("\\s+")).map(Pattern::quote).collect(Collectors.joining("\\s*"));
        return Pattern.compile(start + expression + end);
    }

    /** 别名和 OCR 使用相同的全角、大小写及空白规范。 */
    private static void addMapping(Map<String, List<AttributeMapping>> result, String alias, String code,
        String displayName) {
        String normalized = normalize(alias);
        if (CharSequenceUtil.isBlank(normalized) || CharSequenceUtil.isBlank(code)) {
            return;
        }
        List<String> codes = codes(code);
        if (CollUtil.isEmpty(codes))
            return;
        AttributeMapping mapping = new AttributeMapping(codes, CharSequenceUtil.blankToDefault(displayName, alias));
        List<AttributeMapping> values = result.computeIfAbsent(normalized, ignored -> new ArrayList<>());
        if (values.stream().noneMatch(value -> sameCodeSet(value.codes(), mapping.codes()))) {
            values.add(mapping);
        }
    }

    /** 组合别名的编码顺序不影响语义，但保留首个来源顺序作为展示顺序。 */
    private static boolean sameCodeSet(List<String> left, List<String> right) {
        return left.size() == right.size() && left.stream().allMatch(right::contains)
            && right.stream().allMatch(left::contains);
    }

    /** 组合关系只来自已采纳编码列表，不从别名文字推断。 */
    private static List<String> codes(String value) {
        return Arrays.stream(CharSequenceUtil.nullToEmpty(value).split("[,+]")).map(CharSequenceUtil::trim)
            .filter(code -> CharSequenceUtil.isNotBlank(code)).toList();
    }

    /** ASCII 词边界避免 C / G / I 等简称命中普通英文单词。 */
    private static boolean asciiLetter(char value) {
        return value >= 'a' && value <= 'z';
    }

    /** 一个名称对应的明确属性编码列表，支持来源定义的组合别名。 */
    record AttributeMapping(List<String> codes, String displayName) {
    }

    /** 判断文本是否可由一个正面词条前缀和另一个词条的后缀连成。 */
    boolean isJoinedAffix(String text) {
        String affix = normalize(text);
        return prefixes.stream()
            .anyMatch(prefix -> affix.startsWith(prefix) && suffixes.contains(affix.substring(prefix.length())));
    }

    /** 三个正词条必须分别提供两个前缀和一个后缀才能生成该卡面的完整名称。 */
    boolean matchesPositiveAffix(String affix, Set<String> codes) {
        if (codes.size() != MAX_POSITIVE_STATS)
            return false;
        String[] parts = normalize(affix).replace(" ", "").split("[-‐‑–−]", 2);
        if (parts.length != 2 || !byCode.keySet().containsAll(codes))
            return false;
        List<WarframeRivenAttributeDTO> positives = codes.stream().map(byCode::get).toList();
        for (WarframeRivenAttributeDTO first : positives) {
            if (!parts[0].equals(normalize(first.prefix())))
                continue;
            List<WarframeRivenAttributeDTO> remaining = positives.stream().filter(row -> !row.equals(first)).toList();
            WarframeRivenAttributeDTO left = remaining.getFirst();
            WarframeRivenAttributeDTO right = remaining.getLast();
            if (parts[1].equals(normalize(left.prefix()) + normalize(right.suffix()))
                || parts[1].equals(normalize(right.prefix()) + normalize(left.suffix())))
                return true;
        }
        return false;
    }
}
