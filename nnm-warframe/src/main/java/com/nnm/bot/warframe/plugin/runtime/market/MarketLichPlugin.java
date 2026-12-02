package com.nnm.bot.warframe.plugin.runtime.market;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.core.messaging.model.BotMarkdownMessage;
import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeItemResolverService;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionInputDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionPageDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketItemDTO;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeMarketAuctionVO;
import com.nnm.bot.warframe.runtime.pojo.query.market.WarframeMarketAuctionQuery;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketService;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** 查询 Warframe Market 的玄骸武器拍卖，不把紫卡词条语法带入玄骸命令。 */
@BotPluginCommand(code = WarframeCommandCodes.MARKET_LICH, matchType = MatchType.PREFIX)
public final class MarketLichPlugin extends BotPlugin<Void, WarframeMarketAuctionInputDTO> {

    @Override
    protected String usageText(CommandInvocation invocation) {
        return "格式：%s 武器名称 [页码]".formatted(invocation.matchedAlias());
    }

    private static final String AUCTION_TYPE = "lich";

    /** 市场目录和拍卖请求由统一市场服务负责。 */
    @Resource
    private WarframeMarketService marketService;
    /** 将中文简称转换为市场目录可识别的完整武器名称。 */
    @Resource
    private WarframeItemResolverService itemResolver;

    /**
     * 解析武器名称和尾部页码。
     *
     * @param invocation 当前命令调用
     * @param prepared 无额外准备输入
     * @return 玄骸拍卖查询参数
     */
    @Override
    protected WarframeMarketAuctionInputDTO parse(CommandInvocation invocation, Void prepared) {
        String input = CharSequenceUtil.trim(CharSequenceUtil.emptyIfNull(invocation.arguments()));
        if (CharSequenceUtil.isBlank(input))
            return new WarframeMarketAuctionInputDTO(List.of(), 0, 1, usageText(invocation));
        String[] parts = input.split("\\s+");
        int end = parts.length;
        int page = 1;
        if (end > 1 && parts[end - 1].matches("\\d+")) {
            try {
                page = Math.max(1, Integer.parseInt(parts[end - 1]));
            } catch (NumberFormatException exception) {
                page = Integer.MAX_VALUE;
            }
            end--;
        }
        return new WarframeMarketAuctionInputDTO(List.of(parts), end, page, null);
    }

    /**
     * 查询实时玄骸拍卖并组装统一市场展示对象。
     *
     * @param invocation 当前命令调用
     * @param prepared 无额外准备输入
     * @param parsed 已解析的武器和页码
     * @return 玄骸拍卖分页结果
     */
    @Override
    public CommandResult handle(CommandInvocation invocation, Void prepared, WarframeMarketAuctionInputDTO parsed) {
        if (CharSequenceUtil.isNotBlank(parsed.error()))
            return CommandResult.rejected(parsed.error());
        String input = String.join(" ", parsed.tokens().subList(0, parsed.end()));
        if (CharSequenceUtil.isBlank(input))
            return CommandResult.rejected(usageText(invocation));
        List<WarframeMarketItemDTO> weapons = marketService.fetchAuctionWeapons(AUCTION_TYPE);
        if (CollUtil.isEmpty(weapons))
            return CommandResult.text("暂时无法获取玄骸拍卖武器目录，请稍后再试");
        List<WarframeMarketItemDTO> candidates = matchWeapons(input, weapons);
        if (candidates.isEmpty())
            return CommandResult.rejected("没有找到对应的玄骸拍卖武器，请检查武器名称");
        if (candidates.size() > 1)
            return CommandResult.rejected("武器名称存在多个候选："
                + String.join("、", candidates.stream().limit(10).map(item -> item.localizedName("zh-hans")).toList()));
        WarframeMarketItemDTO weapon = candidates.getFirst();
        Optional<WarframeMarketAuctionPageDTO> result =
            marketService.queryAuctions(new WarframeMarketAuctionQuery(AUCTION_TYPE, weapon.localizedName("zh-hans"),
                weapon.slug(), List.of(), List.of(), parsed.page()));
        if (result.isEmpty())
            return CommandResult.text("暂时无法获取玄骸拍卖数据，请稍后再试");
        WarframeMarketAuctionVO display = WarframeMarketAuctionVO.from(result.get(), value -> value);
        StringBuilder markdown =
            new StringBuilder("### ").append(display.weapon()).append(" · ").append(display.pagination());
        if (CharSequenceUtil.isNotBlank(display.notice()))
            markdown.append("\n").append(display.notice());
        int totalPages = Math.max(1,
            (int)Math.ceil((double)result.get().auctions().total() / Math.max(1, result.get().auctions().size())));
        int currentPage = result.get().auctions().current();
        List<BotMarkdownMessage.Button> buttons = new ArrayList<>();
        if (currentPage > 1)
            buttons.add(new BotMarkdownMessage.Button("上一页（第 " + (currentPage - 1) + " 页）",
                invocation.matchedAlias() + " " + input + " " + (currentPage - 1), false, 0));
        for (int next = currentPage + 1; next <= Math.min(totalPages, currentPage + 3); next++)
            buttons.add(new BotMarkdownMessage.Button("第 " + next + " 页",
                invocation.matchedAlias() + " " + input + " " + next, false, 0));
        return CommandResult.of(List.of(new ReplyBlock.HtmlData<>(display),
            new ReplyBlock.Markdown(BotMarkdownMessage.content(markdown.toString()).withButtons(buttons), null)));
    }

    /** 目录只按精确名称、slug 和受管别名匹配，避免相似武器误认。 */
    private List<WarframeMarketItemDTO> matchWeapons(String input, List<WarframeMarketItemDTO> weapons) {
        LinkedHashSet<String> terms = new LinkedHashSet<>();
        terms.add(normalize(input));
        itemResolver.auctionWeaponSearchTerms(input).stream().map(MarketLichPlugin::normalize)
            .filter(CharSequenceUtil::isNotBlank).forEach(terms::add);
        return weapons.stream().filter(item -> terms.stream().anyMatch(term -> same(item, term))).toList();
    }

    private static boolean same(WarframeMarketItemDTO item, String term) {
        return List.of(item.slug(), item.localizedName("en"), item.localizedName("zh-hans")).stream()
            .map(MarketLichPlugin::normalize).anyMatch(term::equals);
    }

    private static String normalize(String value) {
        return CharSequenceUtil.trim(CharSequenceUtil.emptyIfNull(value)).toLowerCase(Locale.ROOT).replaceAll("[\\s_]+",
            "");
    }
}
