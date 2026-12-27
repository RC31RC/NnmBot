package com.nnm.bot.core.plugin.constant;

/** 群组回复主题的固定数据约定。 */
public final class CommandTemplateConstants {
    /** 对应初始化 SQL 中的默认主题，创建逻辑群组时绑定。 */
    public static final long DEFAULT_THEME_ID = 1L;
    /** 本次命中的实际触发词，示例只在渲染时插入。 */
    public static final String COMMAND_TRIGGER_VARIABLE = "commandTrigger";
    /** 命令模板可选的用法说明变量。 */
    public static final String COMMAND_USAGE_VARIABLE = "commandUsage";

    /** 此类型通过静态成员使用，无需创建实例。 */
    private CommandTemplateConstants() {}
}
