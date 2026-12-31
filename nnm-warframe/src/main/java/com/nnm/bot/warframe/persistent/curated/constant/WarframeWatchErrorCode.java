package com.nnm.bot.warframe.persistent.curated.constant;

import com.nnm.bot.common.error.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

/** 自维护订阅配置的业务错误。 */
@Getter
@RequiredArgsConstructor
public enum WarframeWatchErrorCode implements ErrorCode {
    SUBSCRIPTION_CONDITION_INVALID(400914, "订阅条件无效，一条订阅须同时满足所有条件。不同目标请分别订阅", HttpStatus.BAD_REQUEST),
    CHAT_SUBSCRIPTION_TOPIC_UNSUPPORTED(400915, "未识别到可在群聊中订阅的主题，请清空参数后重新发送命令查看示例", HttpStatus.BAD_REQUEST),
    CHAT_SUBSCRIPTION_TOPIC_WEB_ONLY(400916, "该订阅主题请在管理端配置", HttpStatus.BAD_REQUEST),
    BOUNTY_FILTER_UNKNOWN(400917, "未识别该地区的赏金条件，请核对任务、节点或挑战关键词。不同目标请分别订阅", HttpStatus.BAD_REQUEST),
    BOUNTY_FILTER_CONFLICT(400918, "同一赏金无法同时满足这些条件。不同目标请分别订阅", HttpStatus.BAD_REQUEST),
    BOUNTY_CATALOG_UNAVAILABLE(503914, "赏金资料暂不完整，未创建订阅，请稍后重试", HttpStatus.SERVICE_UNAVAILABLE),
    MISSION_FILTER_UNKNOWN(400919, "未找到同时符合条件的任务，请核对任务类型和地点。不同目标请分别订阅", HttpStatus.BAD_REQUEST),
    MISSION_CATALOG_UNAVAILABLE(503915, "星图资料暂不完整，未创建订阅，请稍后重试", HttpStatus.SERVICE_UNAVAILABLE),
    GROUP_NOT_FOUND(404911, "群组不存在", HttpStatus.NOT_FOUND),
    MEMBER_NOT_FOUND(404912, "成员不存在或不属于当前群组", HttpStatus.NOT_FOUND),
    SUBSCRIPTION_DISABLED(409914, "该订阅已被管理员停用，请联系管理员恢复", HttpStatus.CONFLICT),
    SUBSCRIPTION_NOT_FOUND(404913, "订阅不存在或不属于当前成员", HttpStatus.NOT_FOUND);

    private final int code;
    private final String message;
    private final HttpStatus status;
}
