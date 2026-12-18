package com.nnm.bot.warframe.runtime.config.arbitration;

import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import java.time.Duration;
import java.time.ZoneId;

/** 仲裁运行时快照的查询规则；来源拉取独立配置，查询不触发网络请求。 */
@Getter
@Setter
@ConfigurationProperties(prefix = "warframe.query.arbitration")
public class WarframeArbitrationProperties {
    /** 快照超过此周期时显示陈旧提示；不控制上游拉取时刻。 */
    private Duration staleAfter = Duration.ofDays(10);
    /** 今日仲裁所用的自然日时区。 */
    private ZoneId zone = ZoneId.of("Asia/Shanghai");
    /** 未来查询覆盖天数。 */
    private int previewDays = 7;
    /** 通知用未来视图最多读取的任务数。 */
    private int previewLimit = 10;

    /** 查询日期、保留时长和窗口上限必须在启动时有效。 */
    @PostConstruct
    public void validate() {
        if (zone == null || invalid(staleAfter) || previewDays < 1 || previewDays > 30 || previewLimit < 1
            || previewLimit > 100) {
            throw new IllegalArgumentException("Invalid warframe.query.arbitration configuration");
        }
    }

    /**
     * 保留时间及提示周期必须为正，不能用零值关闭校验。
     *
     * @param value 待处理的字段值。
     * @return 满足构造包含明确输入位置的解析失败异常时为真，否则为假。
     */
    private boolean invalid(Duration value) {
        return value == null || value.isNegative() || value.isZero();
    }
}
