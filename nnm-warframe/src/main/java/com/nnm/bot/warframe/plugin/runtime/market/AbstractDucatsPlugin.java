package com.nnm.bot.warframe.plugin.runtime.market;

import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.warframe.constant.WarframeCommandInputConstants;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.warframe.plugin.WarframeCommandArguments;
import com.nnm.bot.warframe.constant.WarframeCommandInputConstants.BareNumber;
import com.nnm.bot.warframe.plugin.WarframeCommandArguments.PagedInput;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeDucatRankingVO;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketDucatsService;
import jakarta.annotation.Resource;
import java.util.Optional;

abstract class AbstractDucatsPlugin extends BotPlugin<String> {
    /**
     * 取得已匹配的命令参数，供业务命令解析。
     *
     * @param invocation 当前命令调用
     * @return 已规范化的命令参数
     */
    @Override
    public String parse(CommandInvocation invocation) {
        return invocation.arguments() == null ? "" : CharSequenceUtil.trim(invocation.arguments());
    }

    @Resource
    private WarframeMarketDucatsService warframeMarketDucatsService;

    /** {@inheritDoc} */
    @Override
    public String resultUsage(CommandInvocation invocation) {
        return "「%1$s 2」「%1$s Prime 2」".formatted(invocation.matchedAlias());
    }

    /**
     * 按业务规则生成成交统计排行。
     *
     * @param gold 金档。
     * @param arguments 当前命令或操作的参数。
     * @return 命令结果对象。
     */
    protected CommandResult ranking(boolean gold, String arguments) {
        PagedInput parsed = WarframeCommandArguments.page(arguments, BareNumber.SUFFIX_OR_SINGLE);
        String keyword = parsed.keyword();
        if (parsed.page() < 1 || keyword.length() > WarframeCommandInputConstants.MAX_QUERY_LENGTH)
            return null;
        Optional<WarframeDucatRankingVO> statistics = warframeMarketDucatsService.ranking(gold, keyword, parsed.page());
        if (statistics.isEmpty())
            return CommandResult.text("市场成交统计暂时不可用，请稍后重试");
        WarframeDucatRankingVO ranking = statistics.get();
        if (CharSequenceUtil.isNotBlank(arguments)
            && ranking.periods().stream().allMatch(period -> period.items().isEmpty()))
            return null;
        String title = gold ? "金垃圾" : "银垃圾";
        return CommandResult.htmlWithFallback(ranking, title + "\n" + ranking.summary());
    }
}
