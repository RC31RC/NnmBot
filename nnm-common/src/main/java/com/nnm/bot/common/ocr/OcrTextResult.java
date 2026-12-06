package com.nnm.bot.common.ocr;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.text.CharSequenceUtil;

import java.util.List;

/**
 * OCR 识别结果。
 *
 * @param text 合并后的识别文本
 * @param lines 按行拆分的识别结果
 */
public record OcrTextResult(String text, List<String> lines) {

    /**
     * 初始化OCR文本结果持有的状态与依赖。
     *
     * @param text 文本
     * @param lines {@code lines}
     */
    public OcrTextResult {
        text = CharSequenceUtil.emptyIfNull(text);
        lines = CollUtil.isEmpty(lines) ? List.of() : List.copyOf(lines);
    }
}
