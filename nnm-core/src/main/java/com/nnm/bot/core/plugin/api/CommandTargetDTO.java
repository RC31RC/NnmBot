package com.nnm.bot.core.plugin.api;

/** 参数指定的子命令。只携带稳定目标编码和去掉路由参数后的文本，不继承来源命令的执行权限。 */
public record CommandTargetDTO(String code, String arguments) {
}
