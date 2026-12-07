package com.nnm.bot.core.messaging.render;

/** 一张完整命令位图，资源暂缺的版本可发送并在下一次查询重新渲染。 */
public record RenderedCommandImage(byte[] content, boolean assetsComplete) {
    /** 命令图片的最大高宽比，超过时消息客户端会将内容压成细条。 */
    private static final double MAX_HEIGHT_TO_WIDTH = 1.25;

    /**
     * @param width 图片或待截图布局的宽度
     * @param height 图片或待截图布局的高度
     * @return 是否超过适合命令预览的高宽比
     */
    public static boolean exceedsReplyAspectRatio(int width, int height) {
        return height > width * MAX_HEIGHT_TO_WIDTH;
    }
}
