package com.nnm.bot.warframe.plugin.persistent.official.rewards;

import com.nnm.bot.warframe.constant.WarframeCommandInputConstants;
import com.nnm.bot.warframe.persistent.official.constant.OfficialCommandErrorCode;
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
     * @param prepared 普通命令不需要准备输入。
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

    /**
     * 查询遗物与奖励的对应资料。
     *
     * @param arguments 当前命令或操作的参数。
     * @return 命令结果对象。
     */
    protected CommandResult relics(WarframeRelicCommandDTO query) {
        if (query == null) {
            return CommandResult.rejected("页码必须为正整数，放在遗物名后，例如「遗物 古纪 A1 2」。");
        }
        if (query.keyword().length() > WarframeCommandInputConstants.MAX_QUERY_LENGTH) {
            return CommandResult.rejected(OfficialCommandErrorCode.QUERY_TOO_LONG.getMessage());
        }
        List<WarframeRelicDetailsDTO> details = relicService.findDetails(query.keyword());
        WarframeRelicVO display = WarframeRelicVO.relics(query.keyword(), details, query.page(),
            relic -> imageResolver.resolve(relic.icon(), relic.sourceCode()));
        return CommandResult.html(display);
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
