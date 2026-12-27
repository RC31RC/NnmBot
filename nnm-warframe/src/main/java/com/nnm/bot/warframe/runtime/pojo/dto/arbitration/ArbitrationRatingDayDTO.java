package com.nnm.bot.warframe.runtime.pojo.dto.arbitration;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** 已核对完整的单个比赛日。checkedOn 是采集日，用于同一轮断点续采。 */
public record ArbitrationRatingDayDTO(LocalDate day, LocalDate checkedOn, List<SampleDTO> samples) {
    /** 不允许使用未结束的日期或缺失的列表作为可恢复的断点。 */
    public ArbitrationRatingDayDTO {
        if (day == null || checkedOn == null || !day.isBefore(checkedOn))
            throw new IllegalArgumentException("仲裁战绩日期无效");
        samples = List.copyOf(samples);
    }

    /** Redis 只保留稳定战绩标识、星图键和来源提供的每小时收益。 */
    public record SampleDTO(UUID id, String nodeId, BigDecimal perHour) {
        /** 同时核对榜单输入和 Redis 恢复值，保留合法零收益。 */
        public SampleDTO {
            if (id == null || nodeId == null || nodeId.isBlank() || nodeId.length() > 100 || perHour == null
                || perHour.signum() < 0 || perHour.scale() < -6 || perHour.scale() > 12
                || perHour.precision() - perHour.scale() > 9)
                throw new IllegalArgumentException("仲裁战绩节点或收益无效");
        }
    }
}
