package com.nnm.bot.warframe.plugin.runtime.market;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.core.messaging.model.BotMarkdownMessage;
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
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.WeaponNameMatch;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeAuctionWeaponDetailsDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionInputDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionPageDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionWeaponDTO;
import com.nnm.bot.warframe.runtime.pojo.query.market.WarframeMarketAuctionQuery;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeMarketAuctionVO;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeMarketTemplateVO;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketService;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketWeaponMatcher;
import jakarta.annotation.Resource;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** 查询 Warframe Market 的玄骸武器拍卖，不把紫卡词条语法带入玄骸命令。 */
@BotPluginCommand(code = WarframeCommandCodes.MARKET_LICH, matchType = MatchType.PREFIX)
public final class MarketLichPlugin extends AbstractMarketPlugin<WarframeMarketAuctionInputDTO>
    implements PagedCommand {

    /**
     * 提供命令的使用说明回复块。
     *
     * @param invocation 已经匹配的命令及其触发消息上下文
     * @return 命令的使用说明回复块
     */
    @Override
    public ReplyBlock.HtmlData<?> usage(CommandInvocation invocation) {
        return ReplyBlock.HtmlData.usage("输入武器名称和可选页码，例如「%s 赤毒布拉玛 2」。".formatted(invocation.matchedAlias()));
    }

    /** {@inheritDoc} 结果模板展示当前触发词的简短示例。 */
    @Override
    public String resultUsage(CommandInvocation invocation) {
        return "「%1$s 赤毒布拉玛 2」".formatted(invocation.matchedAlias());
    }

    private static final String AUCTION_TYPE = AuctionType.LICH.getCode();

    /** 市场目录和拍卖请求由统一市场服务负责。 */
    @Resource
    private WarframeMarketService warframeMarketService;
    /** 将简称或错字限定到当前玄骸拍卖目录。 */
    @Resource
    private WarframeMarketWeaponMatcher warframeMarketWeaponMatcher;

    /**
     * 解析武器名称和尾部页码。
     *
     * @param invocation 当前命令调用
     * @return 玄骸拍卖查询参数
     */
    @Override
    public WarframeMarketAuctionInputDTO parse(CommandInvocation invocation) {
        return auctionInput(invocation.arguments());
    }

    /**
     * 执行市场玄骸插件命令，并组装可供回复层投递的数据。
     *
     * @param invocation 已经匹配的命令及其触发消息上下文
     * @param parsed 待匹配的玄骸武器和拍卖页码
     * @return 包含业务状态和待回复内容的命令结果
     */
    @Override
    public CommandResult handle(CommandInvocation invocation, WarframeMarketAuctionInputDTO parsed) {
        if (parsed == null)
            return null;
        String input = String.join(" ", parsed.tokens());
        List<WarframeMarketAuctionWeaponDTO> weapons = warframeMarketService.fetchAuctionWeapons(AUCTION_TYPE);
        if (CollUtil.isEmpty(weapons))
            return CommandResult.rejected("暂时无法获取玄骸拍卖武器目录，请稍后再试");
        List<WarframeMarketAuctionWeaponDTO> candidates =
            warframeMarketWeaponMatcher.match(input, weapons, WeaponNameMatch.TYPO);
        if (candidates.isEmpty())
            return null;
        if (candidates.size() > 1)
            return WarframeCommandChoices.select(invocation, candidates, WarframeMarketAuctionWeaponDTO::displayName,
                candidate -> candidate.slug() + (parsed.page() > 1 ? " " + parsed.page() : ""));
        WarframeMarketAuctionWeaponDTO weapon = candidates.getFirst();
        Optional<WarframeMarketAuctionPageDTO> auctions =
            warframeMarketService.queryAuctions(new WarframeMarketAuctionQuery(AUCTION_TYPE, weapon.displayName(),
                weapon.slug(), List.of(), List.of(), parsed.page(), false, false));
        if (auctions.isEmpty())
            return CommandResult.rejected("暂时无法获取玄骸拍卖数据，请稍后再试");
        WarframeMarketAuctionPageDTO warframeMarketAuctionPage = auctions.get();
        if (warframeMarketAuctionPage.auctions().records().isEmpty())
            return null;
        Optional<WarframeAuctionWeaponDetailsDTO> details =
            warframeMarketService.auctionWeaponDetails(weapon.gameRef(), AuctionType.LICH);
        String icon = details.map(WarframeAuctionWeaponDetailsDTO::iconUrl).orElse(null);
        String description = details.map(WarframeAuctionWeaponDetailsDTO::description)
            .filter(CharSequenceUtil::isNotBlank).orElse("玄骸武器 · 挂牌的元素和加成以对应订单为准。");
        WarframeMarketAuctionVO display =
            WarframeMarketAuctionVO.from(warframeMarketAuctionPage, icon, description, value -> value, Map.of());
        StringBuilder markdown =
            new StringBuilder("### ").append(display.weapon()).append(" · ").append(display.pagination());
        if (CharSequenceUtil.isNotBlank(display.notice()))
            markdown.append("\n").append(display.notice());
        int totalPages = Math.max(1, (int)Math.ceil((double)warframeMarketAuctionPage.auctions().total()
            / Math.max(1, warframeMarketAuctionPage.auctions().size())));
        List<RelatedCommand> links = auctionPages(invocation.commandCode(), weapon.slug(),
            warframeMarketAuctionPage.auctions().current(), totalPages);
        return CommandResult.of(List.of(
            new ReplyBlock.HtmlData<>(Common.PRIMARY, display, null,
                auction -> new WarframeMarketTemplateVO<>(auction, platinumIcon(), null, null, null)),
            new ReplyBlock.Markdown(BotMarkdownMessage.content(markdown.toString()), null), navigation(2, links)));
    }
}
