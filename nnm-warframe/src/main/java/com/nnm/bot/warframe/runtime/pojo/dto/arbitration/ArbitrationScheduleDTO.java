package com.nnm.bot.warframe.runtime.pojo.dto.arbitration;

import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

/**
 * 供仲裁命令和模板消费的查询结果；提示随本次查询重新计算，不随窗口缓存冻结。
 *
 * @param entries 按开始时刻排序并应用视图数量上限的已采纳排期
 * @param notice 数据陈旧、空排期与时段缺口说明，正常时为空
 * @param fetchedAt 查询窗口内最早的存档更新时间；当前采纳入口记录采纳时刻，空窗口为 null
 * @param zone 自然日筛选和展示采用的配置时区
 * @param evaluatedAt 本次查询时钟，用于标注当前任务
 * @param ratingsAvailable 本次查询是否已有整批发布的战绩统计，区分等待采集和没有匹配任务
 */
public record ArbitrationScheduleDTO(List<ArbitrationScheduleEntryDTO> entries, String notice, Instant fetchedAt,
    ZoneId zone, Instant evaluatedAt, boolean ratingsAvailable) {
    /**
     * 防止调用者修改结果列表并影响复用该投影的其他查询。
     *
     * @param entries 条目集合。
     * @param notice 提示。
     * @param fetchedAt 拉取时间时刻。
     * @param zone 时区。
     */
    public ArbitrationScheduleDTO {
        entries = List.copyOf(entries);
    }
}
