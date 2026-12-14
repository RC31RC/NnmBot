package com.nnm.bot.core.plugin;

import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.digest.Sha256;
import com.nnm.bot.common.error.ExceptionCause;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.common.http.ExternalHttpException;
import com.nnm.bot.common.http.HttpDiagnostics;
import com.nnm.bot.core.messaging.exception.BotMessageNotSentException;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.constant.SystemCommandCodes;
import com.nnm.bot.qqsdk.api.QqOfficialException;
import com.nnm.bot.qqsdk.api.QqOfficialHttpException;
import java.util.regex.Pattern;

/** 将命令入参、消息回执和失败压缩成可查询的短诊断。 */
public final class CommandLog {
    private static final int MAX_CAUSE_DEPTH = 8;
    private static final Pattern LOG_CONTROL_CHARACTERS = Pattern.compile("[\\p{Cc}\\p{Cf}\\p{Zl}\\p{Zp}]+");

    /** 此类型通过静态成员使用，无需创建实例。 */
    private CommandLog() {}

    /** 以稳定摘要关联消息回执，日志只保留诊断所需的短键。 */
    public static String receiptKey(String messageId) {
        return messageId == null || messageId.isBlank() ? "-" : Sha256.hex(messageId).substring(0, 16);
    }

    /**
     * 记录命令匹配实际交给插件的文本参数，保留短诊断并隐藏绑定身份和 URL 凭据。
     *
     * @param invocation 匹配完成的命令调用
     * @return 可写入同一条日志的参数摘要
     */
    public static String arguments(CommandInvocation invocation) {
        String arguments = invocation.arguments();
        if (SystemCommandCodes.BIND.equals(invocation.commandCode()) && !arguments.isBlank())
            return "[已隐藏]";
        return HttpDiagnostics.safeFailureMessage(LOG_CONTROL_CHARACTERS.matcher(arguments).replaceAll(" "), null);
    }

    /**
     * 提取命令失败原因，避免在摘要中复制签名链接、平台响应或未知异常正文。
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
     * 返回明细。
     *
     * @param code 协议或业务定义中的编码
     * @param message 消息
     * @return 明细文本
     */
    private static String detail(int code, String message) {
        return "%s (错误码=%d)".formatted(HttpDiagnostics.safeFailureMessage(message, null), code);
    }
}
