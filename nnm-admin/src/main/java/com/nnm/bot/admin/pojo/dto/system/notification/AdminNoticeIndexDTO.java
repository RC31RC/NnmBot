package com.nnm.bot.admin.pojo.dto.system.notification;

/** 收件箱分栏、权限过滤和分页仅需的索引字段，不读取正文。 */
public record AdminNoticeIndexDTO(String id, String requiredPermission, String taskId, String taskType,
    String taskStatus, String previewId) {
}
