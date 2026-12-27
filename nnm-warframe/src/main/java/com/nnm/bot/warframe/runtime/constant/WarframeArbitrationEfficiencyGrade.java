package com.nnm.bot.warframe.runtime.constant;

/** 仲裁效率等级。样本评级只看取整后的每小时收益中位数，高效收益不参与定级。 */
public enum WarframeArbitrationEfficiencyGrade {
    F(0), E(400), D(500), C(600), B(700), A(800), S(900);

    /** 至少十场才公布高效收益和评级，少量战绩只展示中位数和场数。 */
    public static final int MIN_RATED_SAMPLES = 10;

    private final int minimumAmount;

    /** 按收益递增定义各档的下界，包含边界。 */
    WarframeArbitrationEfficiencyGrade(int minimumAmount) {
        this.minimumAmount = minimumAmount;
    }

    /** 根据已校验的样本数及典型收益定级。未达到最少场数时返回空。 */
    public static WarframeArbitrationEfficiencyGrade fromSamples(int sampleCount, Integer median) {
        if (sampleCount < MIN_RATED_SAMPLES || median == null)
            return null;
        WarframeArbitrationEfficiencyGrade matched = F;
        for (WarframeArbitrationEfficiencyGrade grade : values()) {
            if (median < grade.minimumAmount)
                break;
            matched = grade;
        }
        return matched;
    }

    /** @return Redis 快照和 API 使用的稳定评级代码。 */
    public String code() {
        return name();
    }

    /** @return 面向维护者的评级名称。 */
    public String label() {
        return name() + " 级";
    }

    /** @return 当前评级对应的整颗星数量。 */
    public int stars() {
        return ordinal() + 1;
    }

    /**
     * @param value 仲裁评级编码，兼容大小写
     * @return 对应评级，未评级或未知编码时为空
     */
    public static WarframeArbitrationEfficiencyGrade find(String value) {
        for (WarframeArbitrationEfficiencyGrade grade : values()) {
            if (grade.code().equalsIgnoreCase(value))
                return grade;
        }
        return null;
    }
}
