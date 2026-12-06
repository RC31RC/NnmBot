package com.nnm.bot.qqsdk.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import java.util.List;

/** 消息、键盘、富媒体和签名上传的请求模型。 */
public final class QqOfficialApiRequestDTO {
    /** 此类型通过静态成员使用，无需创建实例。 */
    private QqOfficialApiRequestDTO() {}

    /** 申请 Markdown 图片的签名上传地址。 */
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record ImagePrepareDTO(String fileName, long fileSize, String contentType, String md5, String sha1) {
    }

    /** 确认已上传 Markdown 图片的摘要。 */
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record ImageCompleteDTO(String uploadId, String md5) {
    }

    /** 申请富媒体文件的分片计划。 */
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record FilePrepareDTO(int fileType, String fileSize, String fileName, String md5, String sha1,
        @JsonProperty("md5_10m") String md5First10m) {
    }

    /** 通知平台指定分片已上传。 */
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record FilePartFinishDTO(String uploadId, int partIndex, String blockSize, String md5) {
    }

    /** 富媒体可通过签名上传 ID、URL 或平台支持的 Base64 文件内容创建。 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record FileUploadDTO(int fileType, String uploadId, String fileName, boolean srvSendMsg, String url,
        String fileData) {
    }

    /** 新建一条单聊、群聊或频道消息。 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record MessageDTO(String content, Integer msgType, Integer msgSeq, String msgId, MarkdownDTO markdown,
        MediaDTO media, KeyboardDTO keyboard, String eventId, MessageReferenceDTO messageReference, Boolean isWakeup,
        MessageCardDTO card, InputNotifyDTO inputNotify) {
    }

    /** C2C 流式消息的一次增量或结束。 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record StreamMessageDTO(String inputMode, Integer inputState, Integer index, String contentType,
        String contentRaw, String eventId, String msgId, String streamMsgId, Integer msgSeq, Boolean isWakeup) {
    }

    /** 直接 Markdown 或已获准的模板。 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record MarkdownDTO(String content, String customTemplateId, List<MarkdownParamDTO> params,
        Boolean forceVerifyImageResource, Integer templateId) {
    }

    /** Markdown 模板参数。 */
    public record MarkdownParamDTO(String key, List<String> values) {
    }

    /** 已上传的 QQ 媒体引用。 */
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record MediaDTO(String fileInfo) {
    }

    /** 引用发送目标内已有消息。 */
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record MessageReferenceDTO(String messageId) {
    }

    /** 卡片类型及其平台定义的动态内容。 */
    public record MessageCardDTO(String type, JsonNode content) {
    }

    /** 单聊输入状态和展示时间，单位为秒。 */
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record InputNotifyDTO(Integer inputType, Integer inputSecond) {
    }

    /** QQ 键盘模板标识或自定义按钮内容。 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record KeyboardDTO(String id, KeyboardContentDTO content) {
    }

    /** 键盘按行排布。 */
    public record KeyboardContentDTO(List<KeyboardRowDTO> rows) {
    }

    /** 同行的按钮定义。 */
    public record KeyboardRowDTO(List<KeyboardButtonDTO> buttons) {
    }

    /** 按钮外观、动作和可选按钮组。 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record KeyboardButtonDTO(String id, KeyboardRenderDTO renderData, KeyboardActionDTO action, String groupId) {
    }

    /** 按钮点击前后的文字和样式。 */
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record KeyboardRenderDTO(String label, String visitedLabel, int style) {
    }

    /** 点击按钮后的交互方式及权限。 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record KeyboardActionDTO(int type, String data, Boolean enter, KeyboardPermissionDTO permission,
        Integer clickLimit, String unsupportTips, Boolean reply, Integer anchor, ModalDTO modal) {
    }

    /** 可执行操作的指定用户或角色。 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record KeyboardPermissionDTO(int type, List<String> specifyUserIds, List<String> specifyRoleIds) {
    }

    /** 平台按钮需要的二次确认弹窗。 */
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record ModalDTO(String content, String confirmText, String cancelText) {
    }
}
