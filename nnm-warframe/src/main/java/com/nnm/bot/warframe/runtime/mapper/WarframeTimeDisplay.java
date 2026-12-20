package com.nnm.bot.warframe.runtime.mapper;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** 为 Warframe 动态数据和命令生成北京时间展示文本。 */
public final class WarframeTimeDisplay {
    private static final DateTimeFormatter TIMESTAMP =
        DateTimeFormatter.ofPattern("MM-dd HH:mm:ss", Locale.ROOT).withZone(ZoneId.of("Asia/Shanghai"));

    private static final DateTimeFormatter MINUTE =
        DateTimeFormatter.ofPattern("MM-dd HH:mm", Locale.ROOT).withZone(TIMESTAMP.getZone());

    /** 商人换货按分钟展示，轮次比较仍使用绝对时刻。 */
    public static String formatMinute(Instant instant) {
        return instant == null ? "" : MINUTE.format(instant);
    }

    /** 此类型通过静态成员使用，无需创建实例。 */
    private WarframeTimeDisplay() {}

    /**
     * 将绝对时刻转换为月日和 24 小时制的时间。
     *
     * @param instant 绝对时刻，允许为空。
     * @return 北京时间展示文本，缺少时刻时返回空字符串。
     */
    public static String format(Instant instant) {
        return instant == null ? "" : TIMESTAMP.format(instant);
    }

    /** 以本次查询时刻计算剩余时间，不足一秒向上取整，到期立即显示结束。 */
    public static String commandCountdown(Instant now, Instant deadline) {
        if (!deadline.isAfter(now))
            return "已结束";
        Duration remaining = Duration.between(now, deadline);
        if (remaining.getNano() != 0)
            remaining = Duration.ofSeconds(remaining.getSeconds() + 1);
        if (remaining.toDays() > 0)
            return "%d天%02d小时%02d分%02d秒".formatted(remaining.toDays(), remaining.toHoursPart(),
                remaining.toMinutesPart(), remaining.toSecondsPart());
        if (remaining.toHours() > 0)
            return "%d小时%02d分%02d秒".formatted(remaining.toHours(), remaining.toMinutesPart(),
                remaining.toSecondsPart());
        if (remaining.toMinutes() > 0)
            return "%d分%02d秒".formatted(remaining.toMinutes(), remaining.toSecondsPart());
        return remaining.toSeconds() + "秒";
    }
}
