package com.nnm.bot.admin.pojo.vo.system;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** 单实例只读快照。计数从进程启动累计，容量单位为条数或字节，时间单位为毫秒。 */
public record PerformanceVO(Instant sampledAt, long uptimeMs, String instance, Boolean paused, List<String> reasons,
    Map<String, Double> resources, Map<String, Long> events, List<StageVO> stages, List<PoolVO> pools,
    List<HostVO> hosts) {

    /** 累计均值与近期分位值；没有窗口样本时分位值为空。 */
    public record StageVO(String stage, long count, double mean, Double p50, Double p95, Double p99) {
    }

    /** 有界平台线程池的实时占用。 */
    public record PoolVO(String name, int active, int workers, int queued, int capacity) {
    }

    /** 只按主机聚合，不暴露 URL、查询参数及响应内容。 */
    public record HostVO(String host, long count, long failed, long throttled, double mean) {
    }
}
