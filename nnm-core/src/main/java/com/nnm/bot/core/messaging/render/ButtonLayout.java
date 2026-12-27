package com.nnm.bot.core.messaging.render;

/** 菜单分页与出站键盘共用等宽按钮的宽度估算，保留原始标签和动作。 */
public final class ButtonLayout {
    /** 以半角字符为单位，预留按钮两侧的内边距和间隔。 */
    private static final int PADDING = 4;
    /** 每行约可容纳二十个全角字符，实际宽度由客户端决定。 */
    public static final int ROW_WIDTH = 40;

    /** 超过此长度时仅压缩条件间的装饰分隔，不截断命令或条件。 */
    private static final int SPACED_LABEL_LIMIT = 15;

    /** 用实际触发词标明共享菜单的操作，例如在同一条件前区分订阅与取消。 */
    public static String actionLabel(String trigger, String condition) {
        String spaced = trigger + " " + condition.replace(" · ", " ");
        return spaced.codePointCount(0, spaced.length()) <= SPACED_LABEL_LIMIT ? spaced
            : trigger + " " + condition.replace(" · ", "");
    }

    /** 不持有消息或会话状态。 */
    private ButtonLayout() {}

    /** 按完整码点估算单个按钮宽度，避免把表情的代理对算作两个全角字符。 */
    public static int width(String label) {
        return PADDING + label.codePoints().map(code -> code < 128 || code == '·' ? 1 : 2).sum();
    }
}
