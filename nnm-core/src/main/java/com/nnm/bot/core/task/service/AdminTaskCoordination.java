package com.nnm.bot.core.task.service;

import io.github.rdt.lock.DistributedLockManager;
import io.github.rdt.lock.LockKey;
import io.github.rdt.lock.RdtLock;
import jakarta.annotation.Resource;
import java.util.concurrent.Callable;
import java.util.function.Supplier;
import org.springframework.stereotype.Service;

/** 通过独立代理边界缩短任务预留时间，工作锁由实际执行线程持有。 */
@Service
public class AdminTaskCoordination {
    @Resource
    private DistributedLockManager distributedLockManager;

    /** taskType 是业务互斥分组，如世界状态刷新或某个版本下的数据集刷新，不是任务实例 ID。 */
    @RdtLock
    public <T> T reserve(String taskType, Supplier<T> reservation) {
        // 提交只锁住“查重 + 预留状态”；异步执行必须在自己的线程重新建立锁作用域。
        distributedLockManager.lock(LockKey.forResource(AdminTaskReservationLock.class, taskType));
        return reservation.get();
    }

    /**
     * 执行后台任务{@code Coordination}。
     *
     * @param taskType 任务类型
     * @param work 由当前流程调用的业务回调
     * @throws Exception 底层操作失败且无法在本层恢复
     */
    @RdtLock
    public void execute(String taskType, Callable<Void> work) throws Exception {
        // 同类型长任务串行，工作期间的进度更新可短暂获取独立的预留锁。
        // 锁覆盖同步 work.call()；不能在回调里只提交后台工作就立即返回。
        distributedLockManager.lock(LockKey.forResource(AdminTaskExecutionLock.class, taskType));
        work.call();
    }

    // 当前只在执行期间短暂获取预留锁；新增反向嵌套时须重新评估跨类型死锁风险。
    // RDT 以类的简单名作为资源类型，改名会改变跨实例共享锁键，必须让所有实例同步切换。
    static final class AdminTaskReservationLock {
        /** 此类型通过静态成员使用，无需创建实例。 */
        private AdminTaskReservationLock() {}
    }

    static final class AdminTaskExecutionLock {
        /** 此类型通过静态成员使用，无需创建实例。 */
        private AdminTaskExecutionLock() {}
    }
}
