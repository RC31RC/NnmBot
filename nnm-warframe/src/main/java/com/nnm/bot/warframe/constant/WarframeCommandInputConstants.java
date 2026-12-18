package com.nnm.bot.warframe.constant;

/** 战甲命令文本查询的统一输入长度限制。 */
public final class WarframeCommandInputConstants {
    public static final int MAX_QUERY_LENGTH = 200;

    /** 数字可当作关键词、末尾页码、独立页码或可换序的页码。 */
    public enum BareNumber {
        NONE, SUFFIX, SUFFIX_OR_SINGLE, ANY
    }

    /** 此类型通过静态成员使用，无需创建实例。 */
    private WarframeCommandInputConstants() {}
}
