package com.nnm.bot.warframe.persistent.official.repository.snapshot;

import com.nnm.bot.warframe.persistent.official.pojo.dto.snapshot.WarframeOfficialConflictBatchDTO;
import com.nnm.bot.warframe.persistent.official.pojo.entity.snapshot.WarframeOfficialImportBatch;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WarframeOfficialImportBatchRepository extends JpaRepository<WarframeOfficialImportBatch, String> {
    /** 站内待办批量核实候选批次，只读取状态和期限均有效的标识。 */
    @Query("select b.id from WarframeOfficialImportBatch b where b.id in :ids and b.status = :status and b.expiresAt > :now")
    Set<String> findActiveIds(Collection<String> ids, String status, Instant now);

    /**
     * 按批次标识获取带写锁的官方资料导入批次。
     *
     * @param id 目标Warframe官方资料导入批次的标识
     * @return 匹配到的结果，找不到时为空
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from WarframeOfficialImportBatch b where b.id = :id")
    Optional<WarframeOfficialImportBatch> lockById(@Param("id") String id);

    /**
     * 按状态与采纳方案JSON{@code Is}空值查找Warframe官方资料导入批次，并按创建时间升序排序。
     *
     * @param status 状态
     * @return 匹配到的Warframe官方资料导入批次列表
     */
    List<WarframeOfficialImportBatch> findAllByStatusAndApplyPlanJsonIsNullOrderByCreatedAtAsc(String status);

    /**
     * 查询是否仍有某种持久化批次状态。
     *
     * @param status 批次状态。
     * @return 是否有符合状态的批次。
     */
    boolean existsByStatus(String status);

    /**
     * 查询仍在运行的审核批次供后台显示。
     *
     * @param status 批次状态。
     * @return 按创建时间倒序排列的审核批次。
     */
    List<WarframeOfficialImportBatch> findAllByStatusOrderByCreatedAtDesc(String status);

    /**
     * 查询超过心跳 TTL 的采纳批次，恢复时还会再次复核锁与时间。
     *
     * @param status 批次状态。
     * @param cutoff 最后心跳截止时间。
     * @return 可能中断的采纳批次。
     */
    List<WarframeOfficialImportBatch> findAllByStatusAndApplyingAtBefore(String status, Instant cutoff);

    /**
     * 按状态与截止时间晚于指定时刻查找Warframe官方资料导入批次，并按创建时间降序排序。
     *
     * @param status 状态
     * @param now 执行本操作使用的当前时刻
     * @return 匹配到的Warframe官方资料导入批次列表
     */
    List<WarframeOfficialImportBatch> findAllByStatusAndExpiresAtAfterOrderByCreatedAtDesc(String status, Instant now);

    /**
     * 只读取仍可能影响准入的状态投影，不装载审核大字段。
     *
     * @param statuses 待审、采纳中和可重试状态。
     * @return 轻量准入候选。
     */
    List<WarframeOfficialConflictBatchDTO> findAllProjectedByStatusIn(Collection<String> statuses);
}
