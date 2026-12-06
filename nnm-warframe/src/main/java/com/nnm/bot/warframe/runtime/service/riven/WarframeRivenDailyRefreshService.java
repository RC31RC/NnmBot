package com.nnm.bot.warframe.runtime.service.riven;

import io.github.rdt.schedule.TaskExecutionContext;
import io.github.rdt.schedule.TaskFailureException;
import io.github.rdt.schedule.TaskShard;

/** 按武器分片补齐 Redis 的当日紫卡资料。 */
public interface WarframeRivenDailyRefreshService {
    /**
     * 补齐分片中没有已发布结果的资料，已有结果可跨轮次复用。
     *
     * @param shard 当前分片
     * @param context RDT 认领上下文，在发起请求与发布结果时校验租约
     * @throws TaskFailureException 分片认领已失效而中止
     * @throws InterruptedException 关闭任务时中止限流等待
     */
    void fillMissing(TaskShard shard, TaskExecutionContext context) throws InterruptedException;

    /**
     * 刷新分片中尚未发布当日结果的资料，刷新期间保留上一轮结果。
     *
     * @param shard 当前分片
     * @param context RDT 认领上下文
     * @throws TaskFailureException 分片认领已失效
     * @throws InterruptedException 关闭任务时中止限流等待
     */
    void refreshDaily(TaskShard shard, TaskExecutionContext context) throws InterruptedException;

    /** @return Redis 中是否已有当日刷新轮次，供调度入口恢复分片 */
    boolean currentRoundStarted();
}
