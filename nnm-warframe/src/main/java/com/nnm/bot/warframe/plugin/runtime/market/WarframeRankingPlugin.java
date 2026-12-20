package com.nnm.bot.warframe.plugin.runtime.market;

import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.RelatedCommand;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.warframe.constant.WarframeCommandInputConstants;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.runtime.constant.WarframeRankingCategory;
import com.nnm.bot.warframe.runtime.constant.WarframeRankingOptions.Metric;
import com.nnm.bot.warframe.runtime.constant.WarframeRankingOptions.Period;
import com.nnm.bot.warframe.runtime.constant.WarframeRankingOptions.Rank;
import com.nnm.bot.warframe.runtime.pojo.query.market.WarframeRankingQuery;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeRankingVO;
import com.nnm.bot.warframe.runtime.service.market.WarframeRankingService;
import jakarta.annotation.Resource;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** 从命令参数选择所需的市场价格榜。 */
@BotPluginCommand(code = WarframeCommandCodes.RANKING, matchType = MatchType.PREFIX, supportsLeadingArguments = true)
public final class WarframeRankingPlugin extends AbstractMarketPlugin<WarframeRankingQuery> {
    private static final String RIVEN_ALIAS = "紫卡";
    private static final String ASCENDING = "反";
    private static final String ALL = "全";
    private static final String TODAY_ALIAS = "新";
    private static final String HISTORY_ALIAS = "七日均价";
    private static final Pattern TOKEN =
        Pattern
            .compile(
                "\\G\\s*(" + Stream
                    .of(Arrays.stream(WarframeRankingCategory.values()).flatMap(
                        category -> category.keywords().stream()), Arrays.stream(Rank.values()).map(Rank::label),
                        Arrays.stream(Metric.values()).map(Metric::label),
                        Arrays.stream(Period.values()).map(Period::label),
                        Stream.of(ASCENDING, "反序", ALL, "零级", TODAY_ALIAS, HISTORY_ALIAS))
                    .flatMap(stream -> stream).distinct().sorted(Comparator.comparingInt(String::length).reversed())
                    .map(Pattern::quote).collect(Collectors.joining("|")) + "|[0-9]+)",
                Pattern.UNICODE_CHARACTER_CLASS | Pattern.CASE_INSENSITIVE);

    /** 已发布的排行榜查询。 */
    @Resource
    private WarframeRankingService warframeRankingService;

    /** {@inheritDoc} 回复中的例子与当前榜单使用相同的分类和参数。 */
    @Override
    public String resultUsage(CommandInvocation invocation) {
        WarframeRankingQuery query = parse(invocation);
        WarframeRankingCategory category = query == null ? WarframeRankingCategory.OVERVIEW : query.category();
        String trigger = invocation.matchedAlias();
        String prefix = "排行".equals(trigger) ? trigger : trigger + " ";
        if (category.riven()) {
            String weaponType = category == WarframeRankingCategory.RIVEN ? ""
                : category == WarframeRankingCategory.RIVEN_MELEE ? "近战" : category.label();
            String queryPrefix = RIVEN_ALIAS.equals(trigger) ? trigger : prefix + RIVEN_ALIAS;
            return "「" + queryPrefix + weaponType + "新」看本轮 · 「" + queryPrefix + weaponType + "七日反」看历史";
        }
        return switch (category) {
            case OVERVIEW -> "「%1$s战甲」「%1$s赋能0级」「%1$s全成交量」".formatted(prefix);
            case ARCANE, MOD, PRIME_MOD -> "「%1$s0级」「%1$s满级七日最低」".formatted(prefix + category.label());
            default -> "「%1$s最低」「%1$s七日加权2」".formatted(prefix + category.label());
        };
    }

    /** {@inheritDoc} 连写的任意顺序参数按最长关键词读取，未知或重复参数静默拒绝。 */
    @Override
    public WarframeRankingQuery parse(CommandInvocation invocation) {
        return parseRanking(invocation.matchedAlias(), invocation.arguments());
    }

    /** 前置形式必须包含有效分类或筛选词，单独的页码不能触发查询。 */
    @Override
    public boolean acceptsLeadingArguments(String alias, String arguments) {
        return !arguments.isBlank() && arguments.length() <= WarframeCommandInputConstants.MAX_QUERY_LENGTH
            && !PAGE_NUMBER.matcher(arguments).matches() && parseRanking(alias, arguments) != null;
    }

    /** 前置示例保留空格，兼容要求空白边界的自定义触发词。 */
    @Override
    public String leadingArgumentsExample(CommandInvocation invocation) {
        String trigger = invocation.matchedAlias();
        return RIVEN_ALIAS.equals(trigger) ? "" : "「战甲 " + trigger + "」「紫卡 " + trigger + "」";
    }

    /** 触发词前后的参数使用同一套无序解析，未知、互斥或重复条件返回空。 */
    private static WarframeRankingQuery parseRanking(String alias, String arguments) {
        if (arguments.length() > WarframeCommandInputConstants.MAX_QUERY_LENGTH)
            return null;
        Integer page = null;
        WarframeRankingCategory category = null;
        Metric metric = null;
        Period period = null;
        Rank rank = null;
        boolean ascending = false;
        boolean all = false;
        boolean riven = RIVEN_ALIAS.equals(alias);
        int end = 0;
        Matcher matcher = TOKEN.matcher(arguments);
        while (matcher.find()) {
            String token = matcher.group(1).toUpperCase(Locale.ROOT);
            end = matcher.end();
            switch (token) {
                case ASCENDING, "反序" -> {
                    if (ascending)
                        return null;
                    ascending = true;
                }
                case ALL -> {
                    if (all)
                        return null;
                    all = true;
                }
                case RIVEN_ALIAS -> {
                    if (riven)
                        return null;
                    riven = true;
                }
                case "0级", "零级", "满级" -> {
                    if (rank != null)
                        return null;
                    rank = "满级".equals(token) ? Rank.MAX : Rank.ZERO;
                }
                case "今日", TODAY_ALIAS, "七日", HISTORY_ALIAS -> {
                    if (period != null)
                        return null;
                    period = "今日".equals(token) || TODAY_ALIAS.equals(token) ? Period.TODAY : Period.WEEK;
                }
                case "加权", "最低", "成交量", "中位价" -> {
                    if (metric != null)
                        return null;
                    metric = Arrays.stream(Metric.values()).filter(value -> value.label().equals(token)).findFirst()
                        .orElseThrow();
                }
                default -> {
                    if (PAGE_NUMBER.matcher(token).matches()) {
                        if (page != null || (page = pageNumber(token)) < 1)
                            return null;
                    } else {
                        if (category != null)
                            return null;
                        category = WarframeRankingCategory.fromLabel(token).orElseThrow();
                    }
                }
            }
        }
        if (!arguments.substring(end).isBlank())
            return null;
        // 裸命令与显式「排行 战甲」一致，已有的全市场和紫卡筛选仍保留各自的作用域。
        if (category == null) {
            if (riven || metric != null && metric.riven())
                category = WarframeRankingCategory.RIVEN;
            else
                category = arguments.isBlank() ? WarframeRankingCategory.WARFRAME : WarframeRankingCategory.OVERVIEW;
        }
        if (riven && category == WarframeRankingCategory.MELEE)
            category = WarframeRankingCategory.RIVEN_MELEE;
        if (riven && !category.riven() || category.riven() && rank != null
            || metric != null && category.riven() != metric.riven())
            return null;
        Metric sort = metric == null ? (category.riven() ? Metric.MEDIAN : Metric.WEIGHTED) : metric;
        return new WarframeRankingQuery(category, sort, period == null ? Period.TODAY : period,
            rank == null ? Rank.MAX : rank, page == null ? 1 : page, ascending, all);
    }

    /** {@inheritDoc} 展示目标榜单并提供同类榜单的快捷入口。 */
    @Override
    public CommandResult handle(CommandInvocation invocation, WarframeRankingQuery warframeRankingQuery) {
        if (warframeRankingQuery == null)
            return null;
        WarframeRankingVO ranking = warframeRankingService.ranking(warframeRankingQuery);
        if (warframeRankingQuery.page() > ranking.totalPages())
            return null;
        return CommandResult.of(List.of(new ReplyBlock.HtmlData<>(ranking),
            navigation(3, categoryLinks(invocation.commandCode(), warframeRankingQuery))));
    }

    /** 当前分类以外的入口沿用排序、强化等级和方向，从该分类第一名开始显示。 */
    private static List<RelatedCommand> categoryLinks(String code, WarframeRankingQuery warframeRankingQuery) {
        Stream<WarframeRankingCategory> categories = warframeRankingQuery.category().riven()
            ? Stream.concat(
                Stream.of(WarframeRankingCategory.WARFRAME, WarframeRankingCategory.ARCANE, WarframeRankingCategory.MOD,
                    WarframeRankingCategory.OVERVIEW),
                Arrays.stream(WarframeRankingCategory.values()).filter(WarframeRankingCategory::riven))
            : Stream.concat(Stream.concat(Stream.of(WarframeRankingCategory.OVERVIEW),
                WarframeRankingCategory.OVERVIEW_GROUPS.stream()), Stream.of(WarframeRankingCategory.RIVEN));
        return categories
            .filter(category -> category != warframeRankingQuery.category()
                || warframeRankingQuery.all() && category == WarframeRankingCategory.OVERVIEW)
            .map(category -> relatedQuery(code, category.label(),
                category.label() + categoryArguments(warframeRankingQuery, category)))
            .toList();
    }

    /** 同类型的榜单沿用筛选，切换到其他统计类型时使用该榜单的默认口径。 */
    private static String categoryArguments(WarframeRankingQuery warframeRankingQuery,
        WarframeRankingCategory targetCategory) {
        if (warframeRankingQuery.category().riven() != targetCategory.riven())
            return "";
        String args = " " + warframeRankingQuery.period().label() + " " + warframeRankingQuery.metric().label();
        if (!warframeRankingQuery.category().riven())
            args += " " + warframeRankingQuery.rank().label();
        if (warframeRankingQuery.ascending())
            args += " " + ASCENDING;
        return args;
    }
}
