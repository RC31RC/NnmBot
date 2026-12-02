package com.nnm.bot.qqsdk.constant;

import java.util.Map;

/** 会话类型及其发消息和富媒体端点。 */
public enum QqOfficialChatType {
    C2C(QqOfficialApiEndpoint.USER_C2C_MESSAGES, "user_openid", QqOfficialApiEndpoint.USER_UPLOAD_PREPARE,
        QqOfficialApiEndpoint.USER_UPLOAD_PART_FINISH, "user_id", QqOfficialApiEndpoint.USER_FILES),
    GROUP(QqOfficialApiEndpoint.GROUP_MESSAGES, "group_openid", QqOfficialApiEndpoint.GROUP_UPLOAD_PREPARE,
        QqOfficialApiEndpoint.GROUP_UPLOAD_PART_FINISH, "group_id", QqOfficialApiEndpoint.GROUP_FILES),
    CHANNEL(QqOfficialApiEndpoint.CHANNEL_MESSAGE_POST, "channel_id", null, null, null, null),
    DIRECT(QqOfficialApiEndpoint.CHANNEL_DIRECT_MESSAGE_POST, "guild_id", null, null, null, null);

    private final QqOfficialApiEndpoint messageEndpoint;
    private final String targetParameter;
    private final QqOfficialApiEndpoint uploadPrepareEndpoint;
    private final QqOfficialApiEndpoint uploadConfirmEndpoint;
    private final String uploadTargetParameter;
    private final QqOfficialApiEndpoint mediaEndpoint;

    QqOfficialChatType(QqOfficialApiEndpoint messageEndpoint, String targetParameter,
        QqOfficialApiEndpoint uploadPrepareEndpoint, QqOfficialApiEndpoint uploadConfirmEndpoint,
        String uploadTargetParameter, QqOfficialApiEndpoint mediaEndpoint) {
        this.messageEndpoint = messageEndpoint;
        this.targetParameter = targetParameter;
        this.uploadPrepareEndpoint = uploadPrepareEndpoint;
        this.uploadConfirmEndpoint = uploadConfirmEndpoint;
        this.uploadTargetParameter = uploadTargetParameter;
        this.mediaEndpoint = mediaEndpoint;
    }

    public QqOfficialApiEndpoint messageEndpoint() {
        return messageEndpoint;
    }

    public QqOfficialApiEndpoint uploadPrepareEndpoint() {
        return uploadPrepareEndpoint;
    }

    public QqOfficialApiEndpoint uploadConfirmEndpoint() {
        return uploadConfirmEndpoint;
    }

    public QqOfficialApiEndpoint mediaEndpoint() {
        return mediaEndpoint;
    }

    /** 绑定该会话发送消息和引用媒体时的目标。 */
    public Map<String, String> target(String id) {
        return Map.of(targetParameter, id);
    }

    /** 绑定分片申请及确认端点的目标。 */
    public Map<String, String> uploadTarget(String id) {
        if (!supportsMedia())
            throw new IllegalArgumentException("该会话不支持分片上传");
        return Map.of(uploadTargetParameter, id);
    }

    public boolean supportsMedia() {
        return mediaEndpoint != null;
    }
}
