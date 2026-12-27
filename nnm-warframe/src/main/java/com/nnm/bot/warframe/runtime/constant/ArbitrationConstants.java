package com.nnm.bot.warframe.runtime.constant;

/** 同一业务域的稳定枚举；持久化值与 API 枚举字符串保持不变。 */
public final class ArbitrationConstants {
    /**
     * 禁止实例化，仅通过本类的静态方法使用此能力。
     */
    private ArbitrationConstants() {}

    /** 来源按北京时间的自然日统计，独立于排期查询的显示时区。 */
    public static final String RATING_ZONE = "Asia/Shanghai";
    public static final String RATING_CRON = "0 30 2 * * *";
    public static final int RATING_DAYS = 180;

    public enum QueryType {
        /** 当前正在进行的任务：activation <= now < expiry。 */
        CURRENT,
        /** 从查询时刻到配置时区的次日零点，含进行中的任务。 */
        TODAY,
        /** 配置时区内下一个自然日的任务。 */
        TOMORROW,
        /** 当前和快照中全部未来任务，供仲裁命令组装或筛选。 */
        COMMAND_TIMELINE,
        /** 通知范围内的排期，包含当前进行中的任务。 */
        UPCOMING
    }
}
