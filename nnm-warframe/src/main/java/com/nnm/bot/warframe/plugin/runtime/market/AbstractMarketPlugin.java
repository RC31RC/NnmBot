package com.nnm.bot.warframe.plugin.runtime.market;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.RelatedCommand;
import com.nnm.bot.core.plugin.api.RelatedParameter;
import com.nnm.bot.core.plugin.constant.CommandPresentationConstants.ParameterType;
import com.nnm.bot.warframe.constant.WarframeCommandInputConstants;
import com.nnm.bot.warframe.plugin.WarframeCommandArguments;
import com.nnm.bot.warframe.constant.WarframeCommandInputConstants.BareNumber;
import com.nnm.bot.warframe.plugin.WarframeCommandArguments.PagedInput;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionInputDTO;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** 市场命令共用分页语法，处理成功后统一结算积分。 */
abstract class AbstractMarketPlugin<A> extends BotPlugin<A> {
    private static final int AUCTION_NEXT_PAGES = 3;
    private static final RelatedParameter NAVIGATION_ARGUMENTS =
        new RelatedParameter("query", ParameterType.TEXT, WarframeCommandInputConstants.MAX_QUERY_LENGTH);

    /**
     * @param code 目标命令编码
     * @param title 链接文字
     * @param arguments 由已解析查询重建的参数
     * @return 可由任意回复渠道呈现的命令入口
     */
    protected static RelatedCommand relatedQuery(String code, String title, String arguments) {
        return new RelatedCommand(code, title, List.of(new RelatedCommand.Argument(NAVIGATION_ARGUMENTS, arguments)));
    }

    /**
     * @param code 当前命令编码
     * @param arguments 已校验且不含页码的查询参数
     * @param current 当前页
     * @param total 总页数
     * @return 按页码排列的命令导航
     */
    protected static List<RelatedCommand> auctionPages(String code, String arguments, int current, int total) {
        List<RelatedCommand> pages = new ArrayList<>();
        if (current > 1) {
            int previous = current - 1;
            pages.add(relatedQuery(code, "上一页（第 " + previous + " 页）", arguments + " " + previous));
        }
        for (int offset = 1; offset <= Math.min(AUCTION_NEXT_PAGES, total - current); offset++) {
            int next = current + offset;
            pages.add(relatedQuery(code, "第 " + next + " 页", arguments + " " + next));
        }
        return pages;
    }

    protected static final int MAX_CANDIDATES = 10;
    protected static final Pattern PAGE_NUMBER = Pattern.compile("\\d+");

    /**
     * @param input 已匹配的拍卖参数
     * @param usage 空参数时的用法提示
     * @return 武器和筛选词段及请求页码
     */
    protected static WarframeMarketAuctionInputDTO auctionInput(String input, String usage) {
        if (CharSequenceUtil.isBlank(input) || input.length() > WarframeCommandInputConstants.MAX_QUERY_LENGTH)
            return new WarframeMarketAuctionInputDTO(List.of(), 1, usage);
        PagedInput parsed = WarframeCommandArguments.page(input, BareNumber.ANY);
        if (parsed.page() < 1 || parsed.words().isEmpty())
            return new WarframeMarketAuctionInputDTO(List.of(), 1, usage);
        return new WarframeMarketAuctionInputDTO(parsed.words(), parsed.page(), null);
    }

    /**
     * @param digits 已确认的数字页码
     * @return 以 1 为起点的页码，超出整数范围时交由分页逻辑处理
     */
    protected static int pageNumber(String digits) {
        try {
            return Math.max(1, Integer.parseInt(digits));
        } catch (NumberFormatException overflow) {
            return Integer.MAX_VALUE;
        }
    }
}
