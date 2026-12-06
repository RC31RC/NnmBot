package com.nnm.bot.admin.constant.bot.notification;

/** 同一业务域的稳定枚举；持久化值与 API 枚举字符串保持不变。 */
public final class BotNotificationConstants {
    /** 此类型通过静态成员使用，无需创建实例。 */
    private BotNotificationConstants() {}

    public enum JobStatus {
        SCHEDULED, SUBMITTING, RUNNING, CANCEL_REQUESTED, COMPLETED, CANCELLED, FAILED, UNKNOWN;

        /**
         * 检查终态是否满足条件。
         *
         * @return 检查通过时返回 true
         */
        public boolean terminal() {
            return this == COMPLETED || this == CANCELLED || this == FAILED || this == UNKNOWN;
        }
    }

    /** 单个群组目标的通知投递状态。 */
    public enum GroupDeliveryStatus {
        IN_PROGRESS, CANCELLED, SUCCEEDED, PARTIAL, FAILED, UNKNOWN, SKIPPED
    }
}
