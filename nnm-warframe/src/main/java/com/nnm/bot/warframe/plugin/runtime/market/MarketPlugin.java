package com.nnm.bot.warframe.plugin.runtime.market;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.core.messaging.model.RelatedCommand;
import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.CommandTargetDTO;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.constant.CommandTemplateScene.Common;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.OrderFilter;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketCommandDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketOrderPageDTO;
import com.nnm.bot.warframe.runtime.pojo.query.market.WarframeMarketOrderQuery;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeMarketOrderVO;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeMarketTemplateVO;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketService;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeWorldStateRecordEnrichmentService;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;

/** 市场命令入口：解析语法和物品别名，将查询对象交给统一 Market Service。 */
@BotPluginCommand(code = WarframeCommandCodes.MARKET, matchType = MatchType.PREFIX)
// 订单来自 Warframe Market API；商品身份从官方目录与人工别名/术语白名单解析。
public class MarketPlugin extends AbstractMarketItemPlugin {

    /**
     * 提供命令的使用说明回复块。
     *
     * @param invocation 已经匹配的命令及其触发消息上下文
     * @return 命令的使用说明回复块
     */
    @Override
    public ReplyBlock.HtmlData<?> usage(CommandInvocation invocation) {
        return ReplyBlock.HtmlData.usage("「%s 物品名」同时查询买卖双方。可选买家、卖家、满级、平台和页码。".formatted(invocation.matchedAlias()));
    }

    /** 独立的走势参数可以出现在物品名前后，不把商品名中的子串当作指令。 */
    @Override
    public CommandTargetDTO argumentTarget(String arguments) {
        if (!arguments.contains("走势"))
            return null;
        Matcher token = TREND_ARGUMENT.matcher(arguments);
        return token.find() ? new CommandTargetDTO(WarframeCommandCodes.MARKET_TREND, token.replaceAll("").strip())
            : null;
    }

    /** {@inheritDoc} */
    @Override
    public String resultUsage(CommandInvocation invocation) {
        return "「%1$s 卖家 拉特昂 2」".formatted(invocation.matchedAlias());
    }

    /** {@inheritDoc} */
    @Override
    public WarframeMarketCommandDTO parse(CommandInvocation invocation) {
        return parseQuery(invocation.arguments(), false);
    }

    /** 当前在售和收购订单。 */
    @Resource
    private WarframeMarketService warframeMarketService;

    /** 从受管图标映射获取市场标题底纹。 */
    @Resource
    private WarframeWorldStateRecordEnrichmentService warframeWorldStateRecordEnrichmentService;

    /** {@inheritDoc} */
    @Override
    protected CommandResult queryProduct(WarframeMarketCommandDTO parsed, String slug) {
        WarframeMarketOrderQuery query = new WarframeMarketOrderQuery(parsed.itemInput(), slug, parsed.platform(),
            parsed.filter(), parsed.maxLevel(), parsed.page(), false);
        Optional<WarframeMarketOrderPageDTO> orders = warframeMarketService.queryOrders(query);
        if (orders.isEmpty())
            return CommandResult.rejected("暂时无法获取市场订单，请稍后再试");
        WarframeMarketOrderPageDTO warframeMarketOrderPage = orders.get();
        if (warframeMarketOrderPage.orders().isEmpty())
            return null;
        WarframeMarketOrderVO display = WarframeMarketOrderVO.from(warframeMarketOrderPage);
        List<ReplyBlock> blocks = new ArrayList<>();
        blocks.add(new ReplyBlock.HtmlData<>(Common.PRIMARY, display, null,
            order -> new WarframeMarketTemplateVO<>(order, platinumIcon(), order.ducats() == null ? null : ducatsIcon(),
                reputationIcon(),
                warframeWorldStateRecordEnrichmentService.commandImage(WarframeCommandCodes.MARKET))));
        OrderFilter contactSide = parsed.filter() == OrderFilter.BUY ? OrderFilter.BUY : OrderFilter.SELL;
        warframeMarketOrderPage.orders().stream()
            .filter(order -> contactSide.accepts(order.orderType()) && CharSequenceUtil.isNotBlank(order.userName())
                && order.platinum() > 0)
            .findFirst()
            .ifPresent(order -> blocks.add(new ReplyBlock.Text(
                MarketTradeWhisper.order(display.itemName(), warframeMarketOrderPage.item(), order, contactSide), true,
                List.of())));
        blocks.add(navigation(2, orderLinks(WarframeCommandCodes.MARKET, query, warframeMarketOrderPage)));
        return CommandResult.of(blocks);
    }

    /**
     * 返回符合当前条件的订单{@code Links}集合。
     *
     * @param code 协议或业务定义中的编码
     * @param warframeMarketOrderQuery 查询
     * @param warframeMarketOrderPageDTO 业务输入中的Warframe Market订单页面
     * @return 匹配到的关联命令列表
     */
    private static List<RelatedCommand> orderLinks(String code, WarframeMarketOrderQuery warframeMarketOrderQuery,
        WarframeMarketOrderPageDTO warframeMarketOrderPageDTO) {
        String rank = warframeMarketOrderQuery.maxLevel() ? " 满级" : "";
        String platform = CharSequenceUtil.isBlank(warframeMarketOrderQuery.platform()) ? ""
            : " " + warframeMarketOrderQuery.platform();
        String filter = warframeMarketOrderQuery.filter() == OrderFilter.ALL ? ""
            : " " + warframeMarketOrderQuery.filter().name().toLowerCase(Locale.ROOT);
        String arguments = warframeMarketOrderQuery.marketSlug() + platform + filter + rank;
        List<RelatedCommand> links = new ArrayList<>();
        if (warframeMarketOrderPageDTO.page() > 1)
            links.add(relatedQuery(code, "上一页", arguments + " " + (warframeMarketOrderPageDTO.page() - 1)));
        if (warframeMarketOrderPageDTO.hasNextPage())
            links.add(relatedQuery(code, "下一页", arguments + " " + (warframeMarketOrderPageDTO.page() + 1)));
        links
            .add(relatedQuery(WarframeCommandCodes.MARKET_TREND, "价格走势", warframeMarketOrderQuery.marketSlug() + rank));
        return links;
    }
}
