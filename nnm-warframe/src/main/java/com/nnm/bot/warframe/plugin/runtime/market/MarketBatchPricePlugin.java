package com.nnm.bot.warframe.plugin.runtime.market;

import com.nnm.bot.core.messaging.service.MessageInputService;
import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.PagedCommand;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.plugin.WarframeCommandChoices;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketBatchResultDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketItemMatchDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketScreenshotDTO;
import com.nnm.bot.warframe.runtime.pojo.query.market.WarframeMarketBatchPriceQuery;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeMarketBatchPriceVO;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketBatchPriceService;
import jakarta.annotation.Resource;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.BATCH_PRICE_LIMIT;

/** 查价入口，图片读取和 OCR 在前置阶段完成，行情由市场服务统一查询。 */
@BotPluginCommand(code = WarframeCommandCodes.MARKET_BATCH_PRICE, matchType = MatchType.PREFIX)
public final class MarketBatchPricePlugin extends BotPlugin<WarframeMarketBatchPriceQuery> implements PagedCommand {
    private static final Pattern ITEM_SEPARATOR = Pattern.compile("[,，;；、\\r\\n]+");

    /** 共用平台图片和引用读取入口。 */
    @Resource
    private MessageInputService messageInputService;
    /** 恢复截图物品名并查询市场成交行情。 */
    @Resource
    private WarframeMarketBatchPriceService warframeMarketBatchPriceService;

    /** {@inheritDoc} */
    @Override
    public ReplyBlock.HtmlData<?> usage(CommandInvocation invocation) {
        String alias = invocation.matchedAlias();
        return ReplyBlock.HtmlData.usage("发送「%s 传说核心，Saryn Prime 蓝图」，物品用逗号或换行分隔。".formatted(alias) + "也可发送「" + alias
            + "」并附上或引用物品截图，库存超过 4 格自动合计，奖励选择界面只列单价。");
    }

    /** {@inheritDoc} 结果模板展示当前触发词的简短示例。 */
    @Override
    public String resultUsage(CommandInvocation invocation) {
        return "「%1$s 传说核心，Saryn Prime 蓝图」".formatted(invocation.matchedAlias());
    }

    /** {@inheritDoc} 批量查价也支持直接附图或引用截图。 */
    @Override
    public boolean acceptsImageInput() {
        return true;
    }

    /** {@inheritDoc} */
    @Override
    public WarframeMarketBatchPriceQuery parse(CommandInvocation invocation) {
        Set<String> names = new LinkedHashSet<>();
        Arrays.stream(ITEM_SEPARATOR.split(invocation.arguments())).map(String::strip).filter(name -> !name.isEmpty())
            .forEach(names::add);
        WarframeMarketScreenshotDTO screenshot =
            messageInputService.readFirstImage(invocation).map(warframeMarketBatchPriceService::readScreenshot)
                .orElseGet(() -> new WarframeMarketScreenshotDTO(List.of(), false));
        long distinctNames = Stream.concat(names.stream(), screenshot.names().stream()).distinct().count();
        return distinctNames == 0 || distinctNames > BATCH_PRICE_LIMIT ? null
            : new WarframeMarketBatchPriceQuery(List.copyOf(names), screenshot);
    }

    /** {@inheritDoc} */
    @Override
    public CommandResult handle(CommandInvocation invocation,
        WarframeMarketBatchPriceQuery warframeMarketBatchPriceQuery) {
        if (warframeMarketBatchPriceQuery == null)
            return null;
        WarframeMarketBatchResultDTO batch = warframeMarketBatchPriceService.quote(warframeMarketBatchPriceQuery);
        if (!batch.choices().isEmpty())
            return WarframeCommandChoices.select(invocation, batch.choices(), WarframeMarketItemMatchDTO::displayName,
                choice -> warframeMarketBatchPriceQuery.names().stream()
                    .map(name -> name.equals(batch.unresolvedName()) ? choice.productSlug() : name)
                    .collect(Collectors.joining("，")));
        WarframeMarketBatchPriceVO prices = batch.prices();
        return prices.matched() ? CommandResult.htmlWithFallback(prices, prices.summary()) : null;
    }
}
