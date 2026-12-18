package com.nnm.bot.warframe.runtime.parser.riven;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.text.CharSequenceUtil;
import cn.hutool.core.util.BooleanUtil;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenAttributeDTO;
import com.nnm.bot.warframe.runtime.parser.riven.WarframeRivenAttributeIndex.AttributeMapping;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenCardDTO.AttributeDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenCardDTO.LineDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenCardDTO.TitleDTO;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.nnm.bot.warframe.runtime.parser.riven.WarframeRivenCardText.normalize;
import static com.nnm.bot.warframe.runtime.parser.riven.WarframeRivenCardText.stripMetadata;

/** 只处理卡面行内词条、数值、装饰和正负语义。 */
final class WarframeRivenAttributeParser {
    /** OCR 可在符号后插入水平空白；符号、数值及单位仍是同一行内的证据。 */
    private static final Pattern NUMBER_PATTERN =
        Pattern.compile("(?i)([x\u00d7]\\s*)?((?:[+-]\\h*)?\\d+(?:[.,]\\d+)?)\\s*"
            + "(%|seconds?\\b|secs?\\b|s\\b|秒|meters?\\b|m\\b|米|[x\u00d7])?");
    private static final Pattern ATTRIBUTE_GAP = Pattern.compile("[\\s:=()\\[\\]]*");
    /** 词条名称确定身份；仅在词条和值之间接受游戏图标标签及 OCR 图形符号。 */
    private static final Pattern CARD_DECORATION = Pattern.compile(
        "<dt_(?:impact|puncture|slash|fire|freeze|electricity|poison|explosion|corrosive|gas|magnetic|radiation|viral)_color>"
            + "|[\\p{So}*\uFE0E\uFE0F\u200D]");
    /** 数值后紧跟对应伤害全称时，移除冲击、爆炸和磁力图标被识别成的字形。 */
    private static final Pattern OCR_DAMAGE_ICON =
        Pattern.compile("(?<=%)\\h*(?:米\\h*(?=爆炸伤害)|[入人]\\h*(?=冲击伤害)|(?:°\\h*)?c\\h*:?\\h*(?=磁力伤害))");
    private static final Pattern HAN_CONTINUATION = Pattern.compile("[\\p{IsHan}]+");
    private static final Pattern CARD_VALUE_SIGN = Pattern.compile("([+-])\\s*(?:[0-9.,]+\\s*%)?\\s*$");
    private static final Pattern UNBOUND_ATTRIBUTE = Pattern.compile("(?i)[+-]\\s*\\d+(?:[.,]\\d+)?\\s*(?:%|秒|米)");
    /** 语义负面标签与属性数学符号分开处理。 */
    private static final Pattern NEGATIVE_LABEL_PATTERN = Pattern.compile("(?i)(?:negative|负面?)");
    /** 仅紧邻当前词条的标签能表达负面，不能沿用前一个词条的负号。 */
    private static final Pattern NEGATIVE_PREFIX_PATTERN =
        Pattern.compile("(?i)(?:negative|负面?)\\s*(?:(?:[+-]\\h*)?\\d+(?:[.,]\\d+)?\\s*%?)?\\s*$");

    /** 仅在单次解析中产生行内状态。 */
    private WarframeRivenAttributeParser() {}

    /** 数值开头的行不能作为卡名。 */
    static boolean startsWithValue(String line) {
        return NUMBER_PATTERN.matcher(line).lookingAt();
    }

    /** 提取第一条属性之前的名称，纯数值词条行返回 null。 */
    static String weaponPrefix(String text, WarframeRivenAttributeIndex attributes) {
        List<Occurrence> matches = occurrences(text.toLowerCase(Locale.ROOT), attributes);
        if (CollUtil.isNotEmpty(matches)) {
            int end = matches.getFirst().start();
            ValueToken firstValue = bindValues(text, matches).getFirst();
            if (firstValue != null && firstValue.end() <= end) {
                end = firstValue.start();
            }
            String prefix = text.substring(0, end);
            Matcher negative = NEGATIVE_PREFIX_PATTERN.matcher(prefix);
            if (negative.find()) {
                prefix = prefix.substring(0, negative.start());
            }
            String namePart = CharSequenceUtil.trim(prefix.replaceFirst("[+-]\\s*$", ""));
            // 有数值且只剩词条的行无需查武器；无数值的名称行仍保留原文供精确匹配。
            if (firstValue != null && CharSequenceUtil.isBlank(namePart))
                return null;
            return namePart;
        }
        return "";
    }

    /** 已识别的卡名和词缀单独保留，其余行独立解析词条及数值。 */
    static ParsedAttributes parseAttributes(List<String> lines, List<TitleDTO> titles, WarframeRivenAttributeIndex index) {
        List<AttributeDTO> result = new ArrayList<>();
        List<LineDTO> evidence = new ArrayList<>();
        boolean ambiguous = false;
        for (int lineIndex = 0; lineIndex < lines.size(); lineIndex++) {
            int position = lineIndex;
            if (titles.stream().anyMatch(title -> title.covers(position)))
                continue;
            String line = lines.get(lineIndex);
            // 仅在已知词条横跨换行且完整覆盖续行时合并。标题、独立数值和段位仍各自解析。
            if (position + 1 < lines.size() && UNBOUND_ATTRIBUTE.matcher(normalize(line)).find()
                && titles.stream().noneMatch(title -> title.covers(position + 1))) {
                String continuation = lines.get(position + 1).strip();
                if (HAN_CONTINUATION.matcher(continuation).matches()) {
                    String joined = normalize(line) + continuation;
                    int split = joined.length() - continuation.length();
                    if (occurrences(joined, index).stream().anyMatch(match -> match.mapping() != null
                        && match.start() < split && match.end() == joined.length())) {
                        line = line.stripTrailing() + continuation;
                        lineIndex++;
                    }
                }
            }
            ambiguous |= parseAttributeLine(line, index, result, evidence);
        }
        return new ParsedAttributes(List.copyOf(result), List.copyOf(evidence), ambiguous);
    }

    /** 保留可识别词条及行证据，遇到未识别数值、冲突别名或不明确的正负方向时返回真。 */
    private static boolean parseAttributeLine(String line, WarframeRivenAttributeIndex index, List<AttributeDTO> result,
        List<LineDTO> evidence) {
        String text = OCR_DAMAGE_ICON.matcher(stripMetadata(normalize(line))).replaceAll(" ");
        List<Occurrence> occurrences = occurrences(text, index);
        if (occurrences.isEmpty() && UNBOUND_ATTRIBUTE.matcher(text).find()) {
            evidence.add(new LineDTO(line, "ATTRIBUTE_UNRECOGNIZED", List.of(), "UNKNOWN"));
            return true;
        }
        List<ValueToken> values = bindValues(text, occurrences);
        List<String> codes = new ArrayList<>();
        boolean partial = false;
        boolean ambiguous = false;
        for (int position = 0; position < occurrences.size(); position++) {
            Occurrence occurrence = occurrences.get(position);
            AttributeMapping mapping = occurrence.mapping();
            ValueToken token = values.get(position);
            if (mapping == null) {
                ambiguous = true;
                continue;
            }
            Double value = token == null ? null : token.value();
            int previousEnd = position == 0 ? 0 : occurrences.get(position - 1).end();
            String prefix = CARD_DECORATION.matcher(text.substring(previousEnd, occurrence.start())).replaceAll("");
            if (token == null && !NEGATIVE_PREFIX_PATTERN.matcher(prefix).find()
                && !CARD_VALUE_SIGN.matcher(prefix).find()
                && mapping.codes().stream().map(index.byCode()::get)
                    .anyMatch(definition -> definition == null || !BooleanUtil.isTrue(definition.negativeOnly()))) {
                ambiguous = true;
            }
            result.add(new AttributeDTO(String.join(",", mapping.codes()), mapping.displayName(),
                value, isNegative(mapping, index, prefix, token), mapping.codes().size() > 1, line,
                value == null ? "UNKNOWN" : "OCR_ONLY", token == null ? "unknown" : token.unit()));
            codes.addAll(mapping.codes());
            partial |= value == null;
        }
        if (CollUtil.isNotEmpty(codes) || ambiguous) {
            evidence
                .add(new LineDTO(line, ambiguous ? "ATTRIBUTE_AMBIGUOUS" : "ATTRIBUTE",
                    List.copyOf(codes), ambiguous ? "AMBIGUOUS" : partial ? "PARTIAL" : "OCR_ONLY"));
        }
        return ambiguous;
    }

    /** 长别名优先。歧义长别名也占用原文范围，防止短别名或数值跨越歧义证据。 */
    private static List<Occurrence> occurrences(String text, WarframeRivenAttributeIndex index) {
        List<Occurrence> matches = new ArrayList<>();
        index.byAlias().forEach((pattern, mappings) -> {
            Matcher matcher = pattern.matcher(text);
            while (matcher.find()) {
                matches.add(
                    new Occurrence(matcher.start(), matcher.end(), mappings.size() == 1 ? mappings.getFirst() : null));
            }
        });
        matches
            .sort(Comparator.comparingInt(Occurrence::start).thenComparingInt(value -> -(value.end() - value.start())));
        List<Occurrence> accepted = new ArrayList<>();
        int consumedEnd = -1;
        for (Occurrence match : matches) {
            if (match.start() >= consumedEnd) {
                accepted.add(match);
                consumedEnd = match.end();
            }
        }
        return accepted;
    }

    /** 一个数值只绑定一个词条。前后缀方向冲突或多值竞争时保留未知。 */
    private static List<ValueToken> bindValues(String text, List<Occurrence> occurrences) {
        List<ValueToken> tokens = new ArrayList<>();
        Matcher matcher = NUMBER_PATTERN.matcher(text);
        while (matcher.find()) {
            double value = Double.parseDouble(matcher.group(2).replaceAll("\\h", "").replace(',', '.'));
            String suffix = normalize(matcher.group(3));
            String unit = matcher.group(1) != null || Set.of("x", "\u00d7").contains(suffix) ? "multiplier"
                : "%".equals(suffix) ? "percent"
                    : CharSequenceUtil.isBlank(suffix) || suffix.startsWith("m") || "米".equals(suffix) ? "scalar"
                        : "seconds";
            tokens.add(new ValueToken(matcher.start(), matcher.end(), value, unit));
        }
        ValueToken[] assigned = new ValueToken[occurrences.size()];
        int[] counts = new int[occurrences.size()];
        boolean prefixStyle = tokens.stream()
            .anyMatch(token -> CollUtil.isNotEmpty(occurrences) && token.end() <= occurrences.getFirst().start()
                && bridge(text.substring(token.end(), occurrences.getFirst().start())));
        boolean suffixStyle = tokens.stream()
            .anyMatch(token -> CollUtil.isNotEmpty(occurrences) && token.start() >= occurrences.getLast().end()
                && bridge(text.substring(occurrences.getLast().end(), token.start())));
        for (ValueToken token : tokens) {
            int before = -1;
            int after = -1;
            for (int position = 0; position < occurrences.size(); position++) {
                Occurrence occurrence = occurrences.get(position);
                if (occurrence.end() <= token.start() && bridge(text.substring(occurrence.end(), token.start()))) {
                    before = position;
                }
                if (after < 0 && occurrence.start() >= token.end()
                    && bridge(text.substring(token.end(), occurrence.start()))) {
                    after = position;
                }
            }
            int target = before < 0 ? after
                : after < 0 ? before : prefixStyle != suffixStyle ? (prefixStyle ? after : before) : -1;
            if (target >= 0) {
                assigned[target] = token;
                counts[target]++;
            }
        }
        List<ValueToken> values = new ArrayList<>();
        for (int position = 0; position < assigned.length; position++) {
            values.add(counts[position] == 1 ? assigned[position] : null);
        }
        return values;
    }

    /** 词条与数值之间只接受标签和简单分隔，不能跨过其他词条或正文。 */
    private static boolean bridge(String value) {
        String gap = NEGATIVE_LABEL_PATTERN.matcher(value).replaceAll("");
        return ATTRIBUTE_GAP.matcher(CARD_DECORATION.matcher(gap).replaceAll("")).matches();
    }

    /** 正负效果按定义解释。减少后坐力的数学负数可以是正面属性。 */
    private static boolean isNegative(AttributeMapping mapping, WarframeRivenAttributeIndex index, String prefix, ValueToken token) {
        List<WarframeRivenAttributeDTO> definitions =
            mapping.codes().stream().map(index.byCode()::get).filter(Objects::nonNull).toList();
        boolean allDefined = definitions.size() == mapping.codes().size();
        if (allDefined && definitions.stream().allMatch(definition -> BooleanUtil.isTrue(definition.negativeOnly()))) {
            return true;
        }
        if (NEGATIVE_PREFIX_PATTERN.matcher(prefix).find()) {
            return true;
        }
        boolean reversed = allDefined
            && definitions.stream().allMatch(definition -> BooleanUtil.isTrue(definition.positiveIsNegative()));
        if (token != null) {
            double baseline = "multiplier".equals(token.unit()) ? 1 : 0;
            if (token.value() != baseline)
                return (token.value() < baseline) != reversed;
        }
        Matcher observedSign = CARD_VALUE_SIGN.matcher(prefix);
        if (observedSign.find()) {
            return "-".equals(observedSign.group(1)) != reversed;
        }
        return false;
    }

    /** 属性列表及行证据，不包含持久化实体。 */
    record ParsedAttributes(List<AttributeDTO> attributes, List<LineDTO> lines, boolean ambiguous) {
    }

    /** 行内半开字符范围，用于排除重叠和数值串位。 */
    private record Occurrence(int start, int end, AttributeMapping mapping) {
    }

    /** OCR 数值证据及其位置，未经过合法范围评级。 */
    private record ValueToken(int start, int end, double value, String unit) {
    }
}
