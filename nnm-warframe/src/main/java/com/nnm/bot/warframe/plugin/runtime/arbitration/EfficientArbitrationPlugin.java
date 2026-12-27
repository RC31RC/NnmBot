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
        ArbitrationScheduleDTO schedule = warframeArbitrationService.query(QueryType.COMMAND_TIMELINE);
        if (!schedule.ratingsAvailable() && !schedule.entries().isEmpty())
            return result(schedule, List.of(), RATINGS_PENDING);
        List<Map<String, Object>> rows =
            schedule.entries().stream().filter(entry -> entry.activation().isAfter(schedule.evaluatedAt()))
                .filter(EfficientArbitrationPlugin::isEfficient).limit(EFFICIENT_LIMIT)
                .map(entry -> row(entry, schedule.evaluatedAt(), null, null)).toList();
        return result(schedule, rows, rows.isEmpty() && !schedule.entries().isEmpty() ? "已收录排期中暂无 C 级及以上的后续任务。" : "");
    }
}
