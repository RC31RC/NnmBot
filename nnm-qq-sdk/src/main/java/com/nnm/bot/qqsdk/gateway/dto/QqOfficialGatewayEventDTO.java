package com.nnm.bot.qqsdk.gateway.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import java.util.List;

/** QQ Gateway 消息与群成员事件的已知字段；未知上游字段由协议边界忽略，原文另行保留。 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record QqOfficialGatewayEventDTO(String id, String content, String timestamp,
    @JsonProperty("group_openid") String groupOpenid, @JsonProperty("channel_id") String channelId,
    @JsonProperty("guild_id") String guildId, @JsonProperty("member_openid") String memberOpenid,
    @JsonProperty("member_name") String memberName, String nickname, @JsonProperty("member_role") String memberRole,
    String role, @JsonProperty("session_id") String sessionId,
    @JsonProperty("heartbeat_interval") Long heartbeatInterval, @JsonProperty("message_type") Integer messageType,
    AuthorDTO author, @JsonProperty("msg_elements") List<ReferencedMessageDTO> msgElements,
    @JsonProperty("message_scene") SceneDTO messageScene,
    @JsonProperty("message_reference") MessageReferenceDTO messageReference, List<AttachmentDTO> attachments,
    @JsonProperty("union_group_openid") String unionGroupOpenid, List<MentionDTO> mentions,
    @JsonProperty("ark_data") ArkDTO arkData) {
    /** 发送者在当前机器人及会话中的身份与角色。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record AuthorDTO(String id, @JsonProperty("user_openid") String userOpenid,
        @JsonProperty("member_openid") String memberOpenid, @JsonProperty("member_role") String memberRole,
        String username, String avatar, Boolean bot, @JsonProperty("union_openid") String unionOpenid,
        @JsonProperty("member_nickname") String memberNickname) {
    }

    /** 平台随当前消息返回的引用消息元素，可能继续包含嵌套引用。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ReferencedMessageDTO(@JsonProperty("msg_idx") String msgIdx, List<AttachmentDTO> attachments,
        @JsonProperty("message_type") Integer messageType, String content, @JsonProperty("ark_data") ArkDTO arkData,
        @JsonProperty("msg_elements") List<ReferencedMessageDTO> msgElements) {
    }

    /** 引用、互动等事件场景携带的来源和扩展参数。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SceneDTO(List<String> ext, String source) {
    }

    /** 指向平台原消息的标识，可用于频道消息查找。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record MessageReferenceDTO(@JsonProperty("message_id") String messageId) {
    }

    /** 消息附件的元数据，内容由调用方通过平台地址读取。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record AttachmentDTO(@JsonProperty("content_type") String contentType,
        @JsonProperty("mime_type") String mimeType, String mime, String filename,
        @JsonProperty("file_name") String fileName, String name, String url,
        @JsonProperty("download_url") String downloadUrl, String id, @JsonProperty("file_id") String fileId,
        String type, String size, @JsonProperty("file_size") String fileSize, String width, String height,
        @JsonProperty("voice_wav_url") String voiceWavUrl, @JsonProperty("asr_refer_text") String asrReferText) {
    }

    /** 群聊消息中提及的成员。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record MentionDTO(String id, String username, Boolean bot, String memberOpenid, String memberRole,
        Boolean isYou, String scope, String memberNickname) {
    }

    /** 由平台定义字段结构的 Ark 卡片。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record ArkDTO(String prompt, String arkType, String arkName, JsonNode fields) {
    }
}
