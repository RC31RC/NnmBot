package com.nnm.bot.warframe.runtime.rawdata.riven;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/** RivenLens 页面推荐接口中用于展示的协议字段。 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RivenLensGuidanceRawData(boolean ok, ProfileRawData result) {

    /** 上游实际应用的武器和武器类别。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ProfileRawData(String weapon, String family, String variant, boolean variantSpecific,
        String resolvedClass, String reviewedAt, GuidanceRawData guidance) {
    }

    /** 独立的正面、负面、协同和融合建议。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record GuidanceRawData(PositiveRawData positives, NegativeRawData negatives, List<SynergyRawData> synergies,
        SplicingRawData splicing) {
    }

    /** 正面分组有固定顺序，每组内部也保留原顺序。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PositiveRawData(@JsonProperty("S") List<StatRawData> preferred,
        @JsonProperty("A") List<StatRawData> useful, @JsonProperty("B") List<StatRawData> situational) {
    }

    /** 只读取适合保留的负词条。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record NegativeRawData(List<StatRawData> ideal, List<StatRawData> acceptable) {
    }

    /** 融合词条的建议区间及顺序。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SplicingRawData(List<StatRawData> top, List<StatRawData> strong, List<StatRawData> situational) {
    }

    /** 单个词条及站点提供的标签。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record StatRawData(String stat, String label) {
    }

    /** 站点直接维护的词条搭配。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SynergyRawData(String label, List<StatRawData> stats) {
    }
}
