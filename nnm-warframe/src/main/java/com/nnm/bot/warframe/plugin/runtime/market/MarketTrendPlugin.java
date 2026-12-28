package com.nnm.bot.warframe.plugin.runtime.market;

import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.plugin.runtime.market.WarframePriceTrendChart.ChartedVO;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.MarketErrorCode;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.TrendWindow;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketCommandDTO;
import com.nnm.bot.warframe.runtime.pojo.query.market.WarframeMarketProductTrendQuery;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeMarketProductTrendVO;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketProductTrendService;
import jakarta.annotation.Resource;
import java.time.Duration;

/** 商品成交走势使用独立的命令、模板和准入配置。 */
@BotPluginCommand(code = WarframeCommandCodes.MARKET_TREND, matchType = MatchType.PREFIX)
public class MarketTrendPlugin extends AbstractMarketItemPlugin {
    /** 读取商品的已成交统计。 */
    @Resource
    private WarframeMarketProductTrendService warframeMarketProductTrendService;

    /** {@inheritDoc} */
    @Override
    public ReplyBlock.HtmlData<?> usage(CommandInvocation invocation) {
        return ReplyBlock.HtmlData.usage("「%s 物品名」默认查看 90 天成交，可指定 48H 和满级。".formatted(invocation.matchedAlias()));
    }

    /** {@inheritDoc} */
    @Override
    public String resultUsage(CommandInvocation invocation) {
        return "「%1$s 48H 拉特昂」「%1$s 满级 次要·爆发 90天」".formatted(invocation.matchedAlias());
    }

    /** {@inheritDoc} */
    @Override
    public WarframeMarketCommandDTO parse(CommandInvocation invocation) {
        return parseQuery(invocation.arguments(), true);
    }

    /** {@inheritDoc} */
    @Override
    protected CommandResult queryProduct(WarframeMarketCommandDTO parsed, String slug) {
        WarframeMarketProductTrendVO trend = warframeMarketProductTrendService
            .find(new WarframeMarketProductTrendQuery(slug, parsed.maxLevel(), parsed.trend()))
            .orElseThrow(() -> new BusinessException(MarketErrorCode.STATISTICS_UNAVAILABLE));
        return CommandResult.htmlWithTemplate(trend, data -> {
            Duration interval = data.window() == TrendWindow.HOURS_48 ? Duration.ofHours(1) : Duration.ofDays(1);
            return new ChartedVO<>(data, WarframePriceTrendChart.dataUri(data.points(), interval), platinumIcon());
        });
    }
}
