package com.nnm.bot.warframe.plugin.runtime.market;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.core.messaging.constant.BotMessageConstants.CommandDisplay;
import com.nnm.bot.core.messaging.constant.BotMessageConstants;
import com.nnm.bot.core.messaging.model.RelatedCommand;
import com.nnm.bot.core.messaging.model.RelatedParameter;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.constant.CommandPresentationConstants.ParameterType;
import com.nnm.bot.warframe.constant.WarframeCommandInputConstants.BareNumber;
import com.nnm.bot.warframe.constant.WarframeCommandInputConstants;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.plugin.WarframeCommandArguments.PagedInput;
import com.nnm.bot.warframe.plugin.WarframeCommandArguments;
import com.nnm.bot.warframe.runtime.mapper.market.WarframeCurrencyIconMapper;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionInputDTO;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketItemMatcher;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import static com.nnm.bot.warframe.runtime.constant.WarframeWorldStateDisplayConstants.DUCATS_CURRENCY_KEY;
import static com.nnm.bot.warframe.runtime.constant.WarframeWorldStateDisplayConstants.MARKET_REPUTATION_IMAGE;
import static com.nnm.bot.warframe.runtime.constant.WarframeWorldStateDisplayConstants.PLATINUM_CURRENCY_KEY;

/** 市场命令共用分页语法，处理成功后统一结算积分。 */
abstract class AbstractMarketPlugin<A> extends BotPlugin<A> {
    private static final int AUCTION_NEXT_PAGES = 3;
    private static final RelatedParameter NAVIGATION_ARGUMENTS =
        new RelatedParameter("query", ParameterType.TEXT, WarframeCommandInputConstants.MAX_QUERY_LENGTH);

    protected static final Set<String> PLATFORMS = Set.of("pc", "ps4", "xbox", "switch", "mobile");

    /** 市场参数仅按目录保护名称，实际交易身份在各命令处理时再确认。 */
    @Resource
    protected WarframeMarketItemMatcher warframeMarketItemMatcher;

    /** 市场订单、拍卖和走势使用同一个白金图标。 */
    @Resource
    private WarframeCurrencyIconMapper warframeCurrencyIconMapper;

    /** @return 已采纳的白金图标，无法解析时为空 */
    protected String platinumIcon() {
        return warframeCurrencyIconMapper.resolve(PLATINUM_CURRENCY_KEY);
    }

    /** 市场信誉图标由社区配图映射维护。 */
    protected String reputationIcon() {
        return warframeCurrencyIconMapper.resolve(MARKET_REPUTATION_IMAGE);
    }

    /** 返回已采纳的杜卡德金币图标，缺图时保留文字单位。 */
    protected String ducatsIcon() {
        return warframeCurrencyIconMapper.resolve(DUCATS_CURRENCY_KEY);
    }

    /** 返回已采纳的市场文本图标，暂无资料时为空。 */
    protected String textIcon(String token) {
        return warframeCurrencyIconMapper.textIcon(token);
    }

    /**
     * @param code 目标命令编码
     * @param title 链接文字
     * @param arguments 由已解析查询重建的参数
     * @return 可由任意回复渠道呈现的命令入口
     */
    protected static RelatedCommand relatedQuery(String code, String title, String arguments) {
        return new RelatedCommand(code, title, CommandDisplay.OPTIONAL,
            List.of(new RelatedCommand.Argument(NAVIGATION_ARGUMENTS, arguments)));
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

    protected static final Pattern PAGE_NUMBER = Pattern.compile("\\d+");

    /** 仅数字或平台可能与名称冲突时查本地索引，普通输入仍直接按原有页码语法处理。 */
    protected PagedInput marketArguments(String input, BareNumber bareNumber, WarframeOfficialDataDomain domain) {
        List<String> words = WarframeCommandArguments.words(input);
        if (words.size() > 1 && input.length() <= WarframeCommandInputConstants.MAX_QUERY_LENGTH
            && words.stream()
                .anyMatch(word -> (bareNumber != BareNumber.NONE && PAGE_NUMBER.matcher(word).matches())
                    || (domain == WarframeOfficialDataDomain.MARKET_ITEM
                        && PLATFORMS.contains(word.toLowerCase(Locale.ROOT)))))
            words = warframeMarketItemMatcher.groupMarketName(words, domain);
        return WarframeCommandArguments.pageFromWords(words, bareNumber);
    }

    /**
     * @param input 已匹配的拍卖参数
     * @return 武器、筛选词段及请求页码，参数无效时返回 null
     */
    protected WarframeMarketAuctionInputDTO auctionInput(String input) {
        if (CharSequenceUtil.isBlank(input) || input.length() > WarframeCommandInputConstants.MAX_QUERY_LENGTH)
            return null;
        PagedInput parsed = marketArguments(input, BareNumber.ANY, WarframeOfficialDataDomain.WEAPON);
        if (parsed.page() < 1 || parsed.words().isEmpty())
            return null;
        return new WarframeMarketAuctionInputDTO(parsed.words(), parsed.page());
    }

    /**
     * @param digits 已确认的数字页码
     * @return 原页码，超出整数范围时返回 0
     */
    protected static int pageNumber(String digits) {
        try {
            return Integer.parseInt(digits);
        } catch (NumberFormatException overflow) {
            return 0;
        }
    }
}
