package com.nnm.bot.qqsdk.api;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import java.io.IOException;

/** QQ API 或签名上传的 HTTP 失败，提供诊断信息但不把上游正文写进异常消息。 */
public final class QqOfficialHttpException extends RuntimeException {
    private static final ObjectMapper ERROR_MAPPER = new ObjectMapper();

    private final int status;
    /** 已受传输层大小限制的正文，用于判断签名过期等特定协议情形。 */
    private final String responseBody;
    private final Integer qqCode;
    private final String traceId;

    /**
     * 提取可记录的 QQ 错误字段，优先使用响应头里的追踪标识。
     *
     * @param status HTTP 响应状态码
     * @param responseBody 已限长的原始正文
     * @param headerTraceId 平台响应头里的请求追踪号，可为空
     * @param cause 底层传输错误，可为空
     */
    public QqOfficialHttpException(int status, String responseBody, String headerTraceId, Throwable cause) {
        super("QQ HTTP " + status, cause);
        this.status = status;
        this.responseBody = responseBody;
        ErrorDTO error = errorPayload(responseBody);
        this.qqCode = error == null ? null : error.errCode();
        String trace = headerTraceId != null ? headerTraceId : error == null ? null : error.traceId();
        this.traceId = trace != null && trace.matches("[A-Za-z0-9_-]{1,128}") ? trace : null;
    }

    /**
     * 提供处理或协议状态。
     *
     * @return 处理或协议状态
     */
    public int status() {
        return status;
    }

    /**
     * 计算或读取QQ API 错误码。
     *
     * @return QQ API 错误码
     */
    public Integer qqCode() {
        return qqCode;
    }

    /**
     * 返回跟踪标识。
     *
     * @return 对应的跟踪标识
     */
    public String traceId() {
        return traceId;
    }

    /** @return 由传输层限长的诊断正文，仅供内部排查 */
    public String responseBody() {
        return responseBody;
    }

    /** @return 平台已接纳异步处理，调用方应等待结果时为真 */
    public boolean acceptedForProcessing() {
        return status == 201 || status == 202;
    }

    /**
     * 返回错误载荷。
     *
     * @param body 正文
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    private static ErrorDTO errorPayload(String body) {
        if (body == null || body.isBlank()) {
            return null;
        }
        try {
            return ERROR_MAPPER.readValue(body, ErrorDTO.class);
        } catch (IOException failure) {
            return null;
        }
    }

    /** 平台返回的错误字段。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    private record ErrorDTO(Integer errCode, String traceId) {
    }
}
