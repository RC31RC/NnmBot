package com.nnm.bot.warframe.runtime.rawdata.arbitration;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.util.List;

/** 只接收统计所需的战绩字段，不读取玩家、队伍和截图。 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ArbitrationLeaderboardRawData(Integer total, List<RunRawData> rows) {
    /** 排行榜序号用来核对分页连续性，战绩 ID 才是去重键。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RunRawData(String id, Integer rank, String nodeId, Integer durationSec, BigDecimal perHour) {
    }

    /** 日历只覆盖近期，不能把未列出的旧日期当成零场。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record CalendarRawData(String today, String first, List<DayRawData> days) {
    }

    /** 日期及当日场数。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record DayRawData(@JsonProperty("d") String day, @JsonProperty("n") Integer count) {
    }
}
