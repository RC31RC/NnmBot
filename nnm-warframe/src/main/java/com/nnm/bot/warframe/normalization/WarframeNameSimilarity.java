package com.nnm.bot.warframe.normalization;

import net.sourceforge.pinyin4j.PinyinHelper;
import org.apache.commons.text.similarity.LevenshteinDistance;

/** 为已规范化的物品名称计算有界编辑距离。 */
public final class WarframeNameSimilarity {
    private static final LevenshteinDistance DISTANCE = new LevenshteinDistance(3);
    private static final double HOMOPHONE_SCORE = .97;

    /** 此类型通过静态成员使用，无需创建实例。 */
    private WarframeNameSimilarity() {}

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
        if (replacement >= 0 && input.chars().allMatch(WarframeNameSimilarity::isHan)
            && isHan(candidate.charAt(replacement))) {
            // 三字中文名允许单字替换，同音候选优先，近分结果交给调用方保留。
            return sameSyllable(input.charAt(replacement), candidate.charAt(replacement)) ? HOMOPHONE_SCORE
                : 1 - 1.0 / length;
        }
        if (length <= 4)
            return editScore(input, candidate, 1, .70);
        if (length <= 8)
            return editScore(input, candidate, 2, .72);
        return editScore(input, candidate, 3, .75);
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
                || (inputCharacter != candidateCharacter && !sameSyllable(inputCharacter, candidateCharacter)))
                return false;
        }
        return true;
    }

    /**
     * 检查{@code sameSyllable}是否满足条件。
     *
     * @param left 左侧参与运算的值
     * @param right 右侧参与运算的值
     * @return 检查通过时返回 true
     */
    private static boolean sameSyllable(char left, char right) {
        String[] first = PinyinHelper.toHanyuPinyinStringArray(left);
        String[] second = PinyinHelper.toHanyuPinyinStringArray(right);
        if (first == null || second == null)
            return false;
        for (String syllable : first) {
            for (String other : second) {
                if (syllable.length() == other.length() && syllable.regionMatches(0, other, 0, syllable.length() - 1))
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
