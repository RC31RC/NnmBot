package com.nnm.bot.warframe.runtime.service.riven;

import io.github.rdt.schedule.TaskExecutionContext;
import io.github.rdt.schedule.TaskFailureException;
import io.github.rdt.schedule.TaskShard;

/** 按武器分片补齐 Redis 的当日紫卡资料。 */
public interface WarframeRivenDailyRefreshService {
    /**
     * 刷新分片中尚未发布当日结果的资料，刷新期间保留上一轮结果。
     *
     * @param shard 当前分片
     * @param context RDT 认领上下文
     * @throws TaskFailureException 分片认领已失效
     * @throws InterruptedException 关闭任务时中止限流等待
     */
    void refreshCurrentResults(TaskShard shard, TaskExecutionContext context) throws InterruptedException;
}
