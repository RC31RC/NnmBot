package com.nnm.bot.warframe.runtime.constant;

import com.nnm.bot.common.error.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

/** 紫卡命令的输入与数据可用性错误。 */
@Getter
@RequiredArgsConstructor
public enum WarframeRivenErrorCode implements ErrorCode {
    REVIEW_INVALID(400983, "请使用完整武器名及该类武器可用的正负词条，正面五项、负面最多五项，单侧不重复", HttpStatus.BAD_REQUEST),
    REVIEW_CONFLICT(409983, "原榜或核验记录已变化，请重新核对后再上传", HttpStatus.CONFLICT),
    INPUT_REQUIRED(422, "紫卡分析需要图片或完整紫卡文本输入", HttpStatus.UNPROCESSABLE_ENTITY),
    INPUT_UNREADABLE(422, "紫卡图片无法下载或 OCR 未识别出文字", HttpStatus.UNPROCESSABLE_ENTITY),
    WEEKLY_QUERY_INVALID(400194, "无效的裂罅周统计平台或页码", HttpStatus.BAD_REQUEST),
    WEAPON_CATALOG_UNAVAILABLE(503190, "紫卡拍卖武器目录暂不可用，请稍后再试", HttpStatus.SERVICE_UNAVAILABLE),
    WEAPON_NOT_FOUND(404190, "紫卡拍卖目录中没有找到这件武器，请检查武器名称", HttpStatus.NOT_FOUND),
    SPLICE_WEAPON_QUERY_INVALID(400957, "请输入一把武器的名称，参数示例「战争之剑」", HttpStatus.BAD_REQUEST),
    SPLICE_LAYOUT_INVALID(400958, "请只指定一种卡型（3+1、3+0、2+1、2+0），参数示例「宝拉 2+1」", HttpStatus.BAD_REQUEST),
    SPLICE_WEAPON_NOT_FOUND(404957, "没有找到这把紫卡武器，请检查武器名称", HttpStatus.NOT_FOUND),
    SPLICE_WEAPON_AMBIGUOUS(409957, "名称对应不同的紫卡武器，请输入完整武器名称", HttpStatus.CONFLICT),
    SPLICE_CATALOG_UNAVAILABLE(503957, "紫卡融合资料暂不可用，请稍后再试", HttpStatus.SERVICE_UNAVAILABLE),
    SPLICE_WEAPON_TYPE_UNAVAILABLE(422957, "暂无法确认这把武器适用的紫卡类别", HttpStatus.UNPROCESSABLE_ENTITY);

    private final int code;
    private final String message;
    private final HttpStatus status;
}
