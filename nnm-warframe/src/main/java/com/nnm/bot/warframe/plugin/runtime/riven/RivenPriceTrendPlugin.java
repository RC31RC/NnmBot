package com.nnm.bot.warframe.plugin.runtime.riven;

import com.nnm.bot.core.plugin.api.PagedCommand;
import com.nnm.bot.warframe.plugin.WarframeCommandChoices;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionWeaponDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenSelectionDTO;
import static com.nnm.bot.warframe.runtime.constant.WarframeWorldStateDisplayConstants.PLATINUM_CURRENCY_KEY;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.plugin.runtime.market.WarframePriceTrendChart;
import com.nnm.bot.warframe.plugin.runtime.market.WarframePriceTrendChart.ChartedVO;
import com.nnm.bot.warframe.runtime.constant.WarframeRivenErrorCode;
import com.nnm.bot.warframe.runtime.mapper.market.WarframeCurrencyIconMapper;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenPriceTrendVO;
import com.nnm.bot.warframe.runtime.service.riven.WarframeRivenPriceTrendService;
import jakarta.annotation.Resource;
import java.time.Duration;

/** 按武器查询并展示七日紫卡挂牌价格资料。 */
@BotPluginCommand(code = WarframeCommandCodes.RIVEN_PRICE_TREND, matchType = MatchType.PREFIX)
public final class RivenPriceTrendPlugin extends BotPlugin<String> implements PagedCommand {
    /** 按拍卖武器身份取得价格资料。 */
    @Resource
    private WarframeRivenPriceTrendService warframeRivenPriceTrendService;
    /** 解析价格图表和摘要使用的白金图标。 */
    @Resource
    private WarframeCurrencyIconMapper warframeCurrencyIconMapper;

    /**
     * 提供命令的使用说明回复块。
     *
     * @param invocation 已经匹配的命令及其触发消息上下文
     * @return 命令的使用说明回复块
     */
    @Override
    public ReplyBlock.HtmlData<?> usage(CommandInvocation invocation) {
        return ReplyBlock.HtmlData
            .usage("格式：%s 武器名称，例如：%s 翁".formatted(invocation.matchedAlias(), invocation.matchedAlias()));
    }

    /** {@inheritDoc} 结果模板展示当前触发词的简短示例。 */
    @Override
    public String resultUsage(CommandInvocation invocation) {
        return "「%1$s 翁」「%1$s 伯斯顿」".formatted(invocation.matchedAlias());
    }

    /**
     * 返回解析。
     *
     * @param invocation 已经匹配的命令及其触发消息上下文
     * @return 解析文本
     */
    @Override
    public String parse(CommandInvocation invocation) {
        return invocation.arguments();
    }

    /**
     * 执行紫卡价格趋势插件命令，并组装可供回复层投递的数据。
     *
     * @param invocation 已经匹配的命令及其触发消息上下文
     * @param arguments 参数
     * @return 包含业务状态和待回复内容的命令结果
     */
    @Override
    public CommandResult handle(CommandInvocation invocation, String arguments) {
        if (CharSequenceUtil.isBlank(arguments))
            return null;
        WarframeRivenSelectionDTO<WarframeRivenPriceTrendVO> selection;
        try {
            selection = warframeRivenPriceTrendService.find(arguments.strip());
        } catch (BusinessException failure) {
            if (failure.getCode() == WarframeRivenErrorCode.WEAPON_NOT_FOUND.getCode())
                return null;
            throw failure;
        }
        if (!selection.choices().isEmpty())
            return WarframeCommandChoices.select(invocation, selection.choices(),
                WarframeMarketAuctionWeaponDTO::displayName, WarframeMarketAuctionWeaponDTO::slug);
        return CommandResult.htmlWithTemplate(selection.value(),
            data -> new ChartedVO<>(data, WarframePriceTrendChart.dataUri(data.history().points(), Duration.ofDays(1)),
                warframeCurrencyIconMapper.resolve(PLATINUM_CURRENCY_KEY)));
    }
}
