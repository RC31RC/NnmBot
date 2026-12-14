package com.nnm.bot.warframe.plugin.persistent.official.reference;

import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.constant.WarframeCommandInputConstants;
import com.nnm.bot.warframe.persistent.official.service.reference.WarframeTranslationService;
import jakarta.annotation.Resource;
import com.nnm.bot.warframe.persistent.official.pojo.vo.reference.WarframeTranslationCommandVO;

/** 查询游戏文本翻译。 */
@BotPluginCommand(code = WarframeCommandCodes.TRANSLATION, matchType = MatchType.PREFIX)
// 从当前生效的官方语言根树查询，自维护完整根优先。
public final class TranslationPlugin extends BotPlugin<String> {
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
    private WarframeTranslationService warframeTranslationService;

    /** {@inheritDoc} */
    @Override
    public ReplyBlock.HtmlData<?> usage(CommandInvocation invocation) {
        return ReplyBlock.HtmlData.usage("输入要查询的中文、英文或语言键，例如「%s Forma」。".formatted(invocation.matchedAlias()));
    }

    /** {@inheritDoc} 结果模板展示当前触发词的简短示例。 */
    @Override
    public String resultUsage(CommandInvocation invocation) {
        return "「%1$s 福马」「%1$s Forma」".formatted(invocation.matchedAlias());
    }

    /**
     * 根据命令参数调用业务服务并组装命令结果。
     *
     * @param invocation 命令执行上下文，包含用户、作用域和已匹配参数。
     * @return 翻译结果，无匹配时静默结束。
     */
    @Override
    public CommandResult handle(CommandInvocation invocation, String parsed) {
        if (CharSequenceUtil.isBlank(parsed) || parsed.length() > WarframeCommandInputConstants.MAX_QUERY_LENGTH)
            return null;
        WarframeTranslationCommandVO display = warframeTranslationService.translations(parsed);
        return display.items().isEmpty() ? null : CommandResult.html(display);
    }
}
