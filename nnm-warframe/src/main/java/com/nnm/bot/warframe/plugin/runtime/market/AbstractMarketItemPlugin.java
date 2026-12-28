package com.nnm.bot.warframe.plugin.runtime.market;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.warframe.constant.WarframeCommandInputConstants;
import com.nnm.bot.warframe.constant.WarframeCommandInputConstants.BareNumber;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameDTO;
import com.nnm.bot.warframe.plugin.WarframeCommandArguments;
import com.nnm.bot.warframe.plugin.WarframeCommandArguments.PagedInput;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.MarketErrorCode;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.OrderFilter;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.TrendWindow;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketCommandDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketItemMatchDTO;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketItemMatcher;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;

/** 两个市场入口共用商品身份消歧和无序参数解析，业务查询由各自命令完成。 */
@Slf4j
abstract class AbstractMarketItemPlugin extends AbstractMarketPlugin<WarframeMarketCommandDTO> {
    protected static final Pattern TREND_ARGUMENT = Pattern.compile("(?<!\\S)走势(?!\\S)");
    private static final Set<String> PLATFORMS = Set.of("pc", "ps4", "xbox", "switch", "mobile");
    private static final Pattern TRAILING_TEXT_MENTIONS = Pattern.compile("(?U)(?<!\\S)@[^\\s@]+(?:\\s+@[^\\s@]+)*$");

    /** 使用已采纳的市场目录解析商品及别名。 */
    @Resource
    private WarframeMarketItemMatcher warframeMarketItemMatcher;

    /**
     * 执行市场插件命令，并组装可供回复层投递的数据。
     *
     * @param invocation 已经匹配的命令及其触发消息上下文
     * @param parsed 解析完成的
     * @return 包含业务状态和待回复内容的命令结果
     */
    @Override
    public CommandResult handle(CommandInvocation invocation, WarframeMarketCommandDTO parsed) {
        if (CharSequenceUtil.isBlank(parsed.itemInput())
            || parsed.itemInput().length() > WarframeCommandInputConstants.MAX_QUERY_LENGTH)
            return null;
        // 别名展开和错字纠正可能扫描交易目录，单独计时，避免将其计入上游请求。
        long matchStart = System.nanoTime();
        List<WarframeMarketItemMatchDTO> matches = warframeMarketItemMatcher.match(parsed.itemInput());
        log.info("市场商品匹配完成 trace={} 命令={} 候选数={} 匹配ms={}", invocation.context().traceId(), invocation.commandCode(),
            matches.size(), TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - matchStart));
        if (matches.size() > 1)
            return null;
        String slug;
        if (matches.isEmpty()) {
            // 明确的 Market slug 可以直接查询尚未被本地快照采纳的商品。
            String explicit = parsed.itemInput().strip().toLowerCase(Locale.ROOT).replaceAll("\\s+", "_");
            if (!explicit.matches("[a-z0-9]+(?:_[a-z0-9]+)+"))
                return null;
            slug = explicit;
        } else {
            WarframeOfficialNameDTO warframeOfficialName = matches.getFirst().item();
            slug = CharSequenceUtil.blankToDefault(warframeOfficialName.marketSlug(), warframeOfficialName.bkey());
        }
        try {
            return queryProduct(parsed, slug);
        } catch (BusinessException failure) {
            if (failure.getCode() == MarketErrorCode.ITEM_NOT_FOUND.getCode())
                return null;
            throw failure;
        }
    }

    /** 只查询已消歧的商品或明确提供的市场标识。 */
    protected abstract CommandResult queryProduct(WarframeMarketCommandDTO parsed, String slug);

    /** 走势按时间窗口拆参，订单按页码拆参，物品名和等级共用同一套解析。 */
    static WarframeMarketCommandDTO parseQuery(String raw, boolean isTrend) {
        String arguments = TRAILING_TEXT_MENTIONS.matcher(CharSequenceUtil.trimToEmpty(raw)).replaceFirst("").strip();
        String shortWindow = "(?:48\\s*(?:h|小时|时)|近期)";
        TrendWindow trend = null;
        if (isTrend) {
            arguments = TREND_ARGUMENT.matcher(arguments).replaceAll("").strip();
            String shortWindowOption = "(?i)(?<!\\S)" + shortWindow + "(?!\\S)|" + shortWindow + "$";
            trend = Pattern.compile(shortWindowOption).matcher(arguments).find() ? TrendWindow.HOURS_48
                : TrendWindow.DAYS_90;
            arguments = arguments.replaceAll(shortWindowOption, "").replaceAll("90天(?!\\S)", "").strip();
        }
        PagedInput page = WarframeCommandArguments.page(arguments, isTrend ? BareNumber.NONE : BareNumber.ANY);
        if (page.page() == 0)
            return new WarframeMarketCommandDTO("", "", OrderFilter.ALL, false, 1, null);
        boolean maxLevel = false;
        OrderFilter filter = OrderFilter.ALL;
        String platform = "";
        List<String> item = new ArrayList<>();
        for (String input : page.words()) {
            String token = input;
            // 中文开关允许连写；英文 max 仍要求独立参数，避免破坏物品名称。
            if (token.startsWith("满级") || token.endsWith("满级")) {
                maxLevel = true;
                token = token.replaceAll("^满级|满级$", "");
            }
            String normalized = token.toLowerCase(Locale.ROOT);
            if ("满级".equals(token) || "max".equals(normalized)) {
                maxLevel = true;
            } else if (Set.of("购买", "买家", "buy").contains(normalized)) {
                filter = OrderFilter.BUY;
            } else if (Set.of("出售", "卖家", "sell").contains(normalized)) {
                filter = OrderFilter.SELL;
            } else if (PLATFORMS.contains(normalized)) {
                platform = normalized;
            } else if (CharSequenceUtil.isNotBlank(token)) {
                item.add(token);
            }
        }
        return new WarframeMarketCommandDTO(String.join(" ", item), platform, filter, maxLevel, page.page(), trend);
    }
}
