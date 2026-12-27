package com.nnm.bot.core.plugin.system;

import com.nnm.bot.core.plugin.constant.SystemCommandCodes;

import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.registry.CommandRegistry;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.core.plugin.registry.RuntimeCommand;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.ObjectProvider;

import java.lang.management.ManagementFactory;
import java.time.Duration;
import java.util.List;

/** 以结构化卡片展示机器人进程和命令注册状态。 */
@BotPluginCommand(code = SystemCommandCodes.STATUS, matchType = MatchType.EXACT)
public class StatusPlugin extends BotPlugin<Void> {

    private static final long MEBIBYTE = 1024L * 1024L;
    /** 仅读取本机已有仪表，不额外探测 Redis 和数据库。 */
    @Resource
    private MeterRegistry meterRegistry;
    /** 命令注册快照。 */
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
        List<RuntimeCommand> commands = commandRegistryProvider.getObject().commands();
        long enabled = commands.stream().filter(command -> command.configuration().enabled()).count();
        Integer active = gauge("hikaricp.connections.active", 1);
        Integer maximum = gauge("hikaricp.connections.max", 1);
        Integer poolPercent =
            active != null && maximum != null && maximum > 0 ? (int)Math.round(100.0 * active / maximum) : null;
        StatusVO status = new StatusVO(accountId, scope, uptimeText, javaVersion,
            "%d / %d MiB".formatted(usedMemoryMiB, maxMemoryMiB), commands.size(), enabled,
            (int)Math.round(100.0 * usedMemory / runtime.maxMemory()), gauge("process.cpu.usage", 100),
            runtime.availableProcessors(), active, maximum, poolPercent, gauge("hikaricp.connections.pending", 1));
        return CommandResult.htmlWithFallback(status,
            "本机运行 " + uptimeText + " · JVM 堆 " + status.memory() + " · 启用命令 " + enabled + "/" + commands.size());
    }

    /** CPU 使用率按比例读取。首次采样或仪表未注册时保留未知值。 */
    private Integer gauge(String name, int scale) {
        Gauge gauge = meterRegistry.find(name).gauge();
        double value = gauge == null ? Double.NaN : gauge.value();
        return Double.isFinite(value) && value >= 0 ? (int)Math.round(value * scale) : null;
    }

    /** 本次回复所在进程的即时指标，连接数不等于集群预算。 */
    public record StatusVO(String accountId, String scope, String uptime, String javaVersion, String memory,
        int pluginCount, long enabledCount, int heapPercent, Integer cpuPercent, int processors,
        Integer activeConnections, Integer maxConnections, Integer poolPercent, Integer pendingConnections) {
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
