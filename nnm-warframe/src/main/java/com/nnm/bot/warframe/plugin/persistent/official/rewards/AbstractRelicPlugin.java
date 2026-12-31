package com.nnm.bot.warframe.plugin.persistent.official.rewards;

import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.PagedCommand;
import com.nnm.bot.warframe.constant.WarframeCommandInputConstants.BareNumber;
import com.nnm.bot.warframe.constant.WarframeCommandInputConstants;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.WarframeRelicCommandDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.WarframeRelicDetailsDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.WarframeRelicSourcesDTO;
import com.nnm.bot.warframe.persistent.official.pojo.vo.rewards.WarframeRelicSourcesVO;
import com.nnm.bot.warframe.persistent.official.pojo.vo.rewards.WarframeRelicVO;
import com.nnm.bot.warframe.persistent.official.service.rewards.WarframeRelicService;
import com.nnm.bot.warframe.plugin.WarframeCommandArguments.PagedInput;
import com.nnm.bot.warframe.plugin.WarframeCommandArguments;
import com.nnm.bot.warframe.plugin.WarframeCommandChoices;
import com.nnm.bot.warframe.runtime.mapper.market.WarframeCurrencyIconMapper;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketDucatsService;
import jakarta.annotation.Resource;
import java.util.List;

import static com.nnm.bot.warframe.runtime.constant.WarframeWorldStateDisplayConstants.DUCATS_CURRENCY_KEY;
import static com.nnm.bot.warframe.runtime.constant.WarframeWorldStateDisplayConstants.PLATINUM_CURRENCY_KEY;

/**
 * 遗物查询公共层。
 *
 * <p>
 * 从官方遗物根关系树读取奖励和地点；同身份自维护整树优先，不跨来源拼接明细。
 * </p>
 */
abstract class AbstractRelicPlugin extends BotPlugin<WarframeRelicCommandDTO> implements PagedCommand {

    /**
     * 将末尾的页码从遗物检索文本中分离。
     *
     * @param invocation 当前命令调用。
     * @return 查询对象；非法分页时为 null。
     */
    @Override
    public WarframeRelicCommandDTO parse(CommandInvocation invocation) {
        return parseQuery(invocation.arguments());
    }

    @Resource
    protected WarframeRelicService warframeRelicService;

    /** 批量读取可见部件的成交快照。 */
    @Resource
    private WarframeMarketDucatsService warframeMarketDucatsService;
    /** 交易单位使用社区维护的货币图标。 */
    @Resource
    private WarframeCurrencyIconMapper warframeCurrencyIconMapper;

    /** {@inheritDoc} */
    @Override
    public String resultUsage(CommandInvocation invocation) {
        return "「%1$s 后纪 M5」查奖励，「%1$s 小丑」「%1$s Mirage Prime 系统」反查遗物".formatted(invocation.matchedAlias());
    }

    /**
     * 查询遗物与奖励的对应资料。
     *
     * @param warframeRelicCommandDTO 遗物名称及页码。
     * @return 当前页的展示结果，空结果返回 null。
     */
    protected CommandResult relics(CommandInvocation invocation, WarframeRelicCommandDTO warframeRelicCommandDTO) {
        if (warframeRelicCommandDTO == null
            || warframeRelicCommandDTO.keyword().length() > WarframeCommandInputConstants.MAX_QUERY_LENGTH)
            return null;
        // 反查成功后不再走单枚详情分页，也不为不相关的奖励查询行情。超出页数不能切换查询语义。
        String keyword = warframeRelicCommandDTO.keyword();
        WarframeRelicSourcesDTO sources = warframeRelicService.findRewardSources(keyword);
        if (!sources.choices().isEmpty()) {
            String pageSuffix = warframeRelicCommandDTO.page() > 1 ? " " + warframeRelicCommandDTO.page() : "";
            return WarframeCommandChoices.select(invocation, sources.choices(), name -> name,
                name -> name + pageSuffix);
        }
        if (!sources.parts().isEmpty()) {
            WarframeRelicSourcesVO page = WarframeRelicSourcesVO.page(keyword, sources, warframeRelicCommandDTO.page());
            return page.parts().isEmpty() ? null : CommandResult.html(page);
        }
        List<WarframeRelicDetailsDTO> details = warframeRelicService.findDetails(keyword);
        if (details.isEmpty())
            return null;
        WarframeRelicVO display =
            WarframeRelicVO.relics(warframeRelicCommandDTO.keyword(), details, warframeRelicCommandDTO.page(),
                warframeMarketDucatsService::relicQuotes, warframeCurrencyIconMapper.resolve(DUCATS_CURRENCY_KEY),
                warframeCurrencyIconMapper.resolve(PLATINUM_CURRENCY_KEY));
        return display.items().isEmpty() ? null : CommandResult.html(display);
    }

    /**
     * 将外部输入解析为明确的业务数据对象。
     *
     * @param arguments 当前命令或操作的参数。
     * @return 查询对象。
     */
    private WarframeRelicCommandDTO parseQuery(String arguments) {
        PagedInput parsed = WarframeCommandArguments.page(arguments, BareNumber.SUFFIX);
        return parsed.page() < 1 ? null : new WarframeRelicCommandDTO(parsed.keyword(), parsed.page());
    }

}
