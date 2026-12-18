package com.nnm.bot.warframe.runtime.parser.riven;

import cn.hutool.core.text.CharSequenceUtil;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 卡面文本规范化和元数据边界，标题与词条使用同一套规则。 */
final class WarframeRivenCardText {
    /** 卡片升级等级，与使用紫卡所需的段位无关。 */
    private static final Pattern CARD_RANK_PATTERN =
        Pattern.compile("(?i)(?<![a-z])(?:card\\s*rank|rank|卡片等级|等级)" + "\\s*[:#-]?\\s*(\\d{1,2})(?!\\d)");
    /** 使用要求；先屏蔽此标记，避免 Mastery Rank 被当成卡片 Rank。 */
    private static final Pattern MASTERY_RANK_PATTERN =
        Pattern.compile("(?i)(?<![a-z])(?:mastery(?:\\s*rank)?|mr|段位(?:需求)?|等级需求)" + "\\s*[:#-]?\\s*(\\d{1,2})(?!\\d)");
    /** 鼠标挡住「段」时，卡底仍可能读到独立的「位」和段位数字。 */
    private static final Pattern CLIPPED_MASTERY = Pattern.compile("位\\h*([1-9]\\d?)");
    private static final Pattern REROLL_COUNT = Pattern.compile("\\d+");
    /** 筛选用的任意负面条件，不代表已识别出某个具体负词条。 */
    private static final Pattern NEGATIVE_ANY_PATTERN = Pattern.compile("(?i)负面?任意|\\bnegative\\s*any\\b");

    /** 仅提供无状态文本处理。 */
    private WarframeRivenCardText() {}

    /** 强化等级需排除 Mastery Rank 标记。 */
    static Integer cardRank(List<String> lines) {
        return findNumber(lines, CARD_RANK_PATTERN, true);
    }

    /** 仅在截图最后一条属性之后恢复残缺标签，允许下方另有洗练次数。原文保留供复核。 */
    static Integer masteryRank(List<String> lines, String lastPhotoAttribute) {
        if (lastPhotoAttribute != null) {
            int index = lines.lastIndexOf(lastPhotoAttribute) + 1;
            if (index > 0 && (index == lines.size() - 1
                || (index == lines.size() - 2 && REROLL_COUNT.matcher(normalize(lines.getLast())).matches()))) {
                Matcher clipped = CLIPPED_MASTERY.matcher(normalize(lines.get(index)));
                if (clipped.matches()) {
                    lines = new ArrayList<>(lines);
                    lines.set(index, "段位" + clipped.group(1));
                }
            }
        }
        return findNumber(lines, MASTERY_RANK_PATTERN, false);
    }

    /** 同一字段出现不同数值时保留未知。 */
    private static Integer findNumber(List<String> lines, Pattern pattern, boolean excludeMastery) {
        Set<Integer> values = new LinkedHashSet<>();
        for (String line : lines) {
            String value = normalize(line);
            if (excludeMastery) {
                value = MASTERY_RANK_PATTERN.matcher(value).replaceAll(" ");
            }
            Matcher matcher = pattern.matcher(value);
            while (matcher.find())
                values.add(Integer.valueOf(matcher.group(1)));
        }
        return values.size() == 1 ? values.iterator().next() : null;
    }

    /** 任意负面只是筛选条件，允许英文包含空格。 */
    static boolean containsAnyNegative(List<String> lines) {
        return NEGATIVE_ANY_PATTERN.matcher(normalize(String.join(" ", lines))).find();
    }

    /** 统一全角与 OCR 数学负号，但保留英文词边界。 */
    static String normalize(String value) {
        return CharSequenceUtil.trim(Normalizer.normalize(CharSequenceUtil.nullToEmpty(value), Normalizer.Form.NFKC)
            .replace('\u2212', '-').replaceAll("[\\r\\n\\t]+", " ").replaceAll("\\s+", " ")).toLowerCase(Locale.ROOT);
    }

    /** 只去掉元数据片段，保留同一行上的武器和词条。 */
    static String stripMetadata(String value) {
        String stripped = MASTERY_RANK_PATTERN.matcher(value).replaceAll(" ");
        stripped = CARD_RANK_PATTERN.matcher(stripped).replaceAll(" ");
        return NEGATIVE_ANY_PATTERN.matcher(stripped).replaceAll(" ");
    }
}
