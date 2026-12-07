package com.nnm.bot.warframe.plugin.runtime.market;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.core.messaging.model.BotMarkdownMessage;
import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.RelatedCommand;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.OfficialRivenWeaponDTO;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialLookupService;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.AuctionType;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionInputDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionPageDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionWeaponDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeRivenAuctionParseDTO.AmbiguousWeaponDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeRivenAuctionParseDTO.InvalidDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeRivenAuctionParseDTO.ResolvedDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeRivenAuctionParseDTO;
import com.nnm.bot.warframe.runtime.pojo.query.market.WarframeMarketAuctionQuery;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeMarketAuctionVO;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketService;
import com.nnm.bot.warframe.runtime.service.market.WarframeRivenAuctionInputService;
import com.nnm.bot.warframe.runtime.service.riven.WarframeRivenAuctionReviewService;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** 拍卖命令公共入口：按拍卖目录识别武器，将武器、词条和页码封装为查询对象。 */
@BotPluginCommand(code = WarframeCommandCodes.MARKET_RIVEN, matchType = MatchType.PREFIX)
// 拍卖目录来自 Warframe Market API；属性取官方定义，组合别名取人工紫卡别名白名单。
public final class MarketRivenPlugin extends AbstractMarketPlugin<WarframeMarketAuctionInputDTO> {
    private static final int MAX_RIVEN_QUERY_LENGTH = 500;

    /**
     * 提供命令的使用说明回复块。
     *
     * @param invocation 已经匹配的命令及其触发消息上下文
     * @return 命令的使用说明回复块
     */
    @Override
    public ReplyBlock.HtmlData<?> usage(CommandInvocation invocation) {
        return ReplyBlock.HtmlData.usage("输入武器、可选词条和页码。例如「%s 多重 野猪 2」。".formatted(invocation.matchedAlias()));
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
            return new WarframeMarketAuctionInputDTO(List.of(), 1, "紫卡查询条件过长");
        return auctionInput(input, usage(invocation).plainText());
    }

    /** 在已经获取的武器目录中解析武器与筛选词条。 */
    @Resource
    private WarframeRivenAuctionInputService rivenAuctionInputService;
    /** 负责目录获取、拍卖筛选和分页，命令不直接调用 HTTP。 */
    @Resource
    private WarframeMarketService marketService;
    /** 按已确认的武器路径，从受数据版本管理的本地缓存读取图标。 */
    @Resource
    private WarframeOfficialLookupService officialLookup;
    /** 对当前页的每张卡复用紫卡分析参考区间。 */
    @Resource
    private WarframeRivenAuctionReviewService rivenAuctionReviewService;

    /**
     * 执行市场紫卡插件命令，并组装可供回复层投递的数据。
     *
     * @param invocation 已经匹配的命令及其触发消息上下文
     * @param parsed 解析完成的
     * @return 包含业务状态和待回复内容的命令结果
     */
    @Override
    public CommandResult handle(CommandInvocation invocation, WarframeMarketAuctionInputDTO parsed) {
        String type = AuctionType.RIVEN.getCode();
        if (parsed.error() != null)
            return CommandResult.rejected(parsed.error());
        List<WarframeMarketAuctionWeaponDTO> weapons = marketService.fetchAuctionWeapons(type);
        if (CollUtil.isEmpty(weapons)) {
            return CommandResult.rejected("暂时无法获取拍卖武器目录，请稍后再试");
        }
        WarframeRivenAuctionParseDTO auctionInput = rivenAuctionInputService.parse(parsed.tokens(), weapons);
        if (auctionInput instanceof InvalidDTO invalid)
            return CommandResult.rejected(invalid.errorCode().describeRivenAuctionCondition(invalid.attributeToken()));
        if (auctionInput instanceof AmbiguousWeaponDTO ambiguous) {
            return CommandResult.rejected("武器名称存在多个候选：" + String.join("、",
                ambiguous.candidates().stream().limit(MAX_CANDIDATES)
                    .map(WarframeMarketAuctionWeaponDTO::displayName).toList()));
        }
        ResolvedDTO criteria = (ResolvedDTO)auctionInput;
        WarframeMarketAuctionWeaponDTO weapon = criteria.weapon();
        List<String> positive = criteria.positiveStats();
        List<String> negative = criteria.negativeStats();
        boolean requireNegative = criteria.requireNegative();
        WarframeMarketAuctionQuery query = new WarframeMarketAuctionQuery(type, weapon.displayName(), weapon.slug(),
            positive, negative, parsed.page(), requireNegative);
        Optional<WarframeMarketAuctionPageDTO> auctions = marketService.queryAuctions(query);
        if (auctions.isEmpty())
            return CommandResult.rejected("暂时无法获取市场拍卖数据，请稍后再试");
        WarframeMarketAuctionPageDTO warframeMarketAuctionPage = auctions.get();
        // Service 保留完整分页结果；命令出口选择交易字段，词条名称优先使用社区中文。
        Map<String, String> attributeNames = new LinkedHashMap<>();
        criteria.attributeDefinitions().forEach(details -> {
            if (details.code() != null && CharSequenceUtil.isNotBlank(details.effect())) {
                attributeNames.putIfAbsent(details.code(), details.effect());
            }
        });
        String weaponKey = CharSequenceUtil.trimToEmpty(weapon.gameRef()).toLowerCase(Locale.ROOT);
        String icon = weaponKey.isEmpty() ? null
            : Optional
                .ofNullable(
                    officialLookup.records(WarframeOfficialDataDomain.RIVEN_WEAPON, List.of(weaponKey)).get(weaponKey))
                .map(WarframeOfficialRecordReadDTO::data).filter(OfficialRivenWeaponDTO.class::isInstance)
                .map(OfficialRivenWeaponDTO.class::cast).map(OfficialRivenWeaponDTO::getIconUrl).orElse(null);
        WarframeMarketAuctionVO display = WarframeMarketAuctionVO.from(warframeMarketAuctionPage, icon,
            code -> attributeNames.getOrDefault(code, code),
            rivenAuctionReviewService.review(criteria, warframeMarketAuctionPage));
        StringBuilder markdown =
            new StringBuilder("### ").append(display.weapon()).append(" · ").append(display.pagination());
        if (CharSequenceUtil.isNotBlank(display.filter()))
            markdown.append("\n筛选：").append(display.filter());
        if (CharSequenceUtil.isNotBlank(display.notice()))
            markdown.append("\n").append(display.notice());
        if (CollUtil.isNotEmpty(display.auctions())) {
            WarframeMarketAuctionVO.AuctionVO first = display.auctions().getFirst();
            if (CharSequenceUtil.isNotBlank(first.userName()) && CharSequenceUtil.isNotBlank(first.buyoutPrice()))
                markdown.append("\n> 联系 ").append(first.userName()).append("：/w ").append(first.userName())
                    .append(" 我想购买 ").append(display.weapon()).append(" 紫卡，报价 ").append(first.buyoutPrice());
        }
        int totalPages = Math.max(1, (int)Math.ceil((double)warframeMarketAuctionPage.auctions().total()
            / Math.max(1, warframeMarketAuctionPage.auctions().size())));
        List<String> filters = new ArrayList<>();
        filters.add(weapon.slug());
        filters.addAll(positive);
        negative.forEach(code -> filters.add("负" + code));
        if (requireNegative)
            filters.add("负任意");
        List<RelatedCommand> links = auctionPages(invocation.commandCode(), String.join(" ", filters),
            warframeMarketAuctionPage.auctions().current(), totalPages);
        links.add(relatedQuery(WarframeCommandCodes.RIVEN_PRICE_TREND, "紫卡价格走势", weapon.slug()));
        return CommandResult.of(List.of(new ReplyBlock.HtmlData<>(display),
            new ReplyBlock.Markdown(BotMarkdownMessage.content(markdown.toString()), null), navigation(links)));
    }
}
