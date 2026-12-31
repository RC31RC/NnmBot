package com.nnm.bot.warframe.runtime.constant;

import com.nnm.bot.common.error.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

/** 世界状态命令缓存生成失败，对外不泄露动态数据内容。 */
@Getter
@RequiredArgsConstructor
public enum WarframeWorldStateErrorCode implements ErrorCode {
    NATAHGASA_INCOMPLETE(400990, "请核对商品名和已知数量，未知报价可省略，重复或不明名称不能确认", HttpStatus.BAD_REQUEST),
    NATAHGASA_WEEK_CHANGED(409990, "娜塔喀萨周次不符，请核对本周一的日期", HttpStatus.CONFLICT),
    DESCENDIA_BATCH_INVALID(400991, "请核对日期、难度、楼层和奖池名称，固定、已上报或重复位置不能批量补录", HttpStatus.BAD_REQUEST),
    ROTATION_INPUT_INVALID(400994, "请按补录命令的格式提供完整文字或一张清晰的原图", HttpStatus.BAD_REQUEST),
    ROTATION_CONFIRMATION_INVALID(409994, "确认码无效、已使用或不属于当前群和成员", HttpStatus.CONFLICT),
    ROTATION_MEMBER_REQUIRED(403994, "请先在当前群完成 QQ 身份绑定", HttpStatus.FORBIDDEN),
    WEEKLY_PRICE_INVALID(400997, "请选择本周可编辑的兑换材料，数量须为正整数", HttpStatus.BAD_REQUEST),
    VENDOR_ALREADY_CONFIRMED(409944, "已有记录或信息冲突，请核对本周商品后只补缺项", HttpStatus.CONFLICT),
    ACRITHIS_INCOMPLETE(400993, "请按本周剩余位置提交言录使商品全名，须唯一且不重复", HttpStatus.BAD_REQUEST),
    DESCENDIA_ALREADY_CONFIRMED(409943, "该楼层和难度已有人工确认，如需修改请在管理端核对", HttpStatus.CONFLICT),
    DESCENDIA_WEEK_CHANGED(409941, "沉沦之地已换周，请刷新后重新确认", HttpStatus.CONFLICT),
    DESCENDIA_REWARD_INVALID(400944, "所选楼层或奖励候选不可确认", HttpStatus.BAD_REQUEST),
    ACRITHIS_WEEK_CHANGED(409992, "言录使已换周，请刷新后重新确认", HttpStatus.CONFLICT),
    ACRITHIS_SELECTION_INVALID(400992, "请从言录使周商品中选择不重复且不超过限额的商品", HttpStatus.BAD_REQUEST),
    VENDOR_ROUND_CHANGED(409942, "玄骸商人已换轮，请刷新后重新填写", HttpStatus.CONFLICT),
    VENDOR_OBSERVATION_INVALID(400945, "玄骸武器、元素或加成数值无效", HttpStatus.BAD_REQUEST),
    IMAGE_CACHE_SERIALIZATION_FAILED(50092, "世界状态图片缓存数据处理失败，请稍后重试", HttpStatus.INTERNAL_SERVER_ERROR);

    private final int code;
    private final String message;
    private final HttpStatus status;
}
