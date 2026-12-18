package com.nnm.bot.warframe.runtime.pojo.dto.riven;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static com.nnm.bot.warframe.runtime.constant.WarframeRivenAnalysisConstants.MAX_NEGATIVE_STATS;
import static com.nnm.bot.warframe.runtime.constant.WarframeRivenAnalysisConstants.MAX_POSITIVE_STATS;
import static com.nnm.bot.warframe.runtime.constant.WarframeRivenAnalysisConstants.MAX_RANK;
import static com.nnm.bot.warframe.runtime.constant.WarframeRivenAnalysisConstants.MIN_POSITIVE_STATS;

/** 卡面原文及结构化观察。武器身份、类别和推算等级由后续分析确定。 */
public record WarframeRivenCardDTO(String rawText, List<String> rawLines, List<TitleDTO> titles,
    List<List<String>> weaponPrefixes, List<AttributeDTO> attributes, List<LineDTO> lines, boolean ambiguous,
    boolean negativeAny, Integer masteryRank, boolean photo, boolean invalidRank, LayoutDTO layout) {

    /** 用实际读到的数值数比较多轮 OCR 结果。 */
    public int valueCount() {
        return (int) attributes.stream().filter(row -> row.value() != null).count();
    }

    /** 卡型有效且每条都有数值时，才允许提前结束复读。 */
    public boolean complete() {
        return layout.hasLayout() && valueCount() == attributes.size();
    }

    /** 卡名、完整连字符词缀和对应的原文行范围。 */
    public record TitleDTO(String name, String affix, int firstLine, int endLine) {
        public static final String MASKED_AFFIX = "???";

        /** 隐藏词缀只能用于标题分行，不能作为属性名称证据。 */
        public boolean masked() {
            return MASKED_AFFIX.equals(affix);
        }

        /** 判断词条解析是否应跳过指定原文行。 */
        public boolean covers(int lineIndex) {
            return firstLine <= lineIndex && lineIndex < endLine;
        }

        /** 同一卡名可重复出现在原图上，核对名称和词缀即可。 */
        public boolean sameText(TitleDTO other) {
            return name.equals(other.name) && affix.equals(other.affix);
        }
    }

    /** 未按武器类别改名或评级的卡面词条，截图和拍卖共用。 */
    public record AttributeDTO(String code, String displayName, Double value, boolean negative, boolean compound,
        String sourceLine, String valueStatus, String observedUnit) {
    }

    /** 保留原文、匹配到的编码和未完整解析的证据。 */
    public record LineDTO(String sourceLine, String kind, List<String> attributeCodes, String valueStatus) {
    }

    /** 卡型和计算等级，等级缺失时仍保留正负布局以便反推。 */
    public record LayoutDTO(Set<String> positive, Set<String> negative, Integer rank, boolean hiddenNegative) {

        /** 排除筛选条件、复合简称、重复和正负冲突，不用去重后的数量猜测卡型。 */
        public static LayoutDTO from(List<AttributeDTO> rows, boolean ambiguous, Integer rank) {
            Integer validRank = rank != null && rank >= 0 && rank <= MAX_RANK ? rank : null;
            if (ambiguous)
                return new LayoutDTO(Set.of(), Set.of(), validRank, false);
            Set<String> positive = new LinkedHashSet<>();
            Set<String> negative = new LinkedHashSet<>();
            Set<String> seen = new LinkedHashSet<>();
            for (AttributeDTO row : rows) {
                if (row.compound() || !seen.add(row.code()))
                    return new LayoutDTO(Set.of(), Set.of(), validRank, false);
                (row.negative() ? negative : positive).add(row.code());
            }
            return new LayoutDTO(Set.copyOf(positive), Set.copyOf(negative), validRank, false);
        }

        /** 推算等级只用于当前计算，保留原始观察。 */
        public LayoutDTO withRank(Integer inferredRank) {
            return new LayoutDTO(positive, negative, inferredRank, hiddenNegative);
        }

        /** 三条正面已占满时，独立的第四个位置只能是负面，不为其构造属性编码。 */
        public LayoutDTO withHiddenNegative() {
            return new LayoutDTO(positive, negative, rank, true);
        }

        /** 计算卡型系数时计入已确认位置的隐藏负面。 */
        public int negativeCount() {
            return negative.size() + (hiddenNegative ? 1 : 0);
        }

        /** 是否满足普通紫卡的正负词条数量约束。 */
        public boolean hasLayout() {
            return positive.size() >= MIN_POSITIVE_STATS && positive.size() <= MAX_POSITIVE_STATS
                && negativeCount() <= MAX_NEGATIVE_STATS;
        }
    }
}
