package com.nnm.bot.warframe.plugin.runtime.market;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.core.messaging.model.RelatedCommand;
import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.PagedCommand;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.constant.CommandTemplateScene.Common;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.plugin.WarframeCommandChoices;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.AuctionType;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeAuctionWeaponDetailsDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionInputDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionPageDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionWeaponDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeRivenAuctionParseDTO.AmbiguousWeaponDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeRivenAuctionParseDTO.ResolvedDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeRivenAuctionParseDTO;
import com.nnm.bot.warframe.runtime.pojo.query.market.WarframeMarketAuctionQuery;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeMarketAuctionVO;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeMarketTemplateVO;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketService;
import com.nnm.bot.warframe.runtime.service.market.WarframeRivenAuctionInputService;
import com.nnm.bot.warframe.runtime.service.riven.WarframeRivenAuctionReviewService;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.nnm.bot.warframe.persistent.official.constant.WarframeTextIconKeys.RIVEN;

/** 拍卖命令公共入口：按拍卖目录识别武器，将武器、词条和页码封装为查询对象。 */
@BotPluginCommand(code = WarframeCommandCodes.MARKET_RIVEN, matchType = MatchType.PREFIX)
// 拍卖目录来自 Warframe Market API；属性取官方定义，组合别名取人工紫卡别名白名单。
public final class MarketRivenPlugin extends AbstractMarketPlugin<WarframeMarketAuctionInputDTO>
    implements PagedCommand {
    private static final String OFFLINE = "离线";
    private static final int MAX_RIVEN_QUERY_LENGTH = 500;

    /**
     * 提供命令的使用说明回复块。
     *
     * @param invocation 已经匹配的命令及其触发消息上下文
     * @return 命令的使用说明回复块
     */
    @Override
    public ReplyBlock.HtmlData<?> usage(CommandInvocation invocation) {
        return ReplyBlock.HtmlData
            .usage("「%s 武器名 [词条] [离线] [页码]」默认仅看在线或游戏中的卖家。最多筛选三个正面和一个负面词条，页码放在最后。".formatted(invocation.matchedAlias()));
    }

    /** {@inheritDoc} 命令结果头部只保留一个带词条及页码的简短示例。 */
    @Override
    public String resultUsage(CommandInvocation invocation) {
        return "「%s 多重 野猪 2」".formatted(invocation.matchedAlias());
    }

    /**
     * 取得已匹配的命令参数，供业务命令解析。
     *
     * @param invocation 当前命令调用
     * @return 已规范化的命令参数
     */
    @Override
    public WarframeMarketAuctionInputDTO parse(CommandInvocation invocation) {
        String input = CharSequenceUtil.trimToEmpty(invocation.arguments());
        if (input.length() > MAX_RIVEN_QUERY_LENGTH)
            return null;
        return auctionInput(input);
    }

    /** 在已经获取的武器目录中解析武器与筛选词条。 */
    @Resource
    private WarframeRivenAuctionInputService warframeRivenAuctionInputService;
    /** 负责目录获取、拍卖筛选和分页，命令不直接调用 HTTP。 */
    @Resource
    private WarframeMarketService warframeMarketService;
    /** 对当前页的每张卡复用紫卡分析参考区间。 */
    @Resource
    private WarframeRivenAuctionReviewService warframeRivenAuctionReviewService;

    /**
     * 执行市场紫卡插件命令，并组装可供回复层投递的数据。
     *
     * @param invocation 已经匹配的命令及其触发消息上下文
     * @param parsed 待匹配的武器、词条和拍卖页码
     * @return 包含业务状态和待回复内容的命令结果
     */
    @Override
    public CommandResult handle(CommandInvocation invocation, WarframeMarketAuctionInputDTO parsed) {
        String type = AuctionType.RIVEN.getCode();
        if (parsed == null)
            return null;
        List<WarframeMarketAuctionWeaponDTO> weapons = warframeMarketService.fetchAuctionWeapons(type);
        if (CollUtil.isEmpty(weapons)) {
            return CommandResult.rejected("暂时无法获取拍卖武器目录，请稍后再试");
        }
        boolean offlineOnly = OFFLINE.equals(parsed.tokens().getLast());
        List<String> tokens = offlineOnly ? parsed.tokens().subList(0, parsed.tokens().size() - 1) : parsed.tokens();
        if (tokens.isEmpty())
            return null;
        WarframeRivenAuctionParseDTO selection = warframeRivenAuctionInputService.parse(tokens, weapons);
        if (selection instanceof AmbiguousWeaponDTO ambiguous) {
            // 武器目录可确定并列候选，点击后才查询该武器的实际挂牌。
            List<String> filters = new ArrayList<>(ambiguous.filters());
            if (offlineOnly)
                filters.add(OFFLINE);
            if (parsed.page() > 1)
                filters.add(Integer.toString(parsed.page()));
            String suffix = filters.isEmpty() ? "" : " " + String.join(" ", filters);
            return WarframeCommandChoices.select(invocation, ambiguous.candidates(),
                WarframeMarketAuctionWeaponDTO::displayName, candidate -> candidate.slug() + suffix);
        }
        if (!(selection instanceof ResolvedDTO criteria))
            return null;
        WarframeMarketAuctionWeaponDTO weapon = criteria.weapon();
        List<String> positive = criteria.positiveStats();
        List<String> negative = criteria.negativeStats();
        boolean requireNegative = criteria.requireNegative();
        WarframeMarketAuctionQuery query = new WarframeMarketAuctionQuery(type, weapon.displayName(), weapon.slug(),
            positive, negative, parsed.page(), requireNegative, offlineOnly);
        Optional<WarframeMarketAuctionPageDTO> auctions = warframeMarketService.queryAuctions(query);
        if (auctions.isEmpty())
            return CommandResult.rejected("暂时无法获取市场拍卖数据，请稍后再试");
        WarframeMarketAuctionPageDTO warframeMarketAuctionPage = auctions.get();
        List<String> filters = new ArrayList<>();
        filters.add(weapon.slug());
        filters.addAll(positive);
        negative.forEach(code -> filters.add("负" + code));
        if (requireNegative)
            filters.add("负任意");
        String arguments = String.join(" ", filters);
        if (warframeMarketAuctionPage.auctions().records().isEmpty()) {
            if (parsed.page() > 1)
                return CommandResult.rejected("此页没有挂牌，请查询前面的页码");
            if (offlineOnly)
                return CommandResult.rejected("当前未查到符合条件的离线紫卡挂牌");
            return CommandResult.of(List.of(new ReplyBlock.Text("本次未查到符合条件的在线或游戏中卖家。"),
                navigation(1, List.of(relatedQuery(invocation.commandCode(), "查看离线", arguments + " " + OFFLINE)))));
        }
        if (offlineOnly)
            arguments += " " + OFFLINE;
        // Service 保留完整分页结果；命令出口选择交易字段，词条名称优先使用社区中文。
        Map<String, String> attributeNames = new LinkedHashMap<>();
        criteria.attributeDefinitions().forEach(details -> {
            if (details.code() != null && CharSequenceUtil.isNotBlank(details.effect())) {
                attributeNames.putIfAbsent(details.code(), details.effect());
            }
        });
        Optional<WarframeAuctionWeaponDetailsDTO> details =
            warframeMarketService.auctionWeaponDetails(weapon.gameRef(), AuctionType.RIVEN);
        String icon = details.map(WarframeAuctionWeaponDetailsDTO::iconUrl).orElse(null);
        String description = details.map(WarframeAuctionWeaponDetailsDTO::description)
            .filter(CharSequenceUtil::isNotBlank).orElse("可用于 " + weapon.displayName() + " 的裂罅 MOD。");
        WarframeMarketAuctionVO display = WarframeMarketAuctionVO.from(warframeMarketAuctionPage, icon, description,
            code -> attributeNames.getOrDefault(code, code),
            warframeRivenAuctionReviewService.review(criteria, warframeMarketAuctionPage));
        List<ReplyBlock> blocks = new ArrayList<>();
        blocks.add(
            new ReplyBlock.HtmlData<>(Common.PRIMARY, display, null, auction -> new WarframeMarketTemplateVO<>(auction,
                platinumIcon(), null, reputationIcon(), textIcon(RIVEN))));
        warframeMarketAuctionPage.auctions().records().stream()
            .filter(auction -> CharSequenceUtil.isNotBlank(auction.userName()) && auction.buyoutPrice() != null
                && auction.buyoutPrice() > 0)
            .findFirst().ifPresent(
                auction -> blocks.add(new ReplyBlock.Text(MarketTradeWhisper.riven(weapon, auction), true, List.of())));
        int totalPages = Math.max(1, (int)Math.ceil((double)warframeMarketAuctionPage.auctions().total()
            / Math.max(1, warframeMarketAuctionPage.auctions().size())));
        List<RelatedCommand> links = auctionPages(invocation.commandCode(), arguments,
            warframeMarketAuctionPage.auctions().current(), totalPages);
        links.add(relatedQuery(WarframeCommandCodes.RIVEN_PRICE_TREND, "紫卡价格走势", weapon.slug()));
        blocks.add(navigation(2, links));
        return CommandResult.of(blocks);
    }
}
