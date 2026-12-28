package com.nnm.bot.warframe.plugin.persistent.official.reference;

import cn.hutool.core.util.StrUtil;
import com.nnm.bot.common.response.PageResult;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.core.messaging.constant.BotMessageConstants;
import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.ReplyAction;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.constant.WarframeCommandInputConstants.BareNumber;
import com.nnm.bot.warframe.constant.WarframeCommandInputConstants;
import com.nnm.bot.warframe.constant.WarframeManagementErrorCode;
import com.nnm.bot.warframe.constant.WarframeWikiSection;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeWikiPageDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.query.reference.WarframeWikiQuery;
import com.nnm.bot.warframe.persistent.curated.pojo.vo.reference.WarframeWikiPageVO;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeWikiSearchService;
import com.nnm.bot.warframe.persistent.official.pojo.vo.crafting.WarframeRecipeVO;
import com.nnm.bot.warframe.persistent.official.service.crafting.WarframeRecipeService;
import com.nnm.bot.warframe.persistent.official.service.reference.WarframeCatalogService;
import com.nnm.bot.warframe.plugin.WarframeCommandArguments.PagedInput;
import com.nnm.bot.warframe.plugin.WarframeCommandArguments;
import jakarta.annotation.Resource;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.springframework.web.util.UriUtils;

/** 普通消息返回 Wiki 跳转按钮，结构化查询返回对应的已采纳资料。 */
@BotPluginCommand(code = WarframeCommandCodes.WIKI, matchType = MatchType.PREFIX)
public class WikiPlugin extends BotPlugin<WarframeWikiQuery> {
    private static final String WIKI_ARTICLE_BASE_URL = "https://warframe.huijiwiki.com/wiki/";
    // 每个候选占一行，按统一操作行数分页。
    private static final int CANDIDATES_PER_REPLY = BotMessageConstants.MAX_KEYBOARD_ROWS;

    /** 结构化资料查询与网页搜索共用 Wiki 的命令准入、冷却及计费。 */
    @Resource
    private WarframeCatalogService warframeCatalogService;
    /** 配方沿用已采纳资料的制作与道场视图。 */
    @Resource
    private WarframeRecipeService warframeRecipeService;

    /** 从已确认的 Wiki 页名中提供稳定排序的候选。 */
    @Resource
    private WarframeWikiSearchService warframeWikiSearchService;

    /**
     * @param commandInvocation 当前命令的触发上下文
     * @return 包含触发别名和可选候选序号的用法块
     */
    @Override
    public ReplyBlock.HtmlData<?> usage(CommandInvocation commandInvocation) {
        String matchedCommandAlias = commandInvocation.matchedAlias();
        return ReplyBlock.HtmlData.usage("输入关键词和可选的候选序号，例如「%s 暗影福马 2」。".formatted(matchedCommandAlias));
    }

    /**
     * 解析关键词和尾部的候选序号。
     *
     * @param commandInvocation 当前命令的触发上下文
     * @return 本地查询用的关键词及候选位置
     */
    @Override
    public WarframeWikiQuery parse(CommandInvocation commandInvocation) {
        String commandArguments = StrUtil.trim(StrUtil.nullToEmpty(commandInvocation.arguments()));
        if (commandArguments.length() > WarframeCommandInputConstants.MAX_QUERY_LENGTH)
            return null;
        PagedInput parsed = WarframeCommandArguments.page(commandArguments, BareNumber.SUFFIX);
        // 先让受管的完整标题消除尾部数字歧义，例如 Update 43。未命中时仍按候选序号解析。
        if (!commandArguments.equals(parsed.keyword())
            && !warframeWikiSearchService.findExactTitles(commandArguments).isEmpty())
            return new WarframeWikiQuery(commandArguments, 1, WarframeWikiSection.PAGE_LINKS, null, null);
        return parsed.page() > 0
            ? new WarframeWikiQuery(parsed.keyword(), parsed.page(), WarframeWikiSection.PAGE_LINKS, null, null) : null;
    }

    /**
     * 普通消息生成一组直达链接，结构化查询按指定视图返回页名或游戏资料。
     *
     * @param commandInvocation 当前命令的触发上下文
     * @param warframeWikiQuery 关键词及请求显示的候选
     * @return 链接按钮或结构化查询结果，无内容时返回空值
     */
    @Override
    public CommandResult handle(CommandInvocation commandInvocation, WarframeWikiQuery warframeWikiQuery) {
        if (warframeWikiQuery == null || StrUtil.isBlank(warframeWikiQuery.keyword()))
            return null;
        // 普通消息只能进入 PAGE_LINKS，其他视图由受控的结构化调用选择，空结果不结算。
        if (warframeWikiQuery.section() == WarframeWikiSection.PAGE_CANDIDATES) {
            // 工具先用名称索引，只有未命中才计算模糊建议。唯一建议也不能授权自动读取。
            String keyword = warframeWikiQuery.keyword();
            List<String> exactTitles = warframeWikiSearchService.findExactTitles(keyword);
            boolean exact = !exactTitles.isEmpty();
            List<String> titles = exact ? exactTitles
                : warframeWikiSearchService.search(keyword).stream().map(WarframeWikiPageDTO::pageTitle).toList();
            PageResult<String> page = PageResult.slice(titles, warframeWikiQuery.choice(), CANDIDATES_PER_REPLY);
            BusinessAssert.isTrue(!page.records().isEmpty(), WarframeManagementErrorCode.ENTITY_NAME_NOT_MATCHED);
            return CommandResult.html(
                page.mapRecords(title -> new WarframeWikiPageVO(title, articleUrl(title), exact, titles.size() > 1)));
        }
        if (warframeWikiQuery.section() == WarframeWikiSection.GET_BLUEPRINT) {
            WarframeRecipeVO recipes =
                warframeRecipeService.page(warframeWikiQuery.keyword(), null, warframeWikiQuery.choice());
            BusinessAssert.isTrue(!recipes.items().isEmpty(), WarframeManagementErrorCode.ENTITY_NAME_NOT_MATCHED);
            return CommandResult.html(recipes);
        }
        if (warframeWikiQuery.section() != WarframeWikiSection.PAGE_LINKS) {
            PageResult<?> details = switch (warframeWikiQuery.section()) {
                case GET_DROP_SOURCES, GET_SOURCE_DROPS -> warframeCatalogService.drops(warframeWikiQuery);
                default -> warframeCatalogService.lookup(warframeWikiQuery);
            };
            // 结构化资料缺失时返回明确原因，便于调用方继续查证，不把鉴权或冷却失败误判成未收录。
            BusinessAssert.isTrue(!details.records().isEmpty(), WarframeManagementErrorCode.ENTITY_NAME_NOT_MATCHED);
            return CommandResult.html(details);
        }
        List<WarframeWikiPageDTO> pages = warframeWikiSearchService.search(warframeWikiQuery.keyword());
        int choice = warframeWikiQuery.choice();
        if (choice < 1 || choice > pages.size())
            return null;
        int start = (choice - 1) / CANDIDATES_PER_REPLY * CANDIDATES_PER_REPLY;
        int end = Math.min(start + CANDIDATES_PER_REPLY, pages.size());
        List<WarframeWikiPageDTO> shown = new ArrayList<>(pages.subList(start, end));
        WarframeWikiPageDTO selected = shown.remove(choice - start - 1);
        shown.addFirst(selected);
        List<ReplyAction> links = new ArrayList<>(shown.size());
        for (WarframeWikiPageDTO warframeWikiPage : shown) {
            String pageTitle = warframeWikiPage.pageTitle();
            links.add(new ReplyAction.Link(StrUtil.subPre(pageTitle, BotMessageConstants.MAX_BUTTON_LABEL_LENGTH),
                articleUrl(pageTitle), true));
        }
        String text = "Warframe Wiki";
        if (pages.size() > 1)
            text += "\n第 %d–%d 项，共 %d 项。".formatted(start + 1, end, pages.size());
        if (end < pages.size())
            text += "\n更多结果可用「%s %s %d」查看。".formatted(commandInvocation.matchedAlias(), warframeWikiQuery.keyword(),
                end + 1);
        return CommandResult.of(List.of(new ReplyBlock.Text(text), new ReplyBlock.Actions(1, links)));
    }

    /** 消息按钮和工具回执使用同一受管站点，页名中的查询串和锚点字符不得改变目标。 */
    private static String articleUrl(String pageTitle) {
        return WIKI_ARTICLE_BASE_URL + UriUtils.encodePath(pageTitle, StandardCharsets.UTF_8);
    }
}
