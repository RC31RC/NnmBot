package com.nnm.bot.admin.repository.system;

import com.nnm.bot.admin.pojo.entity.system.AdminNotice;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** 查询管理端站内通知及其可见时间范围。 */
public interface AdminNoticeRepository extends JpaRepository<AdminNotice, String> {
    /**
     * 按收件人标识与截止时间晚于指定时刻查找{@code Top100}，并按创建时间降序排序。
     *
     * @param recipientId 收件人标识
     * @param now 执行本操作使用的当前时刻
     * @return 匹配到的后台通知列表
     */
    List<AdminNotice> findTop100ByRecipientIdAndExpiresAtAfterOrderByCreatedAtDesc(Long recipientId, Instant now);

    /**
     * 按收件人标识与截止时间晚于指定时刻查找后台通知，并按创建时间降序排序。
     *
     * @param recipientId 收件人标识
     * @param now 执行本操作使用的当前时刻
     * @return 匹配到的后台通知列表
     */
    List<AdminNotice> findByRecipientIdAndExpiresAtAfterOrderByCreatedAtDesc(Long recipientId, Instant now);

    /**
     * 按收件人标识与截止时间晚于指定时刻查找后台通知。
     *
     * @param recipientId 收件人标识
     * @param now 执行本操作使用的当前时刻
     * @return 匹配到的后台通知列表
     */
    List<AdminNotice> findByRecipientIdAndExpiresAtAfter(Long recipientId, Instant now);

    /**
     * 按标识与收件人标识删除后台通知。
     *
     * @param id 目标后台通知的标识
     * @param recipientId 收件人标识
     * @return {@code delete}按主键与收件人标识
     */
    long deleteByIdAndRecipientId(String id, Long recipientId);

    /**
     * 按收件人标识删除后台通知。
     *
     * @param recipientId 收件人标识
     * @return {@code delete}按收件人标识
     */
    long deleteByRecipientId(Long recipientId);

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
