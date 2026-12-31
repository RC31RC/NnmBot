package com.nnm.bot.warframe.plugin.persistent.official.reference;

import com.nnm.bot.common.response.PageResult;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.core.messaging.model.RelatedCommand;
import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandPage;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.PagedCommand;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.constant.CommandTemplateScene.Common;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.warframe.constant.WarframeCatalogSection;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.constant.WarframeCommandInputConstants;
import com.nnm.bot.warframe.constant.WarframeManagementErrorCode;
import com.nnm.bot.warframe.persistent.official.pojo.query.reference.WarframeCatalogQuery;
import com.nnm.bot.warframe.persistent.official.pojo.vo.crafting.WarframeRecipeVO;
import com.nnm.bot.warframe.persistent.official.pojo.vo.reference.WarframeCatalogVO.CardVO;
import com.nnm.bot.warframe.persistent.official.service.crafting.WarframeRecipeService;
import com.nnm.bot.warframe.persistent.official.service.reference.WarframeCatalogService;
import com.nnm.bot.warframe.plugin.WarframeCommandArguments;
import jakarta.annotation.Resource;
import java.util.List;

/** 同一资料命令接收群聊分类或工具的类型化参数。只做一次查询，资料识别不再派发其他命令。 */
@BotPluginCommand(code = WarframeCommandCodes.CATALOG, matchType = MatchType.PREFIX)
public final class CatalogPlugin extends BotPlugin<WarframeCatalogQuery> implements PagedCommand {
    /** 复用官方资料、名称索引及掉落投影。 */
    @Resource
    private WarframeCatalogService warframeCatalogService;
    /** 蓝图和部件使用制作服务自己的分页及配方身份。 */
    @Resource
    private WarframeRecipeService warframeRecipeService;

    /** {@inheritDoc} 未指定分类时查询物品身份。 */
    @Override
    public ReplyBlock.HtmlData<?> usage(CommandInvocation invocation) {
        return ReplyBlock.HtmlData.usage("""
            %1$s [分类] 名称 [第2页]。省略分类时识别物品，可用中文、英文或别名。
            分类包括识别、搜索、武器、战甲、MOD、赋能、掉落、掉落表、蓝图和对比。
            %1$s 充沛　%1$s 掉落 弱点吸引　%1$s 对比 Nukor | Kuva Nukor""".formatted(invocation.matchedAlias()));
    }

    /** {@inheritDoc} 结果卡只显示简短示例。 */
    @Override
    public String resultUsage(CommandInvocation invocation) {
        return WarframeCatalogSection.RESOLVE_ENTITY.example(invocation.matchedAlias()) + " "
            + WarframeCatalogSection.GET_DROP_SOURCES.example(invocation.matchedAlias());
    }

    /** 只按独立首词选择类别，数字是名称的一部分。第 N 页后缀沿用命令注册表的解析。 */
    @Override
    public WarframeCatalogQuery parse(CommandInvocation invocation) {
        if (invocation.arguments().length() > WarframeCommandInputConstants.MAX_QUERY_LENGTH)
            return null;
        List<String> words = WarframeCommandArguments.words(invocation.arguments());
        if (words.isEmpty())
            return null;
        WarframeCatalogSection section = WarframeCatalogSection.fromLabel(words.getFirst());
        String keyword = String.join(" ", section == null ? words : words.subList(1, words.size()));
        if (section == null)
            section = WarframeCatalogSection.RESOLVE_ENTITY;
        int page = CommandPage.requested(invocation);
        String other = null;
        if (section == WarframeCatalogSection.COMPARE_WEAPONS) {
            String[] pair = keyword.split("[|｜]", -1);
            if (pair.length != 2 || pair[1].isBlank() || page != 1)
                return null;
            keyword = pair[0].strip();
            other = pair[1].strip();
        }
        return keyword.isBlank() ? null : new WarframeCatalogQuery(keyword, page, section, null, other);
    }

    /** 空页抛出稳定的未命中错误。身份查询本身请求候选列表，返回列表即已完成。 */
    @Override
    public CommandResult handle(CommandInvocation invocation, WarframeCatalogQuery query) {
        if (query == null)
            return CommandResult.interaction(List.of(usage(invocation)));
        if (query.section() == WarframeCatalogSection.GET_BLUEPRINT) {
            WarframeRecipeVO recipes = warframeRecipeService.page(query.keyword(), null, query.page());
            BusinessAssert.isTrue(!recipes.items().isEmpty(), WarframeManagementErrorCode.ENTITY_NAME_NOT_MATCHED);
            return reply(invocation, query, recipes, recipes.items(), recipes.totalPages());
        }
        PageResult<?> details = switch (query.section()) {
            case GET_DROP_SOURCES, GET_SOURCE_DROPS -> warframeCatalogService.drops(query);
            default -> warframeCatalogService.lookup(query);
        };
        BusinessAssert.isTrue(!details.records().isEmpty(), WarframeManagementErrorCode.ENTITY_NAME_NOT_MATCHED);
        return reply(invocation, query, details, details.records(),
            Math.toIntExact(Math.ceilDiv(details.total(), details.size())));
    }

    /** 仅群聊组装展示行和翻页导航。MCP 直接保留原分页对象，图片与文字共用本页内容。 */
    private static CommandResult reply(CommandInvocation invocation, WarframeCatalogQuery query, Object data,
        List<?> entries, int pages) {
        if (invocation.context().isMcpCommand())
            return CommandResult.html(data);
        CardVO card = CatalogPresentation.card(query, entries, pages);
        ReplyBlock.HtmlData<?> block =
            new ReplyBlock.HtmlData<>(Common.PRIMARY, data, card.plainText(), ignored -> card);
        List<RelatedCommand> links =
            CommandPage.navigation(invocation.commandCode(), invocation.arguments(), query.page(), pages);
        return CommandResult.of(links.isEmpty() ? List.of(block) : List.of(block, navigation(2, links)));
    }
}
