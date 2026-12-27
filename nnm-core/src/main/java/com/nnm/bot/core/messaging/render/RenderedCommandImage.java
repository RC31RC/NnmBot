package com.nnm.bot.core.messaging.render;

/** 一张完整命令位图，资源暂缺的版本可发送并在下一次查询重新渲染。 */
public record RenderedCommandImage(byte[] content, boolean assetsComplete) {
    /** 优先按手机预览比例重排，不能把排版目标作为资源拒绝条件。 */
    private static final double PREFERRED_HEIGHT_TO_WIDTH = 1.25;
    private static final double MAX_HEIGHT_TO_WIDTH = 2.5;

    /** 判断模板是否还需要尝试紧凑排版。 */
    public static boolean needsCompactLayout(int width, int height) {
        return height > width * PREFERRED_HEIGHT_TO_WIDTH;
    }

    /** 渲染和出站校验共同约束极端长图，像素和文件大小另行校验。 */
    public static boolean exceedsReplyAspectRatio(int width, int height) {
        return height > width * MAX_HEIGHT_TO_WIDTH;
    }
}
