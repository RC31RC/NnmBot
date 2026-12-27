package com.nnm.bot.core.render;

import lombok.Builder;
import lombok.Getter;

/** 单次图片渲染的视口与像素上限。 */
@Getter
@Builder(toBuilder = true)
public class RenderOptions {

    /** 浏览器视口宽度，单位为像素。 */
    @Builder.Default
    private int width = 500;

    /** 输出图片允许的最大像素数。 */
    @Builder.Default
    private long maxImagePixels = 8_000_000;
}
