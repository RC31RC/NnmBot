package com.nnm.bot.warframe.plugin.runtime.arbitration;

import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.runtime.constant.ArbitrationConstants.QueryType;
import com.nnm.bot.warframe.runtime.pojo.dto.arbitration.ArbitrationScheduleDTO;
import java.util.List;
import java.util.Map;

/** 查看最多 24 场尚未开始且评级达到 C 的仲裁。 */
@BotPluginCommand(code = WarframeCommandCodes.EFFICIENT_ARBITRATION)
public class EfficientArbitrationPlugin extends AbstractArbitrationCommandPlugin {
    private static final int EFFICIENT_LIMIT = 24;

    /** {@inheritDoc} 使用社区效率评级查询未来排期。 */
    @Override
    public CommandResult handle(CommandInvocation invocation, Void parsed) {
        ArbitrationScheduleDTO schedule = arbitrationService.query(QueryType.COMMAND_TIMELINE);
        List<Map<String, Object>> rows = schedule.entries().stream()
            .filter(entry -> entry.activation().isAfter(schedule.evaluatedAt()))
            .filter(EfficientArbitrationPlugin::isEfficient).limit(EFFICIENT_LIMIT)
            .map(entry -> row(entry, schedule.evaluatedAt(), null, null)).toList();
        return result(schedule, rows, " 接下来 C 级及以上的任务最多展示 %d 场，本次查到 %d 场。"
            .formatted(EFFICIENT_LIMIT, rows.size()));
    }
}
