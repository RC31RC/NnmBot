package com.nnm.bot.warframe.runtime.parser.riven;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.common.ocr.OcrTextResult;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityRecordDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenAttributeDTO;
import com.nnm.bot.warframe.runtime.parser.riven.WarframeRivenAttributeParser.ParsedAttributes;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenCardDTO;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.nnm.bot.warframe.runtime.constant.WarframeRivenAnalysisConstants.MAX_RANK;
import static com.nnm.bot.warframe.runtime.parser.riven.WarframeRivenCardText.containsAnyNegative;
import static com.nnm.bot.warframe.runtime.parser.riven.WarframeRivenCardText.normalize;
import static com.nnm.bot.warframe.runtime.parser.riven.WarframeRivenCardText.stripMetadata;

/** 使用本次已采纳词表解析卡面。无目录访问、身份推断或推荐查询。 */
public final class WarframeRivenCardParser {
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
    /** 循环界面的赤毒余额与费用属于卡片外的界面文字。 */
    private static final Pattern REROLL_INTERFACE_LINE = Pattern.compile(
        "^(?:剩\\h*余\\h*赤\\h*毒|remaining\\h+kuva|kuva\\h+remaining)(?:\\h|:|\\d|$)"
            + "|^用\\h*[\\d,]+\\h*来\\h*循\\h*环$");

    private final WarframeRivenAttributeIndex attributes;

    /** 只接收调用方提供的生效定义和别名。 */
    public WarframeRivenCardParser(List<WarframeRivenAttributeDTO> definitions,
        List<WarframeCommunityRecordDTO<WarframeCommunityRecordDTO.RivenAliasDTO>> aliases) {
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
    public WarframeRivenCardDTO parse(OcrTextResult ocr) {
        String rawText = ocr == null ? "" : CharSequenceUtil.nullToEmpty(ocr.text());
        List<String> rawLines = cleanLines(ocr == null ? List.of() : ocr.lines(), rawText);
        List<String> lines = cardLines(rawLines);
        List<TitleDTO> titles = weaponHeaders(lines, attributes);
        ParsedAttributes parsed = WarframeRivenAttributeParser.parseAttributes(lines, titles, attributes);
        boolean negativeAny = containsAnyNegative(lines);
        Integer rank = WarframeRivenCardText.cardRank(lines);
        Integer masteryRank = WarframeRivenCardText.masteryRank(lines);
        boolean invalidRank = rank != null && rank > MAX_RANK;
        LayoutDTO layout = LayoutDTO.from(parsed.attributes(), negativeAny || parsed.ambiguous(), rank);
        List<List<String>> prefixes = titles.isEmpty()
            ? lines.stream().map(line -> weaponPrefixes(line, attributes)).filter(group -> !group.isEmpty()).toList()
            : titles.stream().map(TitleDTO::name).distinct().map(List::of).toList();
        return new WarframeRivenCardDTO(CharSequenceUtil.trim(rawText), rawLines, titles, prefixes, parsed.attributes(),
            parsed.lines(), parsed.ambiguous(), negativeAny, masteryRank, ocr != null && !ocr.regions().isEmpty(),
            invalidRank, layout);
    }

    /** 按连字符和已采纳词缀识别标题及其覆盖行。 */
    private static List<TitleDTO> weaponHeaders(List<String> lines, WarframeRivenAttributeIndex attributes) {
        List<TitleDTO> headers = new ArrayList<>();
        for (int index = 0; index < lines.size(); index++) {
            String line = Normalizer.normalize(lines.get(index), Normalizer.Form.NFKC).strip();
            if (WarframeRivenAttributeParser.startsWithValue(line) || stripMetadata(normalize(line)).isBlank())
                continue;
            int end = index + 1;
            String continuation = "";
            if (end < lines.size()) {
                continuation = Normalizer.normalize(lines.get(end), Normalizer.Form.NFKC).strip();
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
    private static List<String> weaponPrefixes(String line, WarframeRivenAttributeIndex attributes) {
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

    /** 从武器和词条的解析证据中移除循环界面文字，供 OCR 候选评分及最终分析复用。 */
    private static List<String> cardLines(List<String> rawLines) {
        return rawLines.stream().filter(line -> !REROLL_INTERFACE_LINE.matcher(normalize(line)).find()).toList();
    }
}
