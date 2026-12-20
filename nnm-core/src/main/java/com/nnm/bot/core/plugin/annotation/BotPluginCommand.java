package com.nnm.bot.core.plugin.annotation;

import com.nnm.bot.core.plugin.constant.MatchType;
import org.springframework.stereotype.Component;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 声明机器人命令插件的稳定元数据。
 *
 * <p>
 * 该注解组合了 Spring {@link Component}，具体插件无需重复标注 {@code @Component}。可运行时修改的配置仍由管理端数据库维护。
 * </p>
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Component
public @interface BotPluginCommand {

    /** 稳定且全局唯一的命令编码；名称、排序和模板场景由模块命令目录声明。 */
    String code();

    /** 命令匹配方式。 */
    MatchType matchType() default MatchType.EXACT;

    /** 插件能在入站阶段安全校验前置参数，仍需在管理端单独开启。 */
    boolean supportsLeadingArguments() default false;

    /** 业务不写库，在命令积分事务之外执行。 */
    boolean readOnly() default true;

}
