package com.nnm.bot.common.ocr;

import java.util.Objects;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/**
 * 调用方对候选文本的业务评分与可选的竖图局部识别区域。
 *
 * @param score 候选可用程度，平分时沿用引擎置信度
 * @param acceptScore 达到此分数后停止常规增强，按需复核细字
 * @param portraitCropStart 竖图局部复读的起始高度比例，0 表示不裁切
 * @param enlargeSmallInput 将较小图像等比放大到 OCR 长边上限，文字框仍以原图为坐标系
 * @param detailReview 对形式完整但证据矛盾的结果决定是否复读，并校验复读结果
 */
public record OcrProfile(ToIntFunction<OcrTextResult> score, int acceptScore, double portraitCropStart,
    boolean enlargeSmallInput, DetailReview detailReview) {
    /** 常规识别不做额外复核。 */
    public static final DetailReview NO_REVIEW = original -> null;

    /** 只有业务能判定首轮疑似漏行时，才返回用于验收复读的判据。 */
    @FunctionalInterface
    public interface DetailReview {
        /** 返回 null 表示沿用首轮结果。 */
        Predicate<OcrTextResult> check(OcrTextResult original);
    }

    /** 校验业务评分与裁切参数。 */
    public OcrProfile {
        Objects.requireNonNull(score, "score");
        Objects.requireNonNull(detailReview, "detailReview");
        if (acceptScore < 1 || !Double.isFinite(portraitCropStart) || portraitCropStart < 0 || portraitCropStart > .7)
            throw new IllegalArgumentException("Invalid OCR profile");
    }
}
