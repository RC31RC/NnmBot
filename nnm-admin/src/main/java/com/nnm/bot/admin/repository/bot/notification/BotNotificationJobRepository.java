package com.nnm.bot.admin.repository.bot.notification;

import com.nnm.bot.admin.pojo.entity.bot.notification.BotNotificationJob;
import com.nnm.bot.admin.constant.bot.notification.BotNotificationConstants.JobStatus;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** 按状态、执行时间和所有者维护预约通知任务。 */
public interface BotNotificationJobRepository extends JpaRepository<BotNotificationJob, UUID> {
    /**
     * 按所有者标识查找{@code Top100}，并按创建时间降序排序。
     *
     * @param ownerId 所有者标识
     * @return 匹配到的机器人预约通知作业列表
     */
    List<BotNotificationJob> findTop100ByOwnerIdOrderByCreatedAtDesc(long ownerId);

    /** 只读取最早的待派发时间，避免空闲轮次加载通知内容和附件。 */
    @Query("select min(job.scheduledAt) from BotNotificationJob job where job.status = :status")
    Optional<Instant> earliestScheduledAt(
        @Param("status")
        JobStatus status);

    /**
     * 按状态与已调度时间不晚于查找{@code Top50}，并按已调度时间升序排序。
     *
     * @param status 状态
     * @param now 执行本操作使用的当前时刻
     * @return 匹配到的机器人预约通知作业列表
     */
    List<BotNotificationJob> findTop50ByStatusAndScheduledAtLessThanEqualOrderByScheduledAtAsc(JobStatus status,
        Instant now);

    /**
     * 按状态在集合中与更新时间{@code Before}查找{@code Top50}。
     *
     * @param statuses {@code statuses}
     * @param cutoff 本次操作使用的截止点
     * @return 匹配到的机器人预约通知作业列表
     */
    List<BotNotificationJob> findTop50ByStatusInAndUpdatedAtBefore(Collection<JobStatus> statuses, Instant cutoff);

    /**
     * 按所有者标识与状态在集合中统计机器人预约通知作业。
     *
     * @param ownerId 所有者标识
     * @param statuses {@code statuses}
     * @return 符合条件的记录条数
     */
    long countByOwnerIdAndStatusIn(long ownerId, Collection<JobStatus> statuses);

    /**
     * 锁定按主键。
     *
     * @param id 目标机器人预约通知作业的标识
     * @return 匹配到的结果，找不到时为空
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select job from BotNotificationJob job where job.id = :id")
    Optional<BotNotificationJob> lockById(@Param("id") UUID id);
}
