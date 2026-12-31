package com.nnm.bot.warframe.runtime.rawdata.riven;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/** 仅绑定市场评分需要的武器身份与分档，跳过站点标签、组合文案和审核时间。 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RivenLensGuidanceRawData(boolean ok, ProfileRawData result) {

    /** 武器名与类别只在采集时校验，跨实例读取分档时只需族名和变体信息。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ProfileRawData(@JsonProperty(access = JsonProperty.Access.WRITE_ONLY) String weapon, String family,
        String variant, boolean variantSpecific,
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) String resolvedClass, GuidanceRawData guidance) {
    }

    /** 正面、负面和融合各自独立，缺少的分组不参与评分。 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record GuidanceRawData(PositiveRawData positives, NegativeRawData negatives, SplicingRawData splicing) {
    }

    /** 正面分组有固定顺序，每组内部也保留原顺序。 */
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PositiveRawData(@JsonProperty("S") List<StatRawData> preferred,
        @JsonProperty("A") List<StatRawData> useful, @JsonProperty("B") List<StatRawData> situational) {
    }

    /** 只读取适合保留的负词条。 */
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record NegativeRawData(List<StatRawData> ideal, List<StatRawData> acceptable) {
    }

    /** 融合词条的建议区间及顺序。 */
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SplicingRawData(List<StatRawData> top, List<StatRawData> strong, List<StatRawData> situational) {
    }

    /** 分档使用上游词条编码，显示名由本地词条库提供。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record StatRawData(String stat) {
    }
}
