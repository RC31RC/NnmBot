package com.nnm.bot.admin.pojo.vo.system.notification;

import com.nnm.bot.admin.constant.AdminNoticeChannel;
import java.util.List;
import java.util.Map;

/** 每栏最近的提醒及该栏全部未关闭的可见条数。 */
public record AdminNoticeInboxVO(List<AdminNoticeVO> records, Map<AdminNoticeChannel, Integer> totals) {
}
