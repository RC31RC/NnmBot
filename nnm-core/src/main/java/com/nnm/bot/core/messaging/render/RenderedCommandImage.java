package com.nnm.bot.core.messaging.render;

/** 一张完整命令位图，资源暂缺的版本可发送并在下一次查询重新渲染。 */
public record RenderedCommandImage(byte[] content, boolean assetsComplete) {
    /** 高度超过宽度两倍才重排，保留长清单的自然行距。 */
    private static final double PREFERRED_HEIGHT_TO_WIDTH = 2.0;
    /** 竖图高宽比最多 9:4。 */
    private static final double MAX_HEIGHT_TO_WIDTH = 2.25;

    /** 判断模板是否还需要尝试紧凑排版。 */
    public static boolean needsCompactLayout(int width, int height) {
        return height > width * PREFERRED_HEIGHT_TO_WIDTH;
    }

    /** 按当前内容面积估算下次测量宽度，避免长清单一开始就被拉到近似正方形。 */
    public static int estimatedLayoutWidth(int width, int height) {
        return (int)Math.ceil(Math.sqrt((double)width * height / PREFERRED_HEIGHT_TO_WIDTH));
    }

    /** 渲染和出站校验共同约束极端长图，像素和文件大小另行校验。 */
    public static boolean exceedsReplyAspectRatio(int width, int height) {
        return height > width * MAX_HEIGHT_TO_WIDTH;
    }
}
