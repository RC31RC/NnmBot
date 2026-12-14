package com.nnm.bot.warframe.plugin.persistent.official.rewards;

import com.nnm.bot.warframe.constant.WarframeCommandInputConstants;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.WarframeRelicDetailsDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.WarframeRelicCommandDTO;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.warframe.persistent.official.pojo.vo.rewards.WarframeRelicVO;
import com.nnm.bot.warframe.persistent.official.service.rewards.WarframeRelicService;
import com.nnm.bot.warframe.persistent.official.service.image.WarframeImageResolver;
import com.nnm.bot.warframe.plugin.WarframeCommandArguments;
import com.nnm.bot.warframe.constant.WarframeCommandInputConstants.BareNumber;
import com.nnm.bot.warframe.plugin.WarframeCommandArguments.PagedInput;
import jakarta.annotation.Resource;
import java.util.List;

/**
 * 遗物查询公共层。
 *
 * <p>
 * 从官方遗物根关系树读取奖励和地点；同身份自维护整树优先，不跨来源拼接明细。
 * </p>
 */
abstract class AbstractRelicPlugin extends BotPlugin<WarframeRelicCommandDTO> {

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
    protected WarframeRelicService relicService;

    @Resource
    private WarframeImageResolver imageResolver;

    /** {@inheritDoc} */
    @Override
    public String resultUsage(CommandInvocation invocation) {
        return "「%1$s 古纪 A1」「%1$s 福马 2」".formatted(invocation.matchedAlias());
    }

    /**
     * 查询遗物与奖励的对应资料。
     *
     * @param query 遗物名称及页码。
     * @return 当前页的展示结果，空结果返回 null。
     */
    protected CommandResult relics(WarframeRelicCommandDTO query) {
        if (query == null || query.keyword().length() > WarframeCommandInputConstants.MAX_QUERY_LENGTH)
            return null;
        List<WarframeRelicDetailsDTO> details = relicService.findDetails(query.keyword());
        if (details.isEmpty())
            return null;
        WarframeRelicVO display = WarframeRelicVO.relics(query.keyword(), details, query.page(),
            relic -> imageResolver.resolve(relic.icon(), relic.sourceCode()));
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
