package com.nnm.bot.warframe.runtime.service.arbitration;

/** 集群单实例执行的战绩采集，不参与实时排期查询。 */
public interface WarframeArbitrationRatingService {
    /** 补齐完整自然日并发布一次统计结果。取消时仅保留已完成日和上一轮结果。 */
    void refresh() throws InterruptedException;
}
