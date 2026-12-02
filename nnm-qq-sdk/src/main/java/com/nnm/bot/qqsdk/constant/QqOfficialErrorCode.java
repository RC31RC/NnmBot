package com.nnm.bot.qqsdk.constant;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** QQ 官方接口及文件交付的稳定错误码，不回显上游响应或文件名。 */
@Getter
@RequiredArgsConstructor
public enum QqOfficialErrorCode {
    GATEWAY_URL_MISSING(502801, "QQ 官方机器人 Gateway 响应缺少 url", 502),
    BUTTON_MARKDOWN_REQUIRED(422801, "QQ 按钮消息需要 Markdown 正文", 422),
    IMAGE_TEMPLATE_UNSUPPORTED(422802, "QQ 图片不能与自定义 Markdown 模板组合", 422),
    MARKDOWN_IMAGE_FORMAT_UNSUPPORTED(500801, "QQ Markdown 不支持图片格式", 500),
    MARKDOWN_IMAGE_READ_FAILED(500802, "读取 QQ Markdown 图片失败", 500),
    MARKDOWN_UPLOAD_URL_INVALID(502807, "QQ Markdown 素材上传地址无效", 502),
    MARKDOWN_UPLOAD_FAILED(500803, "QQ Markdown 图片上传失败", 500),
    MARKDOWN_UPLOAD_DIGEST_INVALID(502808, "QQ Markdown 图片上传摘要不匹配", 502),
    MARKDOWN_IMAGE_REFERENCE_INVALID(502809, "QQ Markdown 图片素材引用无效", 502),
    MARKDOWN_IMAGE_CLEANUP_FAILED(500804, "清理 QQ Markdown 图片素材失败", 500),
    FILE_SIZE_READ_FAILED(500805, "读取 QQ 官方机器人待发送文件大小失败", 500), FILE_TOO_LARGE(413801, "QQ 官方机器人文件超过大小限制", 413),
    FILE_READ_FAILED(500806, "读取 QQ 官方机器人待发送文件失败", 500), FILE_PARTS_MISSING(502810, "QQ 官方机器人预上传响应缺少有效分片信息", 502),
    FILE_PART_INVALID(502811, "QQ 官方机器人分片响应无效", 502), FILE_PART_READ_EARLY(500807, "QQ 官方机器人文件分片读取提前结束", 500),
    FILE_PART_LENGTH_MISMATCH(500808, "QQ 官方机器人文件分片长度与预上传响应不一致", 500),
    FILE_PART_UPLOAD_FAILED(500809, "QQ 官方机器人分片上传失败", 500), FILE_PART_UPLOAD_EXPIRED(502815, "QQ 官方机器人分片上传签名已过期", 502),
    FILE_UPLOAD_BUSY(503801, "QQ 文件上传任务繁忙，请稍后重试", 503), FILE_TOTAL_SIZE_MISMATCH(500810, "QQ 官方机器人文件分片总长度不一致", 500),
    FILE_INFO_MISSING(502812, "QQ 官方机器人媒体响应缺少 file_info", 502),
    FILE_PLATFORM_LIMIT_EXCEEDED(413802, "QQ 官方机器人文件超过平台大小限制", 413),
    MARKDOWN_COMBINATION_UNSUPPORTED(422803, "QQ 仅支持直接 Markdown 与文字、按钮组合", 422),
    BUTTON_COUNT_EXCEEDED(422804, "QQ 按钮不能超过 25 个", 422), CHANNEL_RECEIPT_ID_MISSING(502813, "QQ 频道消息响应缺少 id", 502),
    CONNECTION_LEASE_EXPIRED(404801, "机器人连接租约已失效，已阻止发送", 404),
    TOKEN_MISSING(502814, "QQ 官方机器人 Token 响应缺少 access_token", 502),
    GATEWAY_CHANNEL_NOT_REGISTERED(404802, "未注册 QQ 官方机器人渠道", 404),
    GATEWAY_PLATFORM_MISMATCH(400802, "QQ 官方客户端不能启动该协议", 400),
    GATEWAY_INSTANCE_REQUIRED(400803, "QQ 官方机器人实例记录不能为空", 400),
    GATEWAY_INTENTS_INVALID(400804, "QQ 官方机器人 intents 不能为负数", 400),
    GATEWAY_TIMEOUT_INVALID(400805, "QQ 官方机器人 Gateway 连接超时必须为正数", 400),
    GATEWAY_RECONNECT_INVALID(400806, "QQ 官方机器人重连延迟不能为负数", 400),
    GATEWAY_FIELD_REQUIRED(400807, "QQ 官方机器人必填配置不能为空", 400), GATEWAY_READY_TIMEOUT(50420, "QQ 网关就绪超时，正在重连", 504),
    GATEWAY_HEARTBEAT_TIMEOUT(50421, "QQ 网关心跳超时，正在重连", 504), GATEWAY_FRAME_TOO_LARGE(502818, "QQ 网关载荷超出大小上限", 502),
    TRANSPORT_FAILED(502816, "QQ HTTP 传输失败", 502), RESPONSE_INVALID(502817, "QQ HTTP 响应无法解析或超出大小上限", 502),
    GATEWAY_PAYLOAD_INVALID(500811, "QQ Gateway 请求序列化失败", 500);

    private final int code;
    private final String message;
    private final int status;
}
