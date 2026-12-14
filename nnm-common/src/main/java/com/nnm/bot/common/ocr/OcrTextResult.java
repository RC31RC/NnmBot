package com.nnm.bot.common.ocr;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.text.CharSequenceUtil;

import java.util.List;

/**
 * OCR 识别结果。
 *
 * @param text 合并后的识别文本
 * @param lines 按行拆分的识别结果
 * @param regions 当前识别图像中的文字位置
 */
public record OcrTextResult(String text, List<String> lines, List<TextRegion> regions) {

    /**
     * 初始化OCR文本结果持有的状态与依赖。
     *
     * @param text 文本
     * @param lines {@code lines}
     */
    public OcrTextResult {
        text = CharSequenceUtil.emptyIfNull(text);
        lines = CollUtil.isEmpty(lines) ? List.of() : List.copyOf(lines);
        regions = List.copyOf(regions);
    }

    /** 供只提供合并文本和行序的识别结果使用。 */
    public OcrTextResult(String text, List<String> lines) {
        this(text, lines, List.of());
    }

    /** 文本块及其在识别图像坐标系中的外接矩形。 */
    public record TextRegion(String text, int left, int top, int right, int bottom) {
    }
}
