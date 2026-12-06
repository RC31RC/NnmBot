package com.nnm.bot.core.plugin.system;

import com.nnm.bot.core.plugin.constant.SystemCommandCodes;

import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.registry.CommandRegistry;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.ObjectProvider;

import java.lang.management.ManagementFactory;
import java.time.Duration;
import java.util.List;

/** 以结构化卡片展示机器人进程和命令注册状态。 */
@BotPluginCommand(code = SystemCommandCodes.STATUS, matchType = MatchType.EXACT)
public class StatusPlugin extends BotPlugin<Void> {

    private static final long MEBIBYTE = 1024L * 1024L;
    @Resource
    private ObjectProvider<CommandRegistry> commandRegistryProvider;

    /**
     * 执行状态插件命令，并组装可供回复层投递的数据。
     *
     * @param invocation 已经匹配的命令及其触发消息上下文
     * @param parsed 解析完成的
     * @return 包含业务状态和待回复内容的命令结果
     */
    @Override
    public CommandResult handle(CommandInvocation invocation, Void parsed) {
        BotMessageContext botMessageContext = invocation.context();
        Runtime runtime = Runtime.getRuntime();
        long usedMemory = runtime.totalMemory() - runtime.freeMemory();
        Duration uptime = Duration.ofMillis(ManagementFactory.getRuntimeMXBean().getUptime());

        String accountId = botMessageContext.botAccountId();
        String scope = botMessageContext.isGroupMessage() ? "群聊" : botMessageContext.isChannelMessage() ? "频道" : "私聊";
        String uptimeText = formatDuration(uptime);
        String javaVersion = System.getProperty("java.version");
        long usedMemoryMiB = usedMemory / MEBIBYTE;
        long maxMemoryMiB = runtime.maxMemory() / MEBIBYTE;
        int pluginCount = this.commandRegistryProvider.getObject().size();
        return CommandResult.html("NnmBot 运行正常", new StatusDisplay(accountId, scope, uptimeText, javaVersion,
            "%d MiB / %d MiB".formatted(usedMemoryMiB, maxMemoryMiB), pluginCount));
    }

    /** 运行状态只展示一份，摘要不再重复全部数据。 */
    public record StatusDisplay(@JsonPropertyDescription("机器人账号") String accountId,
        @JsonPropertyDescription("会话") String scope, @JsonPropertyDescription("运行时长") String uptime,
        @JsonPropertyDescription("JVM") String javaVersion, @JsonPropertyDescription("内存") String memory,
        @JsonPropertyDescription("插件数量") int pluginCount) {
    }

    /**
     * 格式化时长。
     *
     * @param duration 本次操作的持续时间
     * @return 时长文本
     */
    private static String formatDuration(Duration duration) {
        long days = duration.toDays();
        long hours = duration.toHoursPart();
        long minutes = duration.toMinutesPart();
        long seconds = duration.toSecondsPart();
        if (days > 0) {
            return "%d天 %02d:%02d:%02d".formatted(days, hours, minutes, seconds);
        }
        return "%02d:%02d:%02d".formatted(hours, minutes, seconds);
    }

}
