package com.nnm.bot.warframe.persistent.curated.constant;

import com.nnm.bot.common.error.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

/** 自维护订阅配置的业务错误。 */
@Getter
@RequiredArgsConstructor
public enum WarframeWatchErrorCode implements ErrorCode {
    SUBSCRIPTION_CONDITION_INVALID(400914, "订阅主题或筛选条件不合法", HttpStatus.BAD_REQUEST),
    CHAT_SUBSCRIPTION_TOPIC_UNSUPPORTED(400915, "未识别到可在群聊中订阅的主题，请清空参数后重新发送命令查看示例", HttpStatus.BAD_REQUEST),
    CHAT_SUBSCRIPTION_TOPIC_WEB_ONLY(400916, "该订阅主题请在管理端配置", HttpStatus.BAD_REQUEST),
    GROUP_NOT_FOUND(404911, "群组不存在", HttpStatus.NOT_FOUND),
    MEMBER_NOT_FOUND(404912, "成员不存在或不属于当前群组", HttpStatus.NOT_FOUND),
    SUBSCRIPTION_DISABLED(409914, "该订阅已被管理员停用，请联系管理员恢复", HttpStatus.CONFLICT),
    SUBSCRIPTION_NOT_FOUND(404913, "订阅不存在或不属于当前成员", HttpStatus.NOT_FOUND);

    private final int code;
    private final String message;
    private final HttpStatus status;
}
