package com.nnm.bot.warframe.plugin.runtime.riven;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandInput;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.plugin.runtime.market.WarframePriceTrendChart;
import com.nnm.bot.warframe.plugin.runtime.market.WarframePriceTrendChart.ChartedVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenPriceTrendVO;
import com.nnm.bot.warframe.runtime.service.riven.WarframeRivenPriceTrendService;
import jakarta.annotation.Resource;
import java.time.Duration;
import java.util.Optional;
import java.util.function.Supplier;

/** 按武器查询并展示七日紫卡挂牌价格资料。 */
@BotPluginCommand(code = WarframeCommandCodes.RIVEN_PRICE_TREND, matchType = MatchType.PREFIX)
public final class RivenPriceTrendPlugin extends BotPlugin<WarframeRivenPriceTrendVO, String> {
    /** 按拍卖武器身份取得价格资料。 */
    @Resource
    private WarframeRivenPriceTrendService trendService;

    @Override
    protected String usageText(CommandInvocation invocation) {
        return "格式：%s 武器名称，例如：%s 翁".formatted(invocation.matchedAlias(), invocation.matchedAlias());
    }

    @Override
    public Optional<Supplier<WarframeRivenPriceTrendVO>> preparation(CommandInvocation invocation,
        CommandInput<String> input) {
        String arguments =
            CharSequenceUtil.trimToEmpty(input.parameters() == null ? invocation.arguments() : input.parameters());
        if (arguments.isEmpty())
            return Optional.empty();
        return Optional.of(() -> trendService.find(arguments));
    }

    @Override
    public CommandResult handle(CommandInvocation invocation, WarframeRivenPriceTrendVO prepared, String parsed) {
        if (prepared == null)
            return CommandResult.rejected(usageText(invocation));
        String chart = WarframePriceTrendChart.dataUri(prepared.history().points(), Duration.ofDays(1));
        return CommandResult.html("紫卡价格走势", new ChartedVO<>(prepared, chart));
    }
}
