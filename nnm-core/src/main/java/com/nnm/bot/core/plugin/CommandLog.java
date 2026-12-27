package com.nnm.bot.core.plugin;

import com.nnm.bot.common.digest.Sha256;
import com.nnm.bot.common.http.HttpDiagnostics;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.constant.SystemCommandCodes;
import java.util.regex.Pattern;

/** 将命令入参和消息回执压缩成可查询的短诊断。 */
public final class CommandLog {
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
}
