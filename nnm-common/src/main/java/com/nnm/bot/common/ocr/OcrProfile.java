package com.nnm.bot.common.ocr;

import java.util.Objects;
import java.util.function.ToIntFunction;

/**
 * 调用方对候选文本的业务评分与可选的竖图局部识别区域。
 *
 * @param score 候选可用程度，平分时沿用引擎置信度
 * @param acceptScore 达到此分数后结束增强识别
 * @param portraitCropStart 竖图局部复读的起始高度比例，0 表示不裁切
 * @param enlargeSmallInput 将较小图像等比放大到 OCR 长边上限，文字框仍以原图为坐标系
 */
public record OcrProfile(ToIntFunction<OcrTextResult> score, int acceptScore, double portraitCropStart,
    boolean enlargeSmallInput) {
    /** 校验业务评分与裁切参数。 */
    public OcrProfile {
        Objects.requireNonNull(score, "score");
        if (acceptScore < 1 || !Double.isFinite(portraitCropStart) || portraitCropStart < 0 || portraitCropStart > .7)
            throw new IllegalArgumentException("Invalid OCR profile");
    }
}
