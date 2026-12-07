package com.nnm.bot.warframe.runtime.constant;

/** 同一业务域的稳定枚举；持久化值与 API 枚举字符串保持不变。 */
public final class ArbitrationConstants {
    /**
     * 禁止实例化，仅通过本类的静态方法使用此能力。
     */
    private ArbitrationConstants() {}

    public enum QueryType {
        /** 当前正在进行的任务：activation <= now < expiry。 */
        CURRENT,
        /** 配置时区自然日内有时间交集的任务，包括当天已结束的任务。 */
        TODAY,
        /** 配置时区内下一个自然日的任务。 */
        TOMORROW,
        /** 当前和快照中全部未来任务，供仲裁命令组装或筛选。 */
        COMMAND_TIMELINE,
        /** 通知范围内的排期，包含当前进行中的任务。 */
        UPCOMING
    }
}
