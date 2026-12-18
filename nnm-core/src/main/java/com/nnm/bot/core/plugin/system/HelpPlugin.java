package com.nnm.bot.core.plugin.system;

import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.core.plugin.constant.SystemCommandCodes;

import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.registry.RuntimeCommand;
import com.nnm.bot.core.plugin.registry.CommandRegistry;
import com.nnm.bot.core.plugin.constant.MatchType;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.ObjectProvider;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 根据当前启用配置生成可见命令列表。 */
@BotPluginCommand(code = SystemCommandCodes.HELP, matchType = MatchType.EXACT)
public class HelpPlugin extends BotPlugin<Void> {

    /** 延迟读取注册中心，复用实际生效的命令与触发词。 */
    @Resource
    private ObjectProvider<CommandRegistry> commandRegistryProvider;

    /**
     * 执行{@code Help}插件命令，并组装可供回复层投递的数据。
     *
     * @param invocation 已经匹配的命令及其触发消息上下文
     * @param parsed 解析完成的
     * @return 包含业务状态和待回复内容的命令结果
     */
    @Override
    public CommandResult handle(CommandInvocation invocation, Void parsed) {
        CommandRegistry registry = commandRegistryProvider.getObject();
        Map<String, List<String>> commandsBySection = new LinkedHashMap<>();
        registry.commands().stream()
            .filter(command -> !CharSequenceUtil.equalsIgnoreCase(command.descriptor().code(), SystemCommandCodes.HELP))
            .filter(command -> command.configuration().enabled())
            .sorted(Comparator.comparingInt((RuntimeCommand runtimeCommand) -> runtimeCommand.descriptor().order())
                .thenComparing(command -> command.descriptor().code().toLowerCase(Locale.ROOT)))
            .map(RuntimeCommand::descriptor)
            .forEach(command -> commandsBySection
                .computeIfAbsent(registry.helpSection(command.code()), section -> new ArrayList<>())
                .add(command.name()));
        List<SectionVO> sections = commandsBySection.entrySet().stream()
            .map(section -> new SectionVO(section.getKey(), List.copyOf(section.getValue()))).toList();
        StringBuilder text = new StringBuilder("命令帮助");
        sections.forEach(section -> text.append('\n').append(section.name()).append('\n')
            .append(String.join(" · ", section.commands())));
        return CommandResult.htmlWithFallback(new HelpMenuVO(sections), text.toString());
    }

    /** 当前启用命令的模板数据。 */
    public record HelpMenuVO(List<SectionVO> sections) {
    }

    /** 帮助分组及其中按命令顺序排列的名称。 */
    public record SectionVO(String name, List<String> commands) {
    }
}
