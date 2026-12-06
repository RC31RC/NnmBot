package com.nnm.bot.warframe.plugin;

/** Warframe 命令中由分页语法确认的数字参数。 */
public final class WarframeCommandArguments {
    /** 此类型通过静态成员使用，无需创建实例。 */
    private WarframeCommandArguments() {}

    /**
     * 读取已通过 ASCII 数字校验的页码，超出 int 范围时沿用末页处理。
     *
     * @param digits 命令分页参数中已通过校验的十进制数字
     * @return 页码，超出范围时为 Integer.MAX_VALUE
     */
    public static int readPageNumber(String digits) {
        long page = 0;
        for (int index = 0; index < digits.length(); index++) {
            page = page * 10 + digits.charAt(index) - '0';
            if (page > Integer.MAX_VALUE) {
                return Integer.MAX_VALUE;
            }
        }
        return (int)page;
    }
}
