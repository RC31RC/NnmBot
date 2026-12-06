package com.nnm.bot.core.qqofficial.constant;

/** 同一业务域的稳定枚举；持久化值与 API 枚举字符串保持不变。 */
public final class QqReplyConstants {
    /** 此类型通过静态成员使用，无需创建实例。 */
    private QqReplyConstants() {}

    public enum SlotStatus {
        RESERVED, USED
    }
}
