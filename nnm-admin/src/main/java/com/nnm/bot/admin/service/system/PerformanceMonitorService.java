package com.nnm.bot.admin.service.system;

import com.nnm.bot.admin.pojo.vo.system.PerformanceClusterVO;

/** 汇总同一 RDT 命名空间下的应用实例指标。 */
public interface PerformanceMonitorService {
    /** 从本地仪表采集并发布当前实例的短期快照。 */
    void publish();

    /** 读取监控快照，共享缓存不可用时降级为本机。 */
    PerformanceClusterVO cluster();
}
