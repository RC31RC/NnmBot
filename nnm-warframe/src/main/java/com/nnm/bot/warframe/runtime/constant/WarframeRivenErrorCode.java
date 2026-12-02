package com.nnm.bot.warframe.runtime.constant;

import com.nnm.bot.common.error.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

/** 紫卡命令的输入与数据可用性错误。 */
@Getter
@RequiredArgsConstructor
public enum WarframeRivenErrorCode implements ErrorCode {
    INPUT_REQUIRED(422, "紫卡分析需要图片或完整紫卡文本输入", HttpStatus.UNPROCESSABLE_ENTITY),
    INPUT_UNREADABLE(422, "紫卡图片无法下载或 OCR 未识别出文字", HttpStatus.UNPROCESSABLE_ENTITY),
    WEEKLY_QUERY_INVALID(400194, "无效的裂罅周统计平台或页码", HttpStatus.BAD_REQUEST),
    WEAPON_CATALOG_UNAVAILABLE(503190, "紫卡拍卖武器目录暂不可用，请稍后再试", HttpStatus.SERVICE_UNAVAILABLE),
    WEAPON_NOT_FOUND(404190, "紫卡拍卖目录中没有找到这件武器，请检查武器名称", HttpStatus.NOT_FOUND),
    WEAPON_AMBIGUOUS(409190, "名称对应多个紫卡拍卖武器，请输入完整武器名称", HttpStatus.CONFLICT);

    private final int code;
    private final String message;
    private final HttpStatus status;
}
