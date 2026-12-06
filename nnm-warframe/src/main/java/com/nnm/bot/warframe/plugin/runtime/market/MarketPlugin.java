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
import com.nnm.bot.core.messaging.model.BotMarkdownMessage;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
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
import com.nnm.bot.warframe.plugin.runtime.market.WarframePriceTrendChart.ChartedVO;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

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
        return ReplyBlock.HtmlData.usage(
            "格式：%s [满级] [买家|卖家] [平台] 物品名称 [页码]；商品走势用 商品走势 [满级] 物品名称 [48H|90天]".formatted(invocation.matchedAlias()));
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

    /** 使用已采纳的市场目录解析商品及别名。 */
    @Resource
    private WarframeMarketItemMatcher itemMatcher;

    @Resource
    private WarframeMarketService marketService;

    /** 复用已确认的普通商品标识查询成交走势。 */
    @Resource
    private WarframeMarketProductTrendService trendService;

    /**
     * 执行市场插件命令，并组装可供回复层投递的数据。
     *
     * @param invocation 已经匹配的命令及其触发消息上下文
     * @param parsed 解析完成的
     * @return 包含业务状态和待回复内容的命令结果
     */
    @Override
    public CommandResult handle(CommandInvocation invocation, WarframeMarketCommandDTO parsed) {
        if (CharSequenceUtil.isBlank(parsed.itemInput())) {
            return CommandResult.rejected(usage(invocation));
        }
        List<WarframeMarketItemMatchDTO> matches = itemMatcher.match(parsed.itemInput());
        if (matches.size() > 1) {
            return CommandResult
                .rejected("物品名称存在多个候选，请输入更完整的名称：" + String.join("、", matches.stream().limit(MAX_CANDIDATES)
                    .map(WarframeMarketItemMatchDTO::item)
                    .map(row -> CharSequenceUtil.blankToDefault(row.localizedName(), row.officialName())).toList()));
        }
        String slug;
        if (matches.isEmpty()) {
            // 明确的 Market slug 可以直接查询尚未被本地快照采纳的商品。
            String explicit = parsed.itemInput().strip().toLowerCase(Locale.ROOT).replaceAll("\\s+", "_");
            if (!explicit.matches("[a-z0-9]+(?:_[a-z0-9]+)+"))
                return CommandResult.rejected("没有找到对应的 Warframe Market 物品，请输入物品名称或 Market URL 名称");
            slug = explicit;
        } else {
            WarframeOfficialNameDTO warframeOfficialName = matches.getFirst().item();
            slug = CharSequenceUtil.blankToDefault(warframeOfficialName.marketSlug(), warframeOfficialName.bkey());
        }
        if (parsed.trend() != null) {
            WarframeMarketProductTrendVO trend =
                trendService.find(new WarframeMarketProductTrendQuery(slug, parsed.maxLevel(), parsed.trend()))
                    .orElseThrow(() -> new BusinessException(MarketErrorCode.STATISTICS_UNAVAILABLE));
            Duration interval = parsed.trend() == TrendWindow.HOURS_48 ? Duration.ofHours(1) : Duration.ofDays(1);
            return CommandResult.html(ReplyScene.PRODUCT_TREND, null,
                new ChartedVO<>(trend, WarframePriceTrendChart.dataUri(trend.points(), interval)));
        }
        WarframeMarketOrderQuery query = new WarframeMarketOrderQuery(parsed.itemInput(), slug, parsed.platform(),
            parsed.filter(), parsed.maxLevel(), parsed.page(), false);
        Optional<WarframeMarketOrderPageDTO> orders = marketService.queryOrders(query);
        if (orders.isEmpty())
            return CommandResult.rejected("暂时无法获取市场订单，请稍后再试");
        WarframeMarketOrderPageDTO warframeMarketOrderPage = orders.get();
        WarframeMarketOrderVO display = WarframeMarketOrderVO.from(warframeMarketOrderPage);
        StringBuilder markdown =
            new StringBuilder("### ").append(display.itemName()).append("\n").append(display.pagination());
        if (CharSequenceUtil.isNotBlank(display.filter()))
            markdown.append("\n筛选：").append(display.filter());
        if (CharSequenceUtil.isNotBlank(display.lowestSellPrice()))
            markdown.append("\n最低售价：").append(display.lowestSellPrice());
        if (CharSequenceUtil.isNotBlank(display.highestBuyPrice()))
            markdown.append("\n最高收购价：").append(display.highestBuyPrice());
        return CommandResult.of(List.of(new ReplyBlock.HtmlData<>(display),
            new ReplyBlock.Markdown(BotMarkdownMessage.content(markdown.toString()), null),
            navigation(orderLinks(invocation.commandCode(), query, warframeMarketOrderPage))));
    }

    /**
     * 返回符合当前条件的订单{@code Links}集合。
     *
     * @param code 协议或业务定义中的编码
     * @param query 查询
     * @param data 业务输入中的Warframe Market订单页面
     * @return 匹配到的关联命令列表
     */
    private static List<RelatedCommand> orderLinks(String code, WarframeMarketOrderQuery query,
        WarframeMarketOrderPageDTO data) {
        String rank = query.maxLevel() ? " 满级" : "";
        String platform = CharSequenceUtil.isBlank(query.platform()) ? "" : " " + query.platform();
        String filter = query.filter() == OrderFilter.ALL ? "" : " " + query.filter().name().toLowerCase(Locale.ROOT);
        String arguments = query.marketSlug() + platform + filter + rank;
        List<RelatedCommand> links = new ArrayList<>();
        if (data.page() > 1)
            links.add(relatedQuery(code, "上一页", arguments + " " + (data.page() - 1)));
        if (data.hasNextPage())
            links.add(relatedQuery(code, "下一页", arguments + " " + (data.page() + 1)));
        links.add(relatedQuery(code, "价格走势", "走势 " + query.marketSlug() + rank));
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
        String arguments = CharSequenceUtil.trimToEmpty(raw);
        boolean isTrend = trendAlias || arguments.matches("^走势(?:\\s+.*)?$");
        if (!trendAlias && isTrend)
            arguments = arguments.substring("走势".length()).strip();
        if (isTrend) {
            TrendWindow trend = TrendWindow.DAYS_90;
            if (arguments.matches("(?i).*?(?:48\\s*(?:h|小时|时)|近期)$")) {
                trend = TrendWindow.HOURS_48;
                arguments = arguments.replaceFirst("(?i)(?:48\\s*(?:h|小时|时)|近期)$", "").strip();
            } else {
                arguments = arguments.replaceFirst("90天$", "").strip();
            }
            boolean max = arguments.startsWith("满级") || arguments.endsWith("满级");
            if (max)
                arguments = arguments.replaceAll("^满级|满级$", "").strip();
            return new WarframeMarketCommandDTO(arguments, "", OrderFilter.ALL, max, 1, trend);
        }
        String[] tokens = CharSequenceUtil.trim(CharSequenceUtil.emptyIfNull(raw)).split("\\s+");
        boolean maxLevel = false;
        OrderFilter filter = OrderFilter.ALL;
        String platform = "";
        List<String> item = new ArrayList<>();
        int page = 1;
        int end = tokens.length;
        if (end > 0 && PAGE_NUMBER.matcher(tokens[end - 1]).matches())
            page = pageNumber(tokens[--end]);
        for (int index = 0; index < end; index++) {
            String token = tokens[index];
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
        return new WarframeMarketCommandDTO(String.join(" ", item), platform, filter, maxLevel, page, null);
    }
}
