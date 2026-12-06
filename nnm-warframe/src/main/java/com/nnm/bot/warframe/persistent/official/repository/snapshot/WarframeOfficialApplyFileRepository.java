package com.nnm.bot.warframe.persistent.official.repository.snapshot;

import com.nnm.bot.warframe.persistent.official.pojo.entity.snapshot.WarframeOfficialApplyFile;
import jakarta.persistence.LockModeType;
import com.nnm.bot.warframe.persistent.official.constant.OfficialDataConstants;
import jakarta.persistence.QueryHint;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.domain.Pageable;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** 数据库工作项认领；行锁保证同一文件只被一个实例执行。 */
public interface WarframeOfficialApplyFileRepository extends JpaRepository<WarframeOfficialApplyFile, UUID> {
    // 候选列表不加锁：LIMIT 1 加 SKIP LOCKED 在部分数据库上会跳过第一个已锁项后返回空集。
    /**
     * 查找{@code Claimable}标识集合。
     *
     * @param applying {@code applying}
     * @param ready {@code ready}
     * @param running 运行中
     * @param now 执行本操作使用的当前时刻
     * @param page 分页和排序参数
     * @return 匹配到的{@code UUID}列表
     */
    @Query("""
        select f.id from WarframeOfficialApplyFile f
        where f.batchId in (select b.id from WarframeOfficialImportBatch b
            where b.status = :applying and b.applyPlanJson is not null)
        and ((f.status = :ready and (f.leaseUntil is null or f.leaseUntil <= :now))
          or (f.status = :running and f.leaseUntil <= :now))
        order by f.updatedAt, f.id
        """)
    List<UUID> findClaimableIds(@Param("applying") String applying, @Param("ready") String ready,
        @Param("running") String running, @Param("now") Instant now, Pageable page);

    /** 单行跳锁再复核状态，不占用同批次的其他工作项。 */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout",
        value = OfficialDataConstants.APPLY_SKIP_LOCKED_HINT))
    @Query("select f from WarframeOfficialApplyFile f where f.id = :id")
    Optional<WarframeOfficialApplyFile> tryLockById(@Param("id") UUID id);

    /**
     * 锁定按主键。
     *
     * @param id 目标Warframe官方采纳文件的标识
     * @return 匹配到的结果，找不到时为空
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from WarframeOfficialApplyFile f where f.id = :id")
    Optional<WarframeOfficialApplyFile> lockById(@Param("id") UUID id);

    /**
     * 按批次标识查找Warframe官方采纳文件。
     *
     * @param batchId 批次标识
     * @return 匹配到的Warframe官方采纳文件列表
     */
    List<WarframeOfficialApplyFile> findAllByBatchId(String batchId);

    /**
     * 删除指定批次的全部文件审批工作项。
     *
     * @param batchId 待删除批次标识。
     */
    void deleteAllByBatchId(String batchId);

    /**
     * 按批次标识与状态检查是否存在Warframe官方采纳文件。
     *
     * @param batchId 批次标识
     * @param status 状态
     * @return 检查通过时返回 true
     */
    boolean existsByBatchIdAndStatus(String batchId, String status);
}
