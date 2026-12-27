package com.nnm.bot.core.messaging.exception;

import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.error.ExceptionCause;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.common.http.ExternalHttpException;
import com.nnm.bot.common.http.HttpDiagnostics;
import com.nnm.bot.qqsdk.api.QqOfficialException;
import com.nnm.bot.qqsdk.api.QqOfficialHttpException;
import java.util.List;

/** 普通命令、主动消息和订阅共用的失败诊断。只在日志边界提取允许记录的平台字段。 */
public final class BotMessageDiagnostics {
    private static final int MAX_CAUSE_DEPTH = 8;

    /** 仅通过静态方法生成诊断摘要。 */
    private BotMessageDiagnostics() {}

    /**
     * 提取命令处理或消息投递失败的原因，避免在摘要中复制签名链接、平台响应或未知异常正文。
     *
     * @param failure 当前阶段捕获的异常
     * @return 短诊断文本
     */
    public static String reason(Throwable failure) {
        Throwable cause = ExceptionCause.unwrap(failure);
        String summary = switch (cause) {
            case BusinessException business -> detail(business.getCode(), business.getMessage());
            case BotMessageNotSentException notSent -> detail(notSent.getCode(), notSent.getMessage());
            case SystemException system -> detail(system.getCode(), system.getDescription());
            default -> cause.getClass().getSimpleName();
        };
        String qqError = null;
        Throwable nested = cause;
        for (int depth = 0; nested != null && depth < MAX_CAUSE_DEPTH; depth++, nested = nested.getCause()) {
            if (nested instanceof ExternalHttpException external) {
                return "%s 上游HTTP=%d".formatted(summary, external.getStatusCode());
            }
            if (nested instanceof QqOfficialHttpException qqHttp) {
                String detail = "QQ上游HTTP=" + qqHttp.status();
                if (qqHttp.qqCode() != null)
                    detail += " QQ错误码=" + qqHttp.qqCode();
                List<String> hints = qqHttp.diagnosticHints();
                if (!hints.isEmpty())
                    detail += " 平台提示关键词=" + hints;
                if (qqHttp.traceId() != null)
                    detail += " trace=" + qqHttp.traceId();
                return summary + " " + detail;
            }
            if (nested instanceof QqOfficialException qqFailure && qqError == null)
                qqError = "QQ错误=" + qqFailure.error().getCode();
        }
        return qqError == null ? summary : summary + " " + qqError;
    }

    /**
     * 将业务错误码和脱敏文案组合为日志摘要。
     *
     * @param code 协议或业务定义中的编码
     * @param message 消息
     * @return 明细文本
     */
    private static String detail(int code, String message) {
        return "%s (错误码=%d)".formatted(HttpDiagnostics.safeFailureMessage(message, null), code);
    }
}
