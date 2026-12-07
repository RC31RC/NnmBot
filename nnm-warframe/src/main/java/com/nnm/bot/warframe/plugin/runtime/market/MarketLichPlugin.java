package com.nnm.bot.warframe.plugin.runtime.market;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.core.messaging.model.BotMarkdownMessage;
import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.api.RelatedCommand;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.WeaponNameMatch;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.AuctionType;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionInputDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionPageDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionWeaponDTO;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeMarketAuctionVO;
import com.nnm.bot.warframe.runtime.pojo.query.market.WarframeMarketAuctionQuery;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketService;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketWeaponMatcher;
import jakarta.annotation.Resource;
import java.util.List;
import java.util.Optional;

/** 查询 Warframe Market 的玄骸武器拍卖，不把紫卡词条语法带入玄骸命令。 */
@BotPluginCommand(code = WarframeCommandCodes.MARKET_LICH, matchType = MatchType.PREFIX)
public final class MarketLichPlugin extends AbstractMarketPlugin<WarframeMarketAuctionInputDTO> {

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

    private static final String AUCTION_TYPE = AuctionType.LICH.getCode();

    /** 市场目录和拍卖请求由统一市场服务负责。 */
    @Resource
    private WarframeMarketService marketService;
    /** 将简称或错字限定到当前玄骸拍卖目录。 */
    @Resource
    private WarframeMarketWeaponMatcher weaponMatcher;

    /**
     * 解析武器名称和尾部页码。
     *
     * @param invocation 当前命令调用
     * @return 玄骸拍卖查询参数
     */
    @Override
    public WarframeMarketAuctionInputDTO parse(CommandInvocation invocation) {
        return auctionInput(invocation.arguments(), usage(invocation).plainText());
    }

    /**
     * 执行市场玄骸插件命令，并组装可供回复层投递的数据。
     *
     * @param invocation 已经匹配的命令及其触发消息上下文
     * @param parsed 解析完成的
     * @return 包含业务状态和待回复内容的命令结果
     */
    @Override
    public CommandResult handle(CommandInvocation invocation, WarframeMarketAuctionInputDTO parsed) {
        if (CharSequenceUtil.isNotBlank(parsed.error()))
            return CommandResult.rejected(parsed.error());
        String input = String.join(" ", parsed.tokens());
        if (CharSequenceUtil.isBlank(input))
            return CommandResult.rejected(usage(invocation));
        List<WarframeMarketAuctionWeaponDTO> weapons = marketService.fetchAuctionWeapons(AUCTION_TYPE);
        if (CollUtil.isEmpty(weapons))
            return CommandResult.rejected("暂时无法获取玄骸拍卖武器目录，请稍后再试");
        List<WarframeMarketAuctionWeaponDTO> candidates = weaponMatcher.match(input, weapons, WeaponNameMatch.TYPO);
        if (candidates.isEmpty())
            return CommandResult.rejected("没有找到对应的玄骸拍卖武器，请检查武器名称");
        if (candidates.size() > 1)
            return CommandResult.rejected("武器名称存在多个候选：" + String.join("、",
                candidates.stream().limit(MAX_CANDIDATES).map(WarframeMarketAuctionWeaponDTO::displayName).toList()));
        WarframeMarketAuctionWeaponDTO weapon = candidates.getFirst();
        Optional<WarframeMarketAuctionPageDTO> auctions =
            marketService.queryAuctions(new WarframeMarketAuctionQuery(AUCTION_TYPE, weapon.displayName(),
                weapon.slug(), List.of(), List.of(), parsed.page()));
        if (auctions.isEmpty())
            return CommandResult.rejected("暂时无法获取玄骸拍卖数据，请稍后再试");
        WarframeMarketAuctionPageDTO warframeMarketAuctionPage = auctions.get();
        WarframeMarketAuctionVO display = WarframeMarketAuctionVO.from(warframeMarketAuctionPage, null, value -> value);
        StringBuilder markdown =
            new StringBuilder("### ").append(display.weapon()).append(" · ").append(display.pagination());
        if (CharSequenceUtil.isNotBlank(display.notice()))
            markdown.append("\n").append(display.notice());
        int totalPages = Math.max(1, (int)Math.ceil((double)warframeMarketAuctionPage.auctions().total()
            / Math.max(1, warframeMarketAuctionPage.auctions().size())));
        List<RelatedCommand> links = auctionPages(invocation.commandCode(), weapon.slug(),
            warframeMarketAuctionPage.auctions().current(), totalPages);
        return CommandResult.of(List.of(new ReplyBlock.HtmlData<>(display),
            new ReplyBlock.Markdown(BotMarkdownMessage.content(markdown.toString()), null), navigation(links)));
    }
}
