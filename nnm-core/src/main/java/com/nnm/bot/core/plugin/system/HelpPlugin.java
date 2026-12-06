package com.nnm.bot.core.plugin.system;

import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.core.plugin.constant.SystemCommandCodes;

import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.CommandDescriptor;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.CommandTrigger;
import com.nnm.bot.core.plugin.registry.RuntimeCommand;
import com.nnm.bot.core.plugin.registry.CommandRegistry;
import com.nnm.bot.core.plugin.constant.MatchType;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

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
        List<EntryVO> entries = commandRegistryProvider.getObject().commands().stream()
            .filter(command -> !CharSequenceUtil.equalsIgnoreCase(command.descriptor().code(), SystemCommandCodes.HELP))
            .filter(command -> command.configuration().enabled())
            .sorted(Comparator.comparingInt((RuntimeCommand runtimeCommand) -> runtimeCommand.descriptor().order())
                .thenComparing(command -> command.descriptor().code().toLowerCase(Locale.ROOT)))
            .map(RuntimeCommand::descriptor).map(HelpPlugin::entry).toList();
        StringBuilder text = new StringBuilder("NnmBot 命令");
        entries.forEach(row -> text.append('\n').append(row.name())
            .append(row.description().isBlank() ? "" : " - " + row.description()));
        return CommandResult.htmlWithFallback(new HelpMenuVO(entries), text.toString());
    }

    /**
     * 返回记录。
     *
     * @param descriptor 描述符
     * @return 记录
     */
    private static EntryVO entry(CommandDescriptor descriptor) {
        String triggers = String.join(" · ", descriptor.triggers().stream().map(CommandTrigger::name)
            .filter(name -> !name.equalsIgnoreCase(descriptor.name())).toList());
        return new EntryVO(descriptor.name(), descriptor.description(), triggers);
    }

    /** 当前启用命令的模板数据。 */
    public record HelpMenuVO(List<EntryVO> entries) {
    }

    /** 名称、说明及可直接输入的触发词。 */
    public record EntryVO(String name, String description, String triggers) {
    }
}
