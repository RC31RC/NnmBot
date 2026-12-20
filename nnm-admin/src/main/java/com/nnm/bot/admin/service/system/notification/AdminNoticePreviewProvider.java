package com.nnm.bot.admin.service.system.notification;

import java.util.Set;

/** 由预览所属模块核实审核状态，站内消息不保存重复的状态副本。 */
public interface AdminNoticePreviewProvider {
    /** 批量返回候选预览中尚未过期且仍待审核的标识。 */
    Set<String> pendingPreviewIds(Set<String> previewIds);
}
