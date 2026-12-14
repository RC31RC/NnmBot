package com.nnm.bot.warframe.runtime.constant;

/** 紫卡分析使用的领域状态。 */
public final class WarframeRivenAnalysisConstants {
    /** 紫卡最高强化等级，和使用段位无关。 */
    public static final int MAX_RANK = 8;
    public static final int MIN_POSITIVE_STATS = 2;
    public static final int MAX_POSITIVE_STATS = 3;
    public static final int MAX_NEGATIVE_STATS = 1;

    /** 此类型通过静态成员使用，无需创建实例。 */
    private WarframeRivenAnalysisConstants() {}

    /** 融合命令的满级正词条范围随正负词条数变化。 */
    public enum SpliceLayout {
        THREE_ONE(3, 1), THREE_ZERO(3, 0), TWO_ONE(2, 1), TWO_ZERO(2, 0);

        private final int positives;
        private final int negatives;

        /** 按命令参数的正面数和负面数定义卡型。 */
        SpliceLayout(int positives, int negatives) {
            this.positives = positives;
            this.negatives = negatives;
        }

        /** @return 正面词条数。 */
        public int positives() {
            return positives;
        }

        /** @return 是否带负面词条。 */
        public boolean hasNegative() {
            return negatives > 0;
        }

        /** @return 可直接用于命令的卡型。 */
        public String label() {
            return positives + "+" + negatives;
        }
    }

    /** 仅表示观测值与已确认参考区间的关系，不表示紫卡品质。 */
    public enum ReferenceRangeStatus {
        IN_RANGE, OUT_OF_RANGE, UNAVAILABLE
    }
}
