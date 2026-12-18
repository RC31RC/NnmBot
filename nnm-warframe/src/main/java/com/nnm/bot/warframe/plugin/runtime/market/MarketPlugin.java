package com.nnm.bot.warframe.plugin.runtime.market;

import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketItemMatchDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketOrderPageDTO;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.api.RelatedCommand;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.constant.WarframeCommandInputConstants;
import com.nnm.bot.warframe.plugin.WarframeCommandArguments;
import com.nnm.bot.warframe.constant.WarframeCommandInputConstants.BareNumber;
import com.nnm.bot.warframe.plugin.WarframeCommandArguments.PagedInput;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeMarketOrderVO;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.OrderFilter;
import com.nnm.bot.warframe.runtime.pojo.query.market.WarframeMarketOrderQuery;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketCommandDTO;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketService;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketItemMatcher;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameDTO;
import jakarta.annotation.Resource;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.ReplyScene;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.MarketErrorCode;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.TrendWindow;
import com.nnm.bot.warframe.runtime.pojo.query.market.WarframeMarketProductTrendQuery;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeMarketProductTrendVO;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketProductTrendService;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeWorldStateRecordEnrichmentService;
import com.nnm.bot.warframe.plugin.runtime.market.WarframePriceTrendChart.ChartedVO;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/** 市场命令入口：解析语法和物品别名，将查询对象交给统一 Market Service。 */
@BotPluginCommand(code = WarframeCommandCodes.MARKET, matchType = MatchType.PREFIX)
// 订单来自 Warframe Market API；商品身份从官方目录与人工别名/术语白名单解析。
public class MarketPlugin extends AbstractMarketPlugin<WarframeMarketCommandDTO> {

    /**
     * 提供命令的使用说明回复块。
     *
     * @param invocation 已经匹配的命令及其触发消息上下文
     * @return 命令的使用说明回复块
     */
    @Override
    public ReplyBlock.HtmlData<?> usage(CommandInvocation invocation) {
        if ("商品走势".equals(invocation.matchedAlias()))
            return ReplyBlock.HtmlData.usage("「商品走势 物品名」默认查看 90 天成交，输入「商品走势 48H 拉特昂」查看近期走势。");
        return ReplyBlock.HtmlData.usage("「%s 物品名」同时查询买卖双方。可选买家、卖家、满级、平台和页码。".formatted(invocation.matchedAlias()));
    }

    /** {@inheritDoc} 商品走势展示时间窗口和等级选项，订单保留卖家与走势入口。 */
    @Override
    public String resultUsage(CommandInvocation invocation) {
        if (parse(invocation).trend() != null)
            return "「商品走势 48H 拉特昂」「商品走势 满级 次要·爆发 90天」";
        return "「wm 卖家 拉特昂 2」\n「商品走势 48H 拉特昂」";
    }

    /**
     * 取得已匹配的命令参数，供业务命令解析。
     *
     * @param invocation 当前命令调用
     * @return 已规范化的命令参数
     */
    @Override
    public WarframeMarketCommandDTO parse(CommandInvocation invocation) {
        return parseQuery(invocation.arguments(), "商品走势".equals(invocation.matchedAlias()));
    }

    private static final Set<String> PLATFORMS = Set.of("pc", "ps4", "xbox", "switch", "mobile");
    private static final Pattern TRAILING_TEXT_MENTIONS = Pattern.compile("(?U)(?<!\\S)@[^\\s@]+(?:\\s+@[^\\s@]+)*$");

    /** 使用已采纳的市场目录解析商品及别名。 */
    @Resource
    private WarframeMarketItemMatcher warframeMarketItemMatcher;

    @Resource
    private WarframeMarketService warframeMarketService;

    /** 复用已确认的普通商品标识查询成交走势。 */
    @Resource
    private WarframeMarketProductTrendService warframeMarketProductTrendService;

    /** 从受管图标映射获取市场标题底纹。 */
    @Resource
    private WarframeWorldStateRecordEnrichmentService warframeWorldStateRecordEnrichmentService;

    /**
     * 执行市场插件命令，并组装可供回复层投递的数据。
     *
     * @param invocation 已经匹配的命令及其触发消息上下文
     * @param parsed 解析完成的
     * @return 包含业务状态和待回复内容的命令结果
     */
    @Override
    public CommandResult handle(CommandInvocation invocation, WarframeMarketCommandDTO parsed) {
        if (CharSequenceUtil.isBlank(parsed.itemInput())
            || parsed.itemInput().length() > WarframeCommandInputConstants.MAX_QUERY_LENGTH)
            return null;
        List<WarframeMarketItemMatchDTO> matches = warframeMarketItemMatcher.match(parsed.itemInput());
        if (matches.size() > 1)
            return null;
        String slug;
        if (matches.isEmpty()) {
            // 明确的 Market slug 可以直接查询尚未被本地快照采纳的商品。
            String explicit = parsed.itemInput().strip().toLowerCase(Locale.ROOT).replaceAll("\\s+", "_");
            if (!explicit.matches("[a-z0-9]+(?:_[a-z0-9]+)+"))
                return null;
            slug = explicit;
        } else {
            WarframeOfficialNameDTO warframeOfficialName = matches.getFirst().item();
            slug = CharSequenceUtil.blankToDefault(warframeOfficialName.marketSlug(), warframeOfficialName.bkey());
        }
        try {
            return queryProduct(invocation.commandCode(), parsed, slug);
        } catch (BusinessException failure) {
            if (failure.getCode() == MarketErrorCode.ITEM_NOT_FOUND.getCode())
                return null;
            throw failure;
        }
    }

    /** 以解析后的商品标识执行走势或订单查询，附上当前页可用的购买指令和导航。 */
    private CommandResult queryProduct(String commandCode, WarframeMarketCommandDTO parsed, String slug) {
        if (parsed.trend() != null) {
            WarframeMarketProductTrendVO trend = warframeMarketProductTrendService
                .find(new WarframeMarketProductTrendQuery(slug, parsed.maxLevel(), parsed.trend()))
                .orElseThrow(() -> new BusinessException(MarketErrorCode.STATISTICS_UNAVAILABLE));
            Duration interval = parsed.trend() == TrendWindow.HOURS_48 ? Duration.ofHours(1) : Duration.ofDays(1);
            return CommandResult.html(ReplyScene.PRODUCT_TREND, null,
                new ChartedVO<>(trend, WarframePriceTrendChart.dataUri(trend.points(), interval), platinumIcon()));
        }
        WarframeMarketOrderQuery query = new WarframeMarketOrderQuery(parsed.itemInput(), slug, parsed.platform(),
            parsed.filter(), parsed.maxLevel(), parsed.page(), false);
        Optional<WarframeMarketOrderPageDTO> orders = warframeMarketService.queryOrders(query);
        if (orders.isEmpty())
            return CommandResult.rejected("暂时无法获取市场订单，请稍后再试");
        WarframeMarketOrderPageDTO warframeMarketOrderPage = orders.get();
        if (warframeMarketOrderPage.orders().isEmpty())
            return null;
        WarframeMarketOrderVO display = WarframeMarketOrderVO.from(warframeMarketOrderPage, platinumIcon(),
            warframeMarketOrderPage.exchangeDucats() == null ? null : ducatsIcon(), reputationIcon(),
            warframeWorldStateRecordEnrichmentService.commandImage(WarframeCommandCodes.MARKET));
        List<ReplyBlock> blocks = new ArrayList<>();
        blocks.add(new ReplyBlock.HtmlData<>(display));
        OrderFilter contactSide = parsed.filter() == OrderFilter.BUY ? OrderFilter.BUY : OrderFilter.SELL;
        warframeMarketOrderPage.orders().stream()
            .filter(order -> contactSide.accepts(order.orderType()) && CharSequenceUtil.isNotBlank(order.userName())
                && order.platinum() > 0)
            .findFirst()
            .ifPresent(order -> blocks.add(new ReplyBlock.Text(
                MarketTradeWhisper.order(display.itemName(), warframeMarketOrderPage.item(), order, contactSide),
                true)));
        blocks.add(navigation(2, orderLinks(commandCode, query, warframeMarketOrderPage)));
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
        links.add(relatedQuery(code, "价格走势", "走势 " + warframeMarketOrderQuery.marketSlug() + rank));
        return links;
    }

    /**
     * 将尾部页码、平台、买卖方向和满级开关从物品名称中分离，页码为 1-based。
     *
     * @param raw 原始。
     * @return 游戏资料市场订单查询对象。
     */
    static WarframeMarketCommandDTO parseQuery(String raw) {
        return parseQuery(raw, false);
    }

    /**
     * 解析查询。
     *
     * @param raw 原始
     * @param trendAlias 趋势别名
     * @return Warframe Market命令
     */
    private static WarframeMarketCommandDTO parseQuery(String raw, boolean trendAlias) {
        String arguments = TRAILING_TEXT_MENTIONS.matcher(CharSequenceUtil.trimToEmpty(raw)).replaceFirst("").strip();
        String shortWindow = "(?:48\\s*(?:h|小时|时)|近期)";
        boolean isTrend = trendAlias || List.of(arguments.split("\\s+")).contains("走势");
        TrendWindow trend = null;
        if (isTrend) {
            arguments = arguments.replaceAll("(?<!\\S)走势(?!\\S)", "").strip();
            String shortWindowOption = "(?i)(?<!\\S)" + shortWindow + "(?!\\S)|" + shortWindow + "$";
            trend = Pattern.compile(shortWindowOption).matcher(arguments).find() ? TrendWindow.HOURS_48
                : TrendWindow.DAYS_90;
            arguments = arguments.replaceAll(shortWindowOption, "").replaceAll("90天(?!\\S)", "").strip();
        }
        PagedInput page = WarframeCommandArguments.page(arguments, isTrend ? BareNumber.NONE : BareNumber.ANY);
        if (page.page() == 0)
            return new WarframeMarketCommandDTO("", "", OrderFilter.ALL, false, 1, null);
        boolean maxLevel = false;
        OrderFilter filter = OrderFilter.ALL;
        String platform = "";
        List<String> item = new ArrayList<>();
        for (String input : page.words()) {
            String token = input;
            // 中文开关允许连写；英文 max 仍要求独立参数，避免破坏物品名称。
            if (token.startsWith("满级") || token.endsWith("满级")) {
                maxLevel = true;
                token = token.replaceAll("^满级|满级$", "");
            }
            String normalized = token.toLowerCase(Locale.ROOT);
            if ("满级".equals(token) || "max".equals(normalized)) {
                maxLevel = true;
            } else if (Set.of("购买", "买家", "buy").contains(normalized)) {
                filter = OrderFilter.BUY;
            } else if (Set.of("出售", "卖家", "sell").contains(normalized)) {
                filter = OrderFilter.SELL;
            } else if (PLATFORMS.contains(normalized)) {
                platform = normalized;
            } else if (CharSequenceUtil.isNotBlank(token)) {
                item.add(token);
            }
        }
        return new WarframeMarketCommandDTO(String.join(" ", item), platform, filter, maxLevel, page.page(), trend);
    }
}
