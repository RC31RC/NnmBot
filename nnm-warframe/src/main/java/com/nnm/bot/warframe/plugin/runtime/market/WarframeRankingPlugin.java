package com.nnm.bot.warframe.plugin.runtime.market;

import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.runtime.constant.WarframeRankingCategory;
import com.nnm.bot.warframe.runtime.pojo.query.market.WarframeRankingQuery;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeRankingVO;
import com.nnm.bot.warframe.runtime.service.market.WarframeRankingService;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** 从命令参数选择所需的市场价格榜。 */
@BotPluginCommand(code = WarframeCommandCodes.RANKING, matchType = MatchType.PREFIX)
public final class WarframeRankingPlugin extends AbstractMarketPlugin<WarframeRankingQuery> {
    private static final String ASCENDING = "反序";
    private static final Pattern SEPARATOR = Pattern.compile("\\s+", Pattern.UNICODE_CHARACTER_CLASS);
    private static final int MAX_TOKENS = 3;

    /** 已发布的排行榜查询。 */
    @Resource
    private WarframeRankingService rankingService;

    /** {@inheritDoc} 列出分开统计的装备类别。 */
    @Override
    public ReplyBlock.HtmlData<?> usage(CommandInvocation invocation) {
        return ReplyBlock.HtmlData.usage("例如「排行 赋能」「排行 紫卡 2 反序」。分类、页码和反序可换序。"
            + "可查战甲、武器、主武器、副武器、近战、MOD、赋能、遗物、部件、同伴、外观、材料、其他和紫卡。");
    }

    /** {@inheritDoc} 分类、页码和反序可调换顺序。 */
    @Override
    public WarframeRankingQuery parse(CommandInvocation invocation) {
        List<String> words = SEPARATOR.splitAsStream(invocation.arguments()).filter(word -> !word.isBlank()).toList();
        if (words.size() > MAX_TOKENS)
            return null;
        String page = null;
        WarframeRankingCategory category = null;
        boolean ascending = false;
        for (String argument : words) {
            if (ASCENDING.equals(argument) && !ascending)
                ascending = true;
            else if (page == null && PAGE_NUMBER.matcher(argument).matches())
                page = argument;
            else {
                if (category != null)
                    return null;
                category = WarframeRankingCategory.fromLabel(argument).orElse(null);
                if (category == null)
                    return null;
            }
        }
        return category == null ? null : new WarframeRankingQuery(category, page == null ? 1 : pageNumber(page), ascending);
    }

    /** {@inheritDoc} 复用市场分页导航，翻页保留分类与排序方向。 */
    @Override
    public CommandResult handle(CommandInvocation invocation, WarframeRankingQuery query) {
        if (query == null)
            return CommandResult.rejected(usage(invocation));
        WarframeRankingVO ranking = rankingService.ranking(query);
        String category = query.category().label();
        List<ReplyBlock> blocks = new ArrayList<>();
        blocks.add(new ReplyBlock.HtmlData<>(ranking));
        blocks.add(navigation(auctionPages(invocation.commandCode(), category + (query.ascending() ? " " + ASCENDING : ""),
            ranking.page(), ranking.totalPages())));
        return CommandResult.of(blocks);
    }
}
