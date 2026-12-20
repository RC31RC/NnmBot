package com.nnm.bot.admin.repository.system;

import com.nnm.bot.admin.pojo.dto.system.notification.AdminNoticeIndexDTO;
import com.nnm.bot.admin.pojo.entity.system.AdminNotice;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/** 查询管理端站内通知及其可见时间范围。 */
public interface AdminNoticeRepository extends JpaRepository<AdminNotice, String> {
    /** 查询当前收件人的有效提醒索引，同一创建时刻按主键稳定排序。 */
    List<AdminNoticeIndexDTO> findAllProjectedByRecipientIdAndExpiresAtAfterOrderByCreatedAtDescIdDesc(Long recipientId,
        Instant now);

    /**
     * 按标识与收件人标识删除后台通知。
     *
     * @param id 目标后台通知的标识
     * @param recipientId 收件人标识
     * @return {@code delete}按主键与收件人标识
     */
    long deleteByIdAndRecipientId(String id, Long recipientId);

    /** 只关闭服务层确认属于当前栏目的提醒，并再次限制收件人。 */
    @Modifying
    @Query("delete from AdminNotice n where n.recipientId = :recipientId and n.id in :ids")
    void deleteRecipientNotices(long recipientId, Collection<String> ids);

    /**
     * 按截止时间{@code Before}删除后台通知。
     *
     * @param now 执行本操作使用的当前时刻
     * @return {@code delete}按截止时间{@code Before}
     */
    long deleteByExpiresAtBefore(Instant now);

    /** 一次检查本次任务所有接收人的投递来源，避免按人查重。 */
    @Query("select n.sourceKey from AdminNotice n where n.sourceKey in :sourceKeys")
    Set<String> findDeliveredSourceKeys(Collection<String> sourceKeys);
}
