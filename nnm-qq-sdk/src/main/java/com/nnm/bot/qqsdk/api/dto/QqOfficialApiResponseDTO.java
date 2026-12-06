package com.nnm.bot.qqsdk.api.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/** QQ 官方 HTTP 端点中已知的响应合同；未知的上游新增字段不影响现有协议。 */
public final class QqOfficialApiResponseDTO {
    /** 此类型通过静态成员使用，无需创建实例。 */
    private QqOfficialApiResponseDTO() {}

    /** Gateway 握手使用的 WebSocket 地址。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record GatewayDTO(String url) {
    }

    /** 一次 Markdown 图片上传的任务标识与签名 PUT 地址。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ImagePrepareDTO(@JsonProperty("upload_id") String uploadId,
        @JsonProperty("presigned_url") String presignedUrl) {
    }

    /** 已确认图片的清理标识与 Markdown 可引用地址。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ImageCompleteDTO(@JsonProperty("image_id") String imageId, String url) {
    }

    /** 文件分片任务，包含默认分片字节数和每片实际上传地址。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record FilePrepareDTO(@JsonProperty("upload_id") String uploadId, @JsonProperty("block_size") Long blockSize,
        List<FilePartDTO> parts, @JsonProperty("upload_config") FileUploadConfigDTO uploadConfig) {
    }

    /** 平台对当前上传任务下发的并发度和重试设置。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record FileUploadConfigDTO(Integer concurrency, @JsonProperty("retry_timeout") Integer retryTimeout,
        @JsonProperty("retry_delay") Integer retryDelay) {
    }

    /** 单个签名分片，确认时使用平台给出的 index。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record FilePartDTO(Integer index, @JsonProperty("presigned_url") String presignedUrl,
        @JsonProperty("block_size") Long blockSize) {
    }

    /** 富媒体提交结果，file_info 供发送消息使用，ttl 以秒计，0 表示长期有效。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record FileUploadDTO(@JsonProperty("file_info") String fileInfo, Long ttl,
        @JsonProperty("file_uuid") String fileUuid, String id, @JsonProperty("raw_url") String rawUrl) {
    }

    /** 消息提交回执，包含平台消息 ID 及可选引用信息。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record MessageDTO(String id, @JsonAlias("err_code") Integer code, String timestamp,
        @JsonProperty("ext_info") MessageExtInfoDTO extInfo, @JsonProperty("remain_msg_len") Integer remainMsgLen) {
    }

    /** 消息的引用索引。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record MessageExtInfoDTO(@JsonProperty("ref_idx") String refIdx) {
    }
}
