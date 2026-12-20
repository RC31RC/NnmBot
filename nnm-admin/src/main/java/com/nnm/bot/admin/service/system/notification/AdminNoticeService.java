package com.nnm.bot.admin.service.system.notification;

import com.nnm.bot.admin.constant.AdminNoticeChannel;
import com.nnm.bot.admin.pojo.dto.system.notification.AdminNoticePublishDTO;
import com.nnm.bot.admin.pojo.query.system.notification.AdminNoticeQuery;
import com.nnm.bot.admin.pojo.vo.system.notification.AdminNoticeInboxVO;
import com.nnm.bot.admin.pojo.vo.system.notification.AdminNoticeVO;
import com.nnm.bot.common.response.PageResult;
import java.time.Instant;

/** 管理端通知查询、发布及独立于浏览器的删除。 */
public interface AdminNoticeService {
    /**
     * 查询用户当前未关闭的通知。
     *
     * @param userId 用户主键
     * @return 每栏最近提醒及总数
     */
    AdminNoticeInboxVO list(long userId);

    /**
     * 分页查询用户可见的历史通知。
     *
     * @param userId 用户主键
     * @param query 栏目和分页位置
     * @return 历史通知分页结果
     */
    PageResult<AdminNoticeVO> history(long userId, AdminNoticeQuery query);

    /**
     * 发布管理端通知。
     *
     * @param publisherId 发布人主键
     * @param adminNoticePublishDTO 通知内容和目标范围
     */
    void publish(long publisherId, AdminNoticePublishDTO adminNoticePublishDTO);

    /**
     * 关闭用户的一条通知。
     *
     * @param userId 用户主键
     * @param id 通知标识
     */
    void dismiss(long userId, String id);

    /**
     * 关闭用户指定栏目内的全部可见提醒。
     *
     * @param userId 用户主键
     * @param channel 收件箱栏目
     */
    void dismissAll(long userId, AdminNoticeChannel channel);

    /**
     * 清理指定时刻之前已过期的通知。
     *
     * @param now 清理基准时刻
     */
    void cleanup(Instant now);
}
