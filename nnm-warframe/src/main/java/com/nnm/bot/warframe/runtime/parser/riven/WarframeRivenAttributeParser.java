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
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.nnm.bot.warframe.runtime.constant.WarframeRivenAnalysisConstants.MAX_RANK;
import static com.nnm.bot.warframe.runtime.parser.riven.WarframeRivenCardText.normalize;
import static com.nnm.bot.warframe.runtime.parser.riven.WarframeRivenCardText.stripMetadata;

/** 只处理卡面行内词条、数值、装饰和正负语义。 */
final class WarframeRivenAttributeParser {
    /** OCR 可在符号后插入水平空白；符号、数值及单位仍是同一行内的证据。 */
    private static final Pattern NUMBER_PATTERN =
        Pattern.compile("(?i)([x\u00d7]\\s*)?((?:[+-]\\h*)?\\d+(?:[.,]\\d+)?)\\s*"
            + "(%|seconds?\\b|secs?\\b|s\\b|秒|meters?\\b|m\\b|米|[x\u00d7](?!\\h*\\d))?");
    /** 升级预览中同方向、同为百分比的左右两值，保留箭头右侧的目标值。 */
    private static final Pattern UPGRADE_PREVIEW =
        Pattern.compile("^([+-])\\h*\\d+(?:[.,]\\d+)?\\h*%\\h*(?:▶|►|→|》|>)\\h*(?=\\1\\h*\\d+(?:[.,]\\d+)?\\h*%)");
    private static final Pattern ALIAS_SEPARATOR = Pattern.compile("\\h*/\\h*");
    private static final Pattern ATTRIBUTE_GAP = Pattern.compile("[\\s:=()\\[\\]]*");
    /** 词条名称确定身份；仅在词条和值之间接受游戏图标标签及 OCR 图形符号。 */
    private static final Pattern CARD_DECORATION = Pattern.compile(
        "<dt_(?:impact|puncture|slash|fire|freeze|electricity|poison|explosion|corrosive|gas|magnetic|radiation|viral)_color>"
            + "|[\\p{So}*\uFE0E\uFE0F\u200D]");
    /** 纯文字入口没有截图位置证据，仅识别可确证的转写形式。截图按独立数值、名称和图标位判定。 */
    private static final Pattern OCR_DAMAGE_ICON =
        Pattern.compile("(?<=%)\\h*(?:米\\h*(?=爆炸伤害)|[入人]\\h*(?=冲击伤害)|(?:°\\h*)?c\\h*:?\\h*(?=磁力伤害))");
    /** 只限制不可信的文字跨度，图形符号不需要逐个登记。 */
    private static final int MAX_PHOTO_GAP = 12;
    /** 裸数字可能来自锁图标，但不能把另一串数量或小数也当成装饰。 */
    private static final Pattern OTHER_NUMBER = Pattern.compile("\\d(?:\\h*\\d|[.,]\\d)");
    private static final Pattern DAMAGE_SLOT = Pattern.compile("(?i)<dt_[a-z_]+_color>");
    private static final Pattern NAME_CONTINUATION = Pattern.compile("[\\p{L}\\h]+");
    private static final String MULTIPLIER = "(?:[x×]\\h*\\d+(?:[.,]\\d+)?|\\d+(?:[.,]\\d+)?\\h*[x×](?!\\h*\\d))";
    private static final Pattern MULTIPLIER_ONLY = Pattern.compile(MULTIPLIER);
    /** 仅接受带条件的完整括注，不能用括号或乘号本身判定说明，以免吞掉阵营伤害。 */
    private static final Pattern CONDITIONAL_MULTIPLIER = Pattern.compile("\\(\\h*(?:[\\p{L}\\h]+时\\h*" + MULTIPLIER
        + "|" + MULTIPLIER + "\\h*(?:on|for|when|during|with)\\h+[a-z ]+)\\h*\\)$");
    /** 最多拼回两段短续行，未闭合的图标误识别不能跨越整张卡。 */
    private static final int MAX_NOTE_CONTINUATIONS = 2;
    private static final Pattern CARD_VALUE_SIGN = Pattern.compile("([+-])\\s*(?:[0-9.,]+\\s*%)?\\s*$");
    /** 续行和未解析检测同时覆盖阵营倍率。锁图标被读作数字时，后接数字的乘号属于下一个倍率。 */
    private static final Pattern UNBOUND_ATTRIBUTE =
        Pattern.compile("(?i)(?:[+-]\\h*\\d+(?:[.,]\\d+)?\\h*(?:%|秒|米)|" + MULTIPLIER + ")");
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

    /** 同行分框和整行共用候选判定。两框必须各承担一种信息，不能从另一栏补第二组属性。 */
    static boolean isSplitPhotoStat(String left, String right, WarframeRivenAttributeIndex index) {
        String first = normalize(left);
        String joined = first + " " + normalize(right);
        List<Occurrence> names = photoNames(joined, index);
        if (names.size() != 1 || names.getFirst().mapping() == null)
            return false;
        Occurrence name = names.getFirst();
        ValueToken value = photoValue(joined, name, index);
        return value != null && value.explicit() && (value.end() <= first.length() + 1 && name.start() > first.length()
            || name.end() <= first.length() && value.start() > first.length());
    }

    /** 仅将有正负号或单位的数字作为定位依据，避免把容量、玩家编号和洗练次数当作属性行。 */
    static boolean containsStatValue(String line) {
        Matcher number = NUMBER_PATTERN.matcher(normalize(line));
        while (number.find()) {
            String value = number.group(2);
            if (number.group(1) != null || number.group(3) != null || value.startsWith("+") || value.startsWith("-"))
                return true;
        }
        return false;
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
    static ParsedAttributes parseAttributes(List<String> lines, List<TitleDTO> titles,
        WarframeRivenAttributeIndex index, boolean photo) {
        List<AttributeDTO> result = new ArrayList<>();
        List<LineDTO> evidence = new ArrayList<>();
        boolean ambiguous = false;
        for (int lineIndex = 0; lineIndex < lines.size(); lineIndex++) {
            int position = lineIndex;
            if (titles.stream().anyMatch(title -> title.covers(position)))
                continue;
            String line = lines.get(lineIndex);
            String text = normalize(line);
            if (position + 1 < lines.size() && titles.stream().noneMatch(title -> title.covers(position + 1))
                && continuesAttributeName(text, normalize(lines.get(position + 1)), index)) {
                line += lines.get(++lineIndex);
                text = normalize(line);
            }
            // 括注保留在证据中，但不参与数值竞争，也不把折行的乘号当作新的独立词条。
            ConditionalNote note = findConditionalNote(lines, lineIndex, text, titles, index);
            if (note != null) {
                lineIndex = note.endLine();
                line = String.join(" ", lines.subList(position, lineIndex + 1));
                text = note.attributeText();
            }
            ambiguous |= parseAttributeLine(line, text, index, photo, result, evidence);
        }
        return new ParsedAttributes(List.copyOf(result), List.copyOf(evidence), ambiguous);
    }

    /** 名称必须跨行且完整覆盖续行。独占一行的显式倍率也可接完整词条，裸数字不能跨行绑定。 */
    private static boolean continuesAttributeName(String text, String next, WarframeRivenAttributeIndex index) {
        if (!NAME_CONTINUATION.matcher(next).matches() || !UNBOUND_ATTRIBUTE.matcher(text).find())
            return false;
        String joined = text + next;
        List<Occurrence> matches = occurrences(joined, index);
        if (matches.isEmpty())
            return false;
        Occurrence last = matches.getLast();
        if (last.mapping() == null || last.end() != joined.length())
            return false;
        if (last.start() < text.length())
            return true;
        if (last.start() != text.length() || !MULTIPLIER_ONLY.matcher(text).matches()
            || last.mapping().codes().size() != 1)
            return false;
        WarframeRivenAttributeDTO definition = index.byCode().get(last.mapping().codes().getFirst());
        return "multiply".equals(definition.units()) || "multiplier".equals(definition.units());
    }

    /** 只有括注前已有能独立绑定数值的词条才接续说明。缺括号、跨标题或另有数值时按原行解析。 */
    private static ConditionalNote findConditionalNote(List<String> lines, int position, String text,
        List<TitleDTO> titles, WarframeRivenAttributeIndex index) {
        if (!text.contains("(")
            && (position + 1 >= lines.size() || !normalize(lines.get(position + 1)).startsWith("(")))
            return null;
        String candidate = text;
        int limit = Math.min(position + MAX_NOTE_CONTINUATIONS, lines.size() - 1);
        for (int end = position; end <= limit; end++) {
            if (end > position) {
                int continuation = end;
                if (titles.stream().anyMatch(title -> title.covers(continuation)))
                    break;
                candidate += " " + normalize(lines.get(end));
            }
            if (!candidate.contains(")"))
                continue;
            Matcher note = CONDITIONAL_MULTIPLIER.matcher(candidate);
            if (!note.find())
                break;
            String prefix = candidate.substring(0, note.start()).stripTrailing();
            if (prefix.length() > text.length())
                break;
            List<Occurrence> matches = occurrences(prefix, index);
            if (!matches.isEmpty() && matches.getLast().mapping() != null
                && bindValues(prefix, matches).getLast() != null)
                return new ConditionalNote(prefix, end);
            break;
        }
        return null;
    }

    /** 括注前的有效文本和括注所占的最后一行，原始行另存供复核。 */
    private record ConditionalNote(String attributeText, int endLine) {
    }

    /** 保留可识别词条及行证据，遇到未识别数值、冲突别名或不明确的正负方向时返回真。 */
    private static boolean parseAttributeLine(String line, String text, WarframeRivenAttributeIndex index,
        boolean photo, List<AttributeDTO> result, List<LineDTO> evidence) {
        text = stripMetadata(text);
        if (!photo)
            text = OCR_DAMAGE_ICON.matcher(text).replaceAll(" ");
        text = UPGRADE_PREVIEW.matcher(text).replaceFirst("");
        List<Occurrence> occurrences = photo ? photoNames(text, index) : occurrences(text, index);
        if (occurrences.isEmpty() && UNBOUND_ATTRIBUTE.matcher(text).find()) {
            evidence.add(new LineDTO(line, "ATTRIBUTE_UNRECOGNIZED", List.of(), "UNKNOWN"));
            return true;
        }
        // 单行照片独立提取业务证据。多词条行须保留方向判定，避免同一数值重复分配。
        List<ValueToken> values = photo && occurrences.size() == 1
            ? Collections.singletonList(photoValue(text, occurrences.getFirst(), index))
            : bindValues(text, occurrences);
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
                && !CARD_VALUE_SIGN.matcher(prefix).find() && mapping.codes().stream().map(index.byCode()::get)
                    .anyMatch(definition -> definition == null || !BooleanUtil.isTrue(definition.negativeOnly()))) {
                ambiguous = true;
            }
            result.add(new AttributeDTO(String.join(",", mapping.codes()), mapping.displayName(), value,
                isNegative(mapping, index, prefix, token), mapping.codes().size() > 1, line,
                value == null ? "UNKNOWN" : "OCR_ONLY", token == null ? "unknown" : token.unit()));
            codes.addAll(mapping.codes());
            partial |= value == null;
        }
        if (CollUtil.isNotEmpty(codes) || ambiguous) {
            evidence.add(new LineDTO(line, ambiguous ? "ATTRIBUTE_AMBIGUOUS" : "ATTRIBUTE", List.copyOf(codes),
                ambiguous ? "AMBIGUOUS" : partial ? "PARTIAL" : "OCR_ONLY"));
        }
        return ambiguous;
    }

    /** 全称和长别名先占位。照片里的单字简称不能取自另一段正文，手输仍允许紧凑简称。 */
    private static List<Occurrence> photoNames(String text, WarframeRivenAttributeIndex index) {
        List<Occurrence> matches = occurrences(text, index);
        if (matches.isEmpty())
            return matches;
        Occurrence last = matches.getLast();
        // 图标偶尔会被 OCR 读成单字简称。只有一组明确数值且紧接更长词条时，才让全称优先。
        boolean competing = matches.size() == 2 && last.end() - last.start() > 1
            && matches.getFirst().end() - matches.getFirst().start() == 1
            && last.start() - matches.getFirst().end() <= 2
            && numbers(text).stream().filter(ValueToken::explicit).count() == 1
            && photoValue(text, last, index) != null;
        if (competing)
            return List.of(last);
        return matches.stream()
            .filter(name -> name.end() - name.start() > 1
                || (name.start() == 0 || !Character.isLetter(text.codePointBefore(name.start())))
                    && (name.end() == text.length() || !Character.isLetter(text.codePointAt(name.end()))))
            .toList();
    }

    /** 带符号或单位的值优先于锁、洗练次数等裸数字。并存的强证据只接受方向一致的升级预览。 */
    private static ValueToken photoValue(String text, Occurrence name, WarframeRivenAttributeIndex index) {
        if (name.mapping() == null)
            return null;
        List<ValueToken> tokens = numbers(text);
        List<ValueToken> strong = tokens.stream().filter(ValueToken::explicit).toList();
        if (strong.isEmpty())
            return assignAdjacent(text, List.of(name), tokens).getFirst();
        ValueToken value = strong.getLast();
        if (strong.size() > 1 && !(strong.size() == 2 && isUpgradePair(text, strong.getFirst(), value, name)))
            return null;
        if (value.end() > name.start() && value.start() < name.end())
            return null;
        String gap = value.end() <= name.start() ? text.substring(value.end(), name.start())
            : text.substring(name.end(), value.start());
        if (bridge(gap))
            return value;
        // 短小的图形、锁和图标误读不是语义分隔符。文字说明、第二个符号和不明单位仍保留疑点。
        if (gap.length() > MAX_PHOTO_GAP || gap.contains("+") || gap.contains("-") || gap.contains("%")
            || OTHER_NUMBER.matcher(gap).find())
            return null;
        String letters = gap.replaceAll("[^\\p{L}]", "");
        if (letters.isEmpty() && !gap.strip().matches("[<>]"))
            return value;
        if (name.mapping().codes().size() != 1 || letters.length() > 1 || "无".equals(letters))
            return null;
        WarframeRivenAttributeDTO definition = index.byCode().get(name.mapping().codes().getFirst());
        if (definition == null || !"percent".equals(value.unit()))
            return null;
        boolean icon = definition.parameters().stream()
            .anyMatch(parameter -> DAMAGE_SLOT.matcher(Objects.toString(parameter.description(), "")).find()
                || DAMAGE_SLOT.matcher(Objects.toString(parameter.localization(), "")).find());
        if (icon)
            return value;
        // 有些导出的词条只有名称和系数，缺少带图标位的原始描述。只为完整伤害名称接受一个误读字形，
        // 不能用简称或图标推断伤害类型，也不把比较符当作数值的一部分。
        String fullName = normalize(definition.effect());
        boolean fullDamage = letters.length() == 1 && fullName.length() > 2 && fullName.endsWith("伤害")
            && text.substring(name.start(), name.end()).equals(fullName)
            && definition.parameters().stream().allMatch(parameter -> CharSequenceUtil.isBlank(parameter.description())
                && CharSequenceUtil.isBlank(parameter.localization()));
        return fullDamage ? value : null;
    }

    /** 同行及分框预览共用判定。箭头丢失时还需两值符合等级比例，允许显示精度舍入。 */
    private static boolean isUpgradePair(String text, ValueToken first, ValueToken last, Occurrence name) {
        if (last.end() > name.start() || !"percent".equals(first.unit()) || !"percent".equals(last.unit())
            || Math.signum(first.value()) != Math.signum(last.value())
            || Math.abs(first.value()) >= Math.abs(last.value()))
            return false;
        String separator = text.substring(first.end(), last.start()).strip();
        if (!separator.isEmpty())
            return separator.matches("[▶►→》>]");
        // 无箭头时仅识别从未升级到满级的双列，左右各保留一位小数。
        int scale = MAX_RANK + 1;
        return Math.abs(first.value() * scale - last.value()) <= 0.05 * (scale + 1);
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
                // WM 用斜杠并列同一属性在不同武器上的名称。绑定数值前合成一个名称跨度，
                // 只合并已唯一解析的同一编码，夹有数值或独立换行的重复词条仍由卡型校验拒绝。
                Occurrence previous = accepted.isEmpty() ? null : accepted.getLast();
                if (previous != null && previous.mapping() != null && match.mapping() != null
                    && match.mapping().codes().size() == 1 && previous.mapping().codes().equals(match.mapping().codes())
                    && ALIAS_SEPARATOR.matcher(text).region(previous.end(), match.start()).matches()) {
                    accepted.set(accepted.size() - 1,
                        new Occurrence(previous.start(), match.end(), previous.mapping()));
                } else {
                    accepted.add(match);
                }
                consumedEnd = match.end();
            }
        }
        return accepted;
    }

    /** 一个数值只绑定一个词条。前后缀方向冲突或多值竞争时保留未知。 */
    private static List<ValueToken> bindValues(String text, List<Occurrence> occurrences) {
        return assignAdjacent(text, occurrences, numbers(text));
    }

    /** 数字证据不依赖词条命中，记录单位及显式符号，供文本和截图共用。 */
    private static List<ValueToken> numbers(String text) {
        List<ValueToken> tokens = new ArrayList<>();
        Matcher matcher = NUMBER_PATTERN.matcher(text);
        while (matcher.find()) {
            double value = Double.parseDouble(matcher.group(2).replaceAll("\\h", "").replace(',', '.'));
            String suffix = normalize(matcher.group(3));
            String unit = matcher.group(1) != null || Set.of("x", "\u00d7").contains(suffix) ? "multiplier"
                : "%".equals(suffix) ? "percent"
                    : CharSequenceUtil.isBlank(suffix) || suffix.startsWith("m") || "米".equals(suffix) ? "scalar"
                        : "seconds";
            boolean explicit = matcher.group(1) != null || matcher.group(3) != null || matcher.group(2).startsWith("+")
                || matcher.group(2).startsWith("-");
            tokens.add(new ValueToken(matcher.start(), matcher.end(), value, unit, explicit));
        }
        return tokens;
    }

    /** 文本允许多词条紧排及前后置值，通过相邻方向决定唯一归属。 */
    private static List<ValueToken> assignAdjacent(String text, List<Occurrence> occurrences, List<ValueToken> tokens) {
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
    private static boolean isNegative(AttributeMapping mapping, WarframeRivenAttributeIndex index, String prefix,
        ValueToken token) {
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
    private record ValueToken(int start, int end, double value, String unit, boolean explicit) {
    }
}
