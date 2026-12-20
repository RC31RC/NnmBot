package com.nnm.bot.warframe.runtime.parser.riven;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.common.ocr.OcrTextResult;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityRecordDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenAttributeDTO;
import com.nnm.bot.warframe.runtime.parser.riven.WarframeRivenAttributeParser.ParsedAttributes;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenCardDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenCardDTO.AttributeDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenCardDTO.LayoutDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenCardDTO.TitleDTO;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.nnm.bot.warframe.runtime.constant.WarframeRivenAnalysisConstants.MAX_POSITIVE_STATS;
import static com.nnm.bot.warframe.runtime.constant.WarframeRivenAnalysisConstants.MAX_RANK;
import static com.nnm.bot.warframe.runtime.parser.riven.WarframeRivenCardText.containsAnyNegative;
import static com.nnm.bot.warframe.runtime.parser.riven.WarframeRivenCardText.normalize;
import static com.nnm.bot.warframe.runtime.parser.riven.WarframeRivenCardText.stripMetadata;

/** 按武器目录确定标题边界，再按已采纳词表解析属性、段位和卡型。 */
public final class WarframeRivenCardParser {
    /** 最后一个汉字之前是不可截断的名称。其后可能还有目录内的英文、数字、型号或 OCR 杂字。 */
    private static final Pattern LOCALIZED_TITLE = Pattern.compile("^(.*\\p{IsHan})(.*)$");
    private static final Pattern TITLE_CONTINUATION = Pattern.compile("(?i)[a-z][a-z0-9? !.‐‑–−-]*");
    private static final Pattern PRIME_CONTINUATION = Pattern.compile("(?i)prime(?:\\h+.*)?");
    private static final Pattern VARIANT_SUFFIX = Pattern.compile("(?i)^(?:prime|umbra|mk\\h|[IVX]+$|[- ]?\\d)");
    private static final int MAX_TITLE_LENGTH = 80;
    private static final String MASK = "(?:\\?\\h*){3}";
    private static final Pattern MASKED_TITLE = Pattern.compile("([\\p{L}][\\p{L}\\d ·-]{1,31})" + MASK);
    private static final Pattern MASKED_ROW = Pattern.compile("[◆◇♦]?\\h*" + MASK);
    private static final String CARD_SUFFIX_START = "(?i)(?<=[\\p{IsHan}\\s])[a-z]{2,}[-‐‑–−]";
    /** OCR 可能把连字符词缀粘在武器名后面，也可能在连字符处换行。 */
    private static final Pattern CARD_SUFFIX = Pattern.compile(CARD_SUFFIX_START + "\\h*[a-z]{2,}$");
    /** 武器名单独占一行时，只接续具备完整连字符结构的下一行。 */
    private static final Pattern STANDALONE_CARD_SUFFIX = Pattern.compile("(?i)[a-z]{2,}[-‐‑–−]\\h*[a-z]{2,}");
    /** 词缀断在连字符后且下一行漏识别时仍能读取中文武器前缀。 */
    private static final Pattern INCOMPLETE_CARD_SUFFIX = Pattern.compile("(?i)(?<=[\\p{IsHan}])\\h*[a-z]{2,}[-‐‑–−]$");
    private static final Pattern WRAPPED_CARD_SUFFIX = Pattern.compile(CARD_SUFFIX_START + "\\n[a-z]{2,}$");
    /** 两条正面属性的词缀可能连成一词，OCR 也可能省略它和中文武器名之间的空格。 */
    private static final Pattern COMPACT_CARD_SUFFIX = Pattern.compile("(?i)(?<=[\\p{IsHan}\\s])([a-z]+)$");
    /** 仅按循环界面的固定提示识别卡片外文字。拍屏可能在“需要”和金额之间换行，不可把“赤毒”中的“毒”当作词条。 */
    private static final Pattern REROLL_INTERFACE_LINE =
        Pattern.compile("^(?:剩\\h*余\\h*赤\\h*毒|remaining\\h+kuva|kuva\\h+remaining)(?:\\h|:|\\d|$)"
            + "|^用\\h*[\\d,]+\\h*来\\h*循\\h*环$" + "|^赤\\h*毒\\h*不\\h*足(?:\\h*[:(]?\\h*(?:需\\h*要)?\\h*[\\d,\\h]*\\)?)$");

    private final WarframeRivenAttributeIndex attributes;
    private final Predicate<String> knownWeaponName;

    /** 目录只提供名称存在性判断，最终身份和歧义由武器匹配器统一处理。 */
    public WarframeRivenCardParser(List<WarframeRivenAttributeDTO> definitions,
        List<WarframeCommunityRecordDTO<WarframeCommunityRecordDTO.RivenAliasDTO>> aliases,
        Predicate<String> knownWeaponName) {
        this.knownWeaponName = knownWeaponName;
        attributes = WarframeRivenAttributeIndex.build(definitions, aliases);
    }

    /** 评级沿用本次解析的有效定义，排除仅供搜索的占位项。 */
    public Map<String, WarframeRivenAttributeDTO> definitions() {
        return attributes.byCode();
    }

    /** 校验照片标题的完整词缀和三个正词条是否相符。 */
    public boolean matchesPositiveAffix(String affix, Set<String> codes) {
        return attributes.matchesPositiveAffix(affix, codes);
    }

    /** 先确定标题覆盖行，再解析其余行，保留原文用于展示和复核。 */
    public WarframeRivenCardDTO parse(OcrTextResult ocrTextResult) {
        String rawText = ocrTextResult == null ? "" : CharSequenceUtil.nullToEmpty(ocrTextResult.text());
        List<String> rawLines = cleanLines(ocrTextResult == null ? List.of() : ocrTextResult.lines(), rawText);
        List<String> lines =
            rawLines.stream().filter(line -> !REROLL_INTERFACE_LINE.matcher(normalize(line)).find()).toList();
        boolean photo = ocrTextResult != null && !ocrTextResult.regions().isEmpty();
        List<TitleDTO> titles = identifyTitleLines(lines, photo);
        ParsedAttributes parsed = WarframeRivenAttributeParser.parseAttributes(lines, titles, attributes);
        boolean negativeAny = containsAnyNegative(lines);
        Integer rank = WarframeRivenCardText.cardRank(lines);
        String lastPhotoAttribute = photo && !titles.isEmpty() && !parsed.attributes().isEmpty()
            ? parsed.attributes().getLast().sourceLine() : null;
        Integer masteryRank = WarframeRivenCardText.masteryRank(lines, lastPhotoAttribute);
        boolean invalidRank = rank != null && rank > MAX_RANK;
        boolean masked = titles.stream().anyMatch(TitleDTO::masked);
        boolean hiddenNegative = masked && titles.size() == 1 && hasHiddenNegative(lines, titles.getFirst(), parsed);
        boolean ambiguous = parsed.ambiguous() || (masked && !hiddenNegative);
        if (photo && !ambiguous && !negativeAny && titles.size() == 1)
            parsed = recoverMissingMinus(lines, titles.getFirst(), parsed);
        LayoutDTO layout = LayoutDTO.from(parsed.attributes(), negativeAny || ambiguous, rank);
        if (hiddenNegative && layout.hasLayout())
            layout = layout.withHiddenNegative();
        List<List<String>> prefixes =
            titles.isEmpty()
                ? lines.stream().map(line -> candidateWeaponPrefixes(line, attributes))
                    .filter(group -> !group.isEmpty()).toList()
                : titles.stream().map(TitleDTO::name).distinct().map(List::of).toList();
        return new WarframeRivenCardDTO(CharSequenceUtil.trim(rawText), rawLines, titles, prefixes, parsed.attributes(),
            parsed.lines(), ambiguous, negativeAny, masteryRank, photo, invalidRank, layout);
    }

    /** 截图负号可能贴近边框。只有完整词缀印证前三条正面、第四行无符号时才恢复负值，保留 OCR 原文。 */
    private ParsedAttributes recoverMissingMinus(List<String> lines, TitleDTO title, ParsedAttributes parsed) {
        List<AttributeDTO> rows = parsed.attributes();
        if (title.masked() || rows.size() != MAX_POSITIVE_STATS + 1 || title.endLine() + rows.size() > lines.size())
            return parsed;
        Set<String> positives = new LinkedHashSet<>();
        for (int index = 0; index < rows.size(); index++) {
            AttributeDTO row = rows.get(index);
            String line = normalize(row.sourceLine());
            if (row.negative() || row.compound() || row.value() == null || row.value() <= 0
                || !row.sourceLine().equals(lines.get(title.endLine() + index)))
                return parsed;
            if (index < MAX_POSITIVE_STATS && (!line.startsWith("+") || !positives.add(row.code())))
                return parsed;
        }
        AttributeDTO last = rows.getLast();
        WarframeRivenAttributeDTO definition = attributes.byCode().get(last.code());
        if (definition == null || Boolean.TRUE.equals(definition.positiveIsNegative())
            || positives.contains(last.code()) || "multiplier".equals(last.observedUnit())
            || !Character.isDigit(normalize(last.sourceLine()).charAt(0)))
            return parsed;
        String heading = normalize(String.join("", lines.subList(title.firstLine(), title.endLine())));
        String name = normalize(title.name());
        if (!heading.startsWith(name) || !matchesPositiveAffix(heading.substring(name.length()), positives))
            return parsed;
        List<AttributeDTO> corrected = new ArrayList<>(rows);
        corrected.set(MAX_POSITIVE_STATS, new AttributeDTO(last.code(), last.displayName(), -last.value(), true, false,
            last.sourceLine(), last.valueStatus(), last.observedUnit()));
        return new ParsedAttributes(List.copyOf(corrected), parsed.lines(), false);
    }

    /** 只接受标题后连续三行带值正面和唯一的第四行占位，漏行或错序时不猜卡型。 */
    private static boolean hasHiddenNegative(List<String> lines, TitleDTO title, ParsedAttributes parsed) {
        int maskIndex = title.endLine() + MAX_POSITIVE_STATS;
        if (maskIndex >= lines.size() || parsed.attributes().size() != MAX_POSITIVE_STATS
            || !MASKED_ROW.matcher(normalize(lines.get(maskIndex))).matches())
            return false;
        for (int index = 0; index < MAX_POSITIVE_STATS; index++) {
            AttributeDTO row = parsed.attributes().get(index);
            if (row.negative() || row.value() == null || !row.sourceLine().equals(lines.get(title.endLine() + index)))
                return false;
        }
        return lines.stream().filter(line -> MASKED_ROW.matcher(normalize(line)).matches()).count() == 1;
    }

    /** 中文名先查完整目录，英文词缀只用于目录未命中时的标题切分与纠错。 */
    private List<TitleDTO> identifyTitleLines(List<String> lines, boolean photo) {
        List<TitleDTO> headers = new ArrayList<>();
        for (int index = 0; index < lines.size(); index++) {
            String line = Normalizer.normalize(lines.get(index), Normalizer.Form.NFKC).strip();
            if (WarframeRivenAttributeParser.startsWithValue(line) || stripMetadata(normalize(line)).isBlank())
                continue;
            int end = index + 1;
            Matcher masked = MASKED_TITLE.matcher(line);
            if (masked.matches()) {
                headers.add(new TitleDTO(masked.group(1).strip(), TitleDTO.MASKED_AFFIX, index, end));
                continue;
            }
            String continuation =
                end < lines.size() ? Normalizer.normalize(lines.get(end), Normalizer.Form.NFKC).strip() : "";
            Matcher localized = LOCALIZED_TITLE.matcher(line);
            if (line.length() <= MAX_TITLE_LENGTH && localized.matches()) {
                boolean wrapped = TITLE_CONTINUATION.matcher(continuation).matches()
                    && !WarframeRivenAttributeParser.startsWithValue(continuation);
                boolean splitPrime = wrapped && PRIME_CONTINUATION.matcher(continuation).matches();
                String title = splitPrime ? line + " Prime" : line;
                // 先查整行，再仅在截图尾部尝试词缀分界。型号不能退化成基础版，带符号的数值留给属性解析。
                int minimum = photo && !splitPrime ? localized.end(1) : title.length();
                String name = "";
                int bestPrefixLength = -1;
                for (int boundary = title.length(); boundary >= minimum; boundary--) {
                    String tail = title.substring(boundary).strip();
                    if (VARIANT_SUFFIX.matcher(tail).find() || tail.startsWith("+"))
                        continue;
                    String candidate = title.substring(0, boundary).strip();
                    if (!knownWeaponName.test(candidate))
                        continue;
                    if (tail.isEmpty()) {
                        name = candidate;
                        break;
                    }
                    // 型号末字可能也是词缀首字。优先保留更完整的已知词缀，证据等强或均缺失时用最长目录名。
                    String suffix = normalize(tail);
                    int prefixLength = attributes.prefixes().stream().filter(suffix::startsWith)
                        .mapToInt(String::length).max().orElse(0);
                    if (prefixLength > bestPrefixLength) {
                        name = candidate;
                        bestPrefixLength = prefixLength;
                    }
                }
                if (!name.isEmpty() || splitPrime) {
                    if (wrapped)
                        end++;
                    headers.add(new TitleDTO(splitPrime ? title : name, "", index, end));
                    index = end - 1;
                    continue;
                }
            }
            if (end < lines.size()) {
                if (WRAPPED_CARD_SUFFIX.matcher(line + "\n" + continuation).find()) {
                    line += continuation;
                    end++;
                } else if (STANDALONE_CARD_SUFFIX.matcher(continuation).matches()) {
                    line += " " + continuation;
                    end++;
                }
            }
            String header = weaponNameBeforeAffix(line, attributes);
            Matcher fullAffix = CARD_SUFFIX.matcher(line);
            if (CharSequenceUtil.isNotBlank(header)) {
                headers.add(new TitleDTO(header, fullAffix.find() ? fullAffix.group() : "", index, end));
                index = end - 1;
            } else if (attributes.isJoinedAffix(continuation)) {
                headers.add(new TitleDTO(line, "", index, end + 1));
                index = end;
            }
        }
        return List.copyOf(headers);
    }

    /** 用卡面连字符或已采纳的词缀确认切分位置，避免把 Prime 等变体名称当作词缀。 */
    private static String weaponNameBeforeAffix(String title, WarframeRivenAttributeIndex attributes) {
        Matcher hyphenated = CARD_SUFFIX.matcher(title);
        if (hyphenated.find())
            return title.substring(0, hyphenated.start()).strip();
        Matcher incomplete = INCOMPLETE_CARD_SUFFIX.matcher(title);
        if (incomplete.find())
            return title.substring(0, incomplete.start()).strip();
        Matcher compact = COMPACT_CARD_SUFFIX.matcher(title);
        if (compact.find() && attributes.isJoinedAffix(compact.group(1)))
            return title.substring(0, compact.start()).strip();
        return "";
    }

    /** 提取连写的武器前缀，按长度降序返回可查名称。 */
    private static List<String> candidateWeaponPrefixes(String line, WarframeRivenAttributeIndex attributes) {
        String text = CharSequenceUtil.trim(stripMetadata(
            Normalizer.normalize(CharSequenceUtil.nullToEmpty(line), Normalizer.Form.NFKC).replace('\u2212', '-'))
            .replaceAll("\\s+", " "));
        LinkedHashSet<String> prefixes = new LinkedHashSet<>();
        String namePart = WarframeRivenAttributeParser.weaponPrefix(text, attributes);
        if (namePart == null)
            return List.of();
        addWeaponPrefixes(prefixes, namePart, attributes);
        addWeaponPrefixes(prefixes, text, attributes);
        return prefixes.stream().filter(candidate -> candidate.codePoints().anyMatch(Character::isLetter))
            .sorted(Comparator.comparingInt(String::length).reversed()).toList();
    }

    /** 英文复合名称保留空格。最多展开六个词前缀，完整原文仍可精确匹配。 */
    private static void addWeaponPrefixes(Set<String> prefixes, String text, WarframeRivenAttributeIndex attributes) {
        if (CharSequenceUtil.isBlank(text))
            return;
        prefixes.add(text);
        String weaponName = weaponNameBeforeAffix(text, attributes);
        if (!weaponName.isEmpty())
            prefixes.add(weaponName);
        String[] words = text.split("\\s+");
        for (int end = 1; end <= Math.min(words.length, 6); end++) {
            prefixes.add(String.join(" ", Arrays.copyOf(words, end)));
        }
    }

    /** 保留 OCR 行切分，仅在没有行数据时从原文恢复。 */
    private static List<String> cleanLines(List<String> lines, String rawText) {
        List<String> result = new ArrayList<>();
        if (lines != null) {
            lines.stream().filter(Objects::nonNull).map(CharSequenceUtil::trim)
                .filter(value -> CharSequenceUtil.isNotBlank(value)).forEach(result::add);
        }
        if (CollUtil.isEmpty(result)) {
            for (String line : CharSequenceUtil.nullToEmpty(rawText).split("\\R")) {
                if (CharSequenceUtil.isNotBlank(line))
                    result.add(CharSequenceUtil.trim(line));
            }
        }
        return List.copyOf(result);
    }
}
