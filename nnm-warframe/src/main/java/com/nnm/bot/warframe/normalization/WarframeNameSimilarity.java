package com.nnm.bot.warframe.normalization;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.sourceforge.pinyin4j.PinyinHelper;
import org.apache.commons.text.similarity.LevenshteinDistance;

/** 为已规范化的物品名称计算有界编辑距离。 */
public final class WarframeNameSimilarity {
    /** 官方名称、社区别名和市场目录用同一分差保留近似候选。 */
    public static final double AMBIGUITY_MARGIN = .04;
    private static final LevenshteinDistance DISTANCE = new LevenshteinDistance(3);
    /** 两侧各保留两个汉字，至少还有一个可纠错的中间字。 */
    private static final int WEAPON_ANCHOR = 2;
    private static final double HOMOPHONE_SCORE = .97;

    /** 此类型通过静态成员使用，无需创建实例。 */
    private WarframeNameSimilarity() {}

    /** 保留接近最高分的身份，按评分和键稳定排列，不能靠遍历顺序替用户选择。 */
    public static List<String> bestKeys(Map<String, Double> scores) {
        if (scores.isEmpty())
            return List.of();
        double bestScore = scores.values().stream().mapToDouble(Double::doubleValue).max().orElseThrow();
        return scores.entrySet().stream().filter(entry -> bestScore - entry.getValue() <= AMBIGUITY_MARGIN)
            .sorted(Map.Entry.<String, Double>comparingByValue().reversed().thenComparing(Map.Entry::getKey))
            .map(Map.Entry::getKey).toList();
    }

    /** 在轻量名称集合中找出最接近的别名或简称。仅为通过阈值的候选保存分数。 */
    public static List<String> closestShortNames(String input, Collection<String> candidates) {
        Map<String, Double> scores = new HashMap<>();
        for (String candidate : candidates) {
            double score = shortNameScore(input, candidate);
            if (score > 0)
                scores.put(candidate, score);
        }
        return bestKeys(scores);
    }

    /**
     * 按输入长度判断拼写错误是否足够小。两个字符及以下只适合精确或片段匹配。
     *
     * @param input 规范化后的输入
     * @param candidate 规范化后的目录名称
     * @return 0 至 1 的相似度，低于阈值时为零
     */
    public static double typoScore(String input, String candidate) {
        int length = input.codePointCount(0, input.length());
        if (length <= 2 || candidate.length() <= 2)
            return 0;
        int replacement =
            length == input.length() && length == candidate.length() ? singleReplacement(input, candidate) : -1;
        if (replacement >= 0 && allHan(input) && isHan(candidate.charAt(replacement))) {
            // 三字中文名允许单字替换，同音候选优先，近分结果交给调用方保留。
            return matchesPinyin(input.charAt(replacement), candidate.charAt(replacement), 0) ? HOMOPHONE_SCORE
                : 1 - 1.0 / length;
        }
        if (length <= 4)
            return editScore(input, candidate, 1, .70);
        if (length <= 8)
            return editScore(input, candidate, 2, .72);
        return editScore(input, candidate, 3, .75);
    }

    /**
     * 别名和简称比正式名称更容易撞词。只比较一个字的差异，短词还须同音。 允许较长名称漏写中间字，首尾限定不丢失。精确输入已在上游处理。
     */
    public static double shortNameScore(String input, String candidate) {
        int length = input.length();
        if (length < 2 || candidate.length() < 2 || Math.abs(length - candidate.length()) > 1)
            return 0;
        if (length != candidate.length()) {
            if (input.charAt(0) != candidate.charAt(0)
                || input.charAt(length - 1) != candidate.charAt(candidate.length() - 1) || !allHan(input)
                || !allHan(candidate))
                return 0;
            return editScore(input, candidate, 1, .75);
        }
        // 同长词占多数，先排除有多处差异的候选，再查拼音。
        int changed = singleReplacement(input, candidate);
        if (changed < 0 || !allHan(input) || !isHan(candidate.charAt(changed)))
            return 0;
        if (length <= 3)
            return matchesPinyin(input.charAt(changed), candidate.charAt(changed), 0) ? HOMOPHONE_SCORE : 0;
        return typoScore(input, candidate);
    }

    /** 仅对可逐字比对的中文名称启用简称纠错，跳过数字和英文型号。 */
    private static boolean allHan(String text) {
        for (int index = 0; index < text.length(); index++) {
            if (!isHan(text.charAt(index)))
                return false;
        }
        return true;
    }

    /**
     * 在已限定类别的小目录中比对中文简称。截断词只接受单字同音， 或者前面至少两字一致、末字只差一个声母的情况，避免任意尾字都被纠正。
     */
    public static double prefixTypoScore(String input, String candidate) {
        int length = input.length();
        if (length < 3 || candidate.length() <= length || !allHan(input))
            return 0;
        String prefix = candidate.substring(0, length);
        int changed = singleReplacement(input, prefix);
        if (changed < 0)
            return 0;
        char left = input.charAt(changed);
        char right = prefix.charAt(changed);
        if (matchesPinyin(left, right, 0))
            return HOMOPHONE_SCORE;
        return changed == length - 1 && matchesPinyin(left, right, 1) ? typoScore(input, prefix) : 0;
    }

    /** 两端需各有两个相同的汉字，短词及非中文输入无需加载武器目录。 */
    public static boolean canCorrectWeaponName(String input) {
        return input.length() > 2 * WEAPON_ANCHOR && allHan(input);
    }

    /**
     * 只在武器名称中确认中间一个错字，并允许末尾少一个字。名称两端仍须逐字一致。 对齐后复用既有评分，再按覆盖比例扣除省略部分，避免简称与完整拼写得到同分。
     */
    public static double weaponTypoScore(String input, String candidate) {
        int length = input.length();
        if (candidate.length() < length || candidate.length() > length + 1
            || !input.regionMatches(0, candidate, 0, WEAPON_ANCHOR)
            || !input.regionMatches(length - WEAPON_ANCHOR, candidate, length - WEAPON_ANCHOR, WEAPON_ANCHOR)
            || !canCorrectWeaponName(input) || !allHan(candidate))
            return 0;
        String prefix = candidate.substring(0, length);
        if (prefix.equals(input))
            return (double)length / candidate.length();
        if (singleReplacement(input, prefix) < 0)
            return 0;
        return typoScore(input, prefix) * length / candidate.length();
    }

    /** 同长度只替换一个字时，扫描差异即可跳过编辑距离计算。 */
    private static int singleReplacement(String input, String candidate) {
        int replacement = -1;
        for (int index = 0; index < input.length(); index++) {
            if (input.charAt(index) == candidate.charAt(index))
                continue;
            if (replacement >= 0)
                return -1;
            replacement = index;
        }
        return replacement;
    }

    /**
     * 判断{@code Han}是否成立。
     *
     * @param code 协议或业务定义中的编码
     * @return {@code Han}是否成立
     */
    private static boolean isHan(int code) {
        return Character.UnicodeScript.of(code) == Character.UnicodeScript.HAN;
    }

    /**
     * 逐字比较中文名称的拼音音节，忽略声调并兼容多音字。
     *
     * @param input 规范化后的输入名称
     * @param candidate 规范化后的目录名称
     * @return 两个名称长度相同且每个位置都是同字或同音的汉字时返回 true
     */
    public static boolean sameChinesePinyin(String input, String candidate) {
        if (input.isEmpty() || input.length() != candidate.length())
            return false;
        for (int index = 0; index < input.length(); index++) {
            char inputCharacter = input.charAt(index);
            char candidateCharacter = candidate.charAt(index);
            if (!isHan(inputCharacter) || !isHan(candidateCharacter)
                || (inputCharacter != candidateCharacter && !matchesPinyin(inputCharacter, candidateCharacter, 0)))
                return false;
        }
        return true;
    }

    /** 拼音库在末尾附加声调。常规比对整个音节，限定目录的近音比对可跳过首字母。 */
    private static boolean matchesPinyin(char left, char right, int offset) {
        String[] first = PinyinHelper.toHanyuPinyinStringArray(left);
        String[] second = PinyinHelper.toHanyuPinyinStringArray(right);
        if (first == null || second == null)
            return false;
        for (String syllable : first) {
            for (String other : second) {
                int length = syllable.length() - 1 - offset;
                if (length > 0 && syllable.length() == other.length()
                    && syllable.regionMatches(offset, other, offset, length))
                    return true;
            }
        }
        return false;
    }

    /**
     * 在指定误差内计算相似度。
     *
     * @param input 已规范化的查询名称
     * @param candidate 已规范化的候选名称
     * @param maxEdits 最多允许的编辑次数，取值 1 至 3
     * @param minSimilarity 最低有效相似度
     * @return 达到两个阈值的相似度，否则为零
     */
    public static double editScore(String input, String candidate, int maxEdits, double minSimilarity) {
        if (input.isEmpty() || candidate.isEmpty() || Math.abs(input.length() - candidate.length()) > maxEdits)
            return 0;
        int distance = DISTANCE.apply(input, candidate);
        if (distance < 0 || distance > maxEdits)
            return 0;
        double score = 1 - (double)distance / Math.max(input.length(), candidate.length());
        return score >= minSimilarity ? score : 0;
    }
}
