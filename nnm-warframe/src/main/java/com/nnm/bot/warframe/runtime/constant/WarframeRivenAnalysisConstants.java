package com.nnm.bot.warframe.runtime.constant;

/** 紫卡分析使用的领域状态。 */
public final class WarframeRivenAnalysisConstants {
    public static final int MIN_POSITIVE_STATS = 2;
    public static final int MAX_POSITIVE_STATS = 3;
    public static final int MAX_NEGATIVE_STATS = 1;

    /** 此类型通过静态成员使用，无需创建实例。 */
    private WarframeRivenAnalysisConstants() {}

    /** 仅表示观测值与已确认参考区间的关系，不表示紫卡品质。 */
    public enum ReferenceRangeStatus {
        IN_RANGE, OUT_OF_RANGE, UNAVAILABLE
    }
}
