package com.nnm.bot.warframe.runtime.mapper;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

/** 为 Warframe 动态数据和命令生成北京时间展示文本。 */
public final class WarframeTimeDisplay {
    private static final DateTimeFormatter TIMESTAMP =
        DateTimeFormatter.ofPattern("MM-dd HH:mm", Locale.ROOT).withZone(ZoneId.of("Asia/Shanghai"));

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

    /**
     * 以同一查询时刻计算整张命令卡的倒计时。按自然分钟对齐所有行，避免不同截止秒数使整图反复失效。
     * 最后一分钟按真实时差显示秒数，生效和结束边界始终按绝对时刻判断。
     *
     * @param now 本次展示的统一时刻。
     * @param deadline 任务结束或下一场开始的时刻。
     * @return 带精度提示的剩余时间，已到期时返回结束状态。
     */
    public static String commandCountdown(Instant now, Instant deadline) {
        if (!deadline.isAfter(now))
            return "已结束";
        Duration remaining = Duration.between(now, deadline);
        if (remaining.toMinutes() == 0)
            return Math.max(1, remaining.toSeconds()) + "秒";
        Duration rounded = Duration.between(now.truncatedTo(ChronoUnit.MINUTES),
            deadline.truncatedTo(ChronoUnit.MINUTES));
        if (rounded.toDays() > 0)
            return "约%d天%02d小时%02d分".formatted(rounded.toDays(), rounded.toHoursPart(), rounded.toMinutesPart());
        if (rounded.toHours() > 0)
            return "约%d小时%02d分".formatted(rounded.toHours(), rounded.toMinutesPart());
        return "约%d分".formatted(rounded.toMinutes());
    }
}
