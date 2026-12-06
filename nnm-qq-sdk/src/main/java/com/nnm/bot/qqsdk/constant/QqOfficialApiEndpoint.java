package com.nnm.bot.qqsdk.constant;

/**
 * QQ 官方文档当前列出的服务端接口目录。
 *
 * <p>
 * 接口的请求体和响应体由调用方使用自己的 DTO 绑定，SDK 负责方法、路径、认证和 HTTP 传输。
 * </p>
 */
public enum QqOfficialApiEndpoint {
    USER_C2C_STREAM_MESSAGES(QqOfficialHttpMethod.POST, "/v2/users/{user_openid}/stream_messages"),
    USER_C2C_MESSAGES(QqOfficialHttpMethod.POST, "/v2/users/{user_openid}/messages"),
    USER_C2C_MESSAGE_DELETE(QqOfficialHttpMethod.DELETE, "/v2/users/{user_openid}/messages/{message_id}"),
    GROUP_MESSAGES(QqOfficialHttpMethod.POST, "/v2/groups/{group_openid}/messages"),
    GROUP_MESSAGE_DELETE(QqOfficialHttpMethod.DELETE, "/v2/groups/{group_openid}/messages/{message_id}"),
    USER_FILES(QqOfficialHttpMethod.POST, "/v2/users/{user_openid}/files"),
    GROUP_FILES(QqOfficialHttpMethod.POST, "/v2/groups/{group_openid}/files"),
    USER_UPLOAD_PREPARE(QqOfficialHttpMethod.POST, "/v2/users/{user_id}/upload_prepare"),
    GROUP_UPLOAD_PREPARE(QqOfficialHttpMethod.POST, "/v2/groups/{group_id}/upload_prepare"),
    USER_UPLOAD_PART_FINISH(QqOfficialHttpMethod.POST, "/v2/users/{user_id}/upload_part_finish"),
    GROUP_UPLOAD_PART_FINISH(QqOfficialHttpMethod.POST, "/v2/groups/{group_id}/upload_part_finish"),
    MENU_GET(QqOfficialHttpMethod.GET, "/v2/menu"), MENU_PUT(QqOfficialHttpMethod.PUT, "/v2/menu"),
    PANELS_GET(QqOfficialHttpMethod.GET, "/v2/panels"), PANELS_POST(QqOfficialHttpMethod.POST, "/v2/panels"),
    PANEL_GET(QqOfficialHttpMethod.GET, "/v2/panels/{panel_id}"),
    PANEL_PUT(QqOfficialHttpMethod.PUT, "/v2/panels/{panel_id}"),
    PANEL_DELETE(QqOfficialHttpMethod.DELETE, "/v2/panels/{panel_id}"),
    PANEL_TARGET_PUT(QqOfficialHttpMethod.PUT, "/v2/panels/{panel_id}/target"),
    INTERACTION_PUT(QqOfficialHttpMethod.PUT, "/interactions/{interaction_id}"),
    GUILD_GET(QqOfficialHttpMethod.GET, "/guilds/{guild_id}"),
    GUILD_CHANNELS_GET(QqOfficialHttpMethod.GET, "/guilds/{guild_id}/channels"),
    GUILD_CHANNELS_POST(QqOfficialHttpMethod.POST, "/guilds/{guild_id}/channels"),
    CHANNEL_GET(QqOfficialHttpMethod.GET, "/channels/{channel_id}"),
    CHANNEL_PATCH(QqOfficialHttpMethod.PATCH, "/channels/{channel_id}"),
    CHANNEL_DELETE(QqOfficialHttpMethod.DELETE, "/channels/{channel_id}"),
    CURRENT_USER_GET(QqOfficialHttpMethod.GET, "/users/@me"),
    CURRENT_USER_GUILDS_GET(QqOfficialHttpMethod.GET, "/users/@me/guilds"),
    GATEWAY_GET(QqOfficialHttpMethod.GET, "/gateway"),
    GENERATE_URL_LINK(QqOfficialHttpMethod.POST, "/v2/generate_url_link"),
    USER_INFO_GET(QqOfficialHttpMethod.GET, "/v2/users/{user_openid}/info"),
    GROUP_INFO_GET(QqOfficialHttpMethod.GET, "/v2/groups/{group_openid}/info"),
    GROUP_BOT_STATE_GET(QqOfficialHttpMethod.GET, "/v2/groups/{group_openid}/bot_state"),
    GROUP_MEMBERS_GET(QqOfficialHttpMethod.GET, "/v2/groups/{group_openid}/members"),
    GROUP_MEMBER_GET(QqOfficialHttpMethod.GET, "/v2/groups/{group_openid}/members/{member_openid}"),
    GROUP_BATCH_REMOVE_MEMBERS(QqOfficialHttpMethod.POST, "/v2/groups/{group_openid}/batch_remove_members"),
    GROUP_JOIN_REQUESTS_GET(QqOfficialHttpMethod.GET, "/v2/groups/{group_openid}/join_request_list"),
    GROUP_APPROVE_JOIN_REQUEST(QqOfficialHttpMethod.POST,
        "/v2/groups/{group_openid}/approval_join_request/{member_openid}"),
    GROUP_JOIN_APPROVAL_STRATEGY_POST(QqOfficialHttpMethod.POST, "/v2/groups/join_approval_strategy"),
    GROUP_JOIN_APPROVAL_STRATEGIES_GET(QqOfficialHttpMethod.GET, "/v2/groups/join_approval_strategy"),
    GROUP_JOIN_APPROVAL_STRATEGY_PATCH(QqOfficialHttpMethod.PATCH, "/v2/groups/join_approval_strategy/{strategy_id}"),
    GROUP_JOIN_APPROVAL_STRATEGY_DELETE(QqOfficialHttpMethod.DELETE, "/v2/groups/join_approval_strategy/{strategy_id}"),
    GROUP_JOIN_APPROVAL_STRATEGY_EXECUTE(QqOfficialHttpMethod.POST,
        "/v2/groups/join_approval_strategy/{strategy_id}/execute"),
    GROUP_JOIN_APPROVAL_STRATEGY_WHITELIST(QqOfficialHttpMethod.POST,
        "/v2/groups/join_approval_strategy/{strategy_id}/whitelist_users"),
    GROUP_MEMBER_BLACKLIST_GET(QqOfficialHttpMethod.GET, "/v2/groups/{group_openid}/member_blacklist"),
    GROUP_MEMBER_BLACKLIST_POST(QqOfficialHttpMethod.POST, "/v2/groups/{group_openid}/member_blacklist"),
    GROUP_RESTRICT_CHAT_SETTING_GET(QqOfficialHttpMethod.GET, "/v2/groups/{group_openid}/restrict_chat_setting"),
    GROUP_RESTRICT_CHAT_SETTING_POST(QqOfficialHttpMethod.POST, "/v2/groups/{group_openid}/restrict_chat_setting"),

    // NnmBot 现用的频道消息及 Markdown 素材能力，单独保留其协议路径。
    CHANNEL_MESSAGE_GET(QqOfficialHttpMethod.GET, "/channels/{channel_id}/messages/{message_id}"),
    CHANNEL_MESSAGE_POST(QqOfficialHttpMethod.POST, "/channels/{channel_id}/messages"),
    CHANNEL_DIRECT_MESSAGE_POST(QqOfficialHttpMethod.POST, "/dms/{guild_id}/messages"),
    MARKDOWN_IMAGE_PREPARE(QqOfficialHttpMethod.POST, "/v2/media-images/prepare"),
    MARKDOWN_IMAGE_COMPLETE(QqOfficialHttpMethod.POST, "/v2/media-images/complete"),
    MARKDOWN_IMAGE_DELETE(QqOfficialHttpMethod.DELETE, "/v2/media-images/{image_id}/delete");

    private final QqOfficialHttpMethod method;
    private final String pathTemplate;

    /**
     * 初始化QQ 官方API端点持有的状态与依赖。
     *
     * @param method 方法
     * @param pathTemplate 路径模板
     */
    QqOfficialApiEndpoint(QqOfficialHttpMethod method, String pathTemplate) {
        this.method = method;
        this.pathTemplate = pathTemplate;
    }

    /**
     * 返回方法。
     *
     * @return QQ 官方HTTP方法
     */
    public QqOfficialHttpMethod method() {
        return method;
    }

    /**
     * 返回用于展开路径参数的 QQ 接口模板。
     *
     * @return 路径模板文本
     */
    public String pathTemplate() {
        return pathTemplate;
    }
}
