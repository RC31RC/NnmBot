package com.nnm.bot.core.plugin.system;

import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.channel.port.BotInstanceCommandCapability;
import com.nnm.bot.core.plugin.api.CommandDescriptor;
import com.nnm.bot.core.plugin.api.CommandTrigger;
import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.registry.RuntimeCommand;
import com.nnm.bot.core.plugin.registry.CommandRegistry;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.core.plugin.constant.SystemCommandCodes;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.ObjectProvider;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/** 根据当前启用配置生成可见命令列表。 */
@BotPluginCommand(code = SystemCommandCodes.HELP, matchType = MatchType.EXACT)
public class HelpPlugin extends BotPlugin<Void> {

    /** 延迟读取注册中心，复用实际生效的命令与触发词。 */
    @Resource
    private ObjectProvider<CommandRegistry> commandRegistryProvider;
    /** 延迟读取授权策略，帮助列表只展示本实例能够提供的命令。 */
    @Resource
    private ObjectProvider<BotInstanceCommandCapability> botInstanceCommandCapabilityProvider;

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
        BotInstanceCommandCapability policy = botInstanceCommandCapabilityProvider.getObject();
        registry.commands().stream().filter(command -> command.configuration().enabled())
            .filter(command -> policy.canHandle(invocation.context().platform(), invocation.context().botAccountId(),
                command.descriptor().code()))
            .sorted(Comparator.comparingInt((RuntimeCommand runtimeCommand) -> runtimeCommand.descriptor().order())
                .thenComparing(command -> command.descriptor().code().toLowerCase(Locale.ROOT)))
            .map(RuntimeCommand::descriptor)
            .forEach(command -> commandsBySection
                .computeIfAbsent(registry.helpSection(command.code()), section -> new ArrayList<>())
                .add(commandLabel(command)));
        List<SectionVO> sections = commandsBySection.entrySet().stream()
            .map(section -> new SectionVO(section.getKey(), List.copyOf(section.getValue()))).toList();
        StringBuilder text = new StringBuilder("命令帮助");
        sections.forEach(section -> text.append('\n').append(section.name()).append('\n')
            .append(String.join(" · ", section.commands())));
        int count = sections.stream().mapToInt(section -> section.commands().size()).sum();
        return CommandResult.htmlWithFallback(new HelpMenuVO(sections, count), text.toString());
    }

    /** 选用实际注册的短触发词，省略大小写和斜杠重复项，避免展示不能直接使用的名称。 */
    private static String commandLabel(CommandDescriptor descriptor) {
        String name = descriptor.name();
        List<String> shortcuts = descriptor.lookupTriggers().stream().map(CommandTrigger::name)
            .filter(trigger -> !trigger.startsWith("/") && !trigger.equalsIgnoreCase(name) && trigger.length() <= 4)
            .sorted(Comparator.comparingInt(String::length)).toList();
        if (shortcuts.isEmpty())
            return name;
        // 同一命令常有多个短缩写，展示同长度入口，避免只显示其中一个而漏掉玩家惯用的触发词。
        String aliases = shortcuts.stream().takeWhile(alias -> alias.length() == shortcuts.getFirst().length()).limit(3)
            .collect(Collectors.joining(" / "));
        return name + " · " + aliases;
    }

    /** 当前启用命令的模板数据。 */
    public record HelpMenuVO(List<SectionVO> sections, int commandCount) {
    }

    /** 帮助分组及其中按命令顺序排列的名称。 */
    public record SectionVO(String name, List<String> commands) {
    }
}
