package com.nnm.bot.warframe.plugin.persistent.official.reference;

import cn.hutool.core.util.StrUtil;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.messaging.model.BotMarkdownMessage;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.constant.WarframeCommandInputConstants;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeWikiPageDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.query.reference.WarframeWikiQuery;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeWikiSearchService;
import com.nnm.bot.warframe.persistent.official.constant.OfficialCommandErrorCode;
import com.nnm.bot.warframe.plugin.WarframeCommandArguments;
import jakarta.annotation.Resource;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.web.util.UriUtils;

/** 将 Wiki 候选输出为统一的 Markdown 跳转按钮。 */
@BotPluginCommand(code = WarframeCommandCodes.WIKI, matchType = MatchType.PREFIX)
public class WikiPlugin extends BotPlugin<WarframeWikiQuery> {
    private static final String WIKI_ARTICLE_BASE_URL = "https://warframe.huijiwiki.com/wiki/";
    private static final Pattern CHOICE_SUFFIX = Pattern.compile("\\s+([0-9]+)$");
    // 每个候选占一行，按 QQ 原生键盘的最大行数分页。
    private static final int CANDIDATES_PER_REPLY = 5;
    private static final int MAX_BUTTON_LABEL_LENGTH = 80;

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
        return ReplyBlock.HtmlData
            .usage("格式：%s 关键词 [候选序号]，例如：%s 暗影福马 1".formatted(matchedCommandAlias, matchedCommandAlias));
    }

    /**
     * 解析关键词和作为最后一个参数传入的候选序号。
     *
     * @param commandInvocation 当前命令的触发上下文
     * @return 本地查询用的关键词及候选位置
     */
    @Override
    public WarframeWikiQuery parse(CommandInvocation commandInvocation) {
        String commandArguments = StrUtil.trim(StrUtil.nullToEmpty(commandInvocation.arguments()));
        BusinessAssert.isTrue(commandArguments.length() <= WarframeCommandInputConstants.MAX_QUERY_LENGTH,
            OfficialCommandErrorCode.QUERY_TOO_LONG);
        Matcher candidateNumberSuffix = CHOICE_SUFFIX.matcher(commandArguments);
        if (!candidateNumberSuffix.find())
            return new WarframeWikiQuery(commandArguments, 1);
        return new WarframeWikiQuery(commandArguments.substring(0, candidateNumberSuffix.start()),
            WarframeCommandArguments.readPageNumber(candidateNumberSuffix.group(1)));
    }

    /**
     * 将当前页的 Wiki 直达按钮放进一个 Markdown 回复块，每个按钮单独占一行。
     *
     * @param commandInvocation 当前命令的触发上下文
     * @param warframeWikiQuery 关键词及请求显示的候选
     * @return 当前组的链接按钮，缺少参数时返回用法
     */
    @Override
    public CommandResult handle(CommandInvocation commandInvocation, WarframeWikiQuery warframeWikiQuery) {
        if (StrUtil.isBlank(warframeWikiQuery.keyword()))
            return CommandResult.rejected(usage(commandInvocation));
        List<WarframeWikiPageDTO> pages = warframeWikiSearchService.search(warframeWikiQuery.keyword());
        BusinessAssert.isTrue(!pages.isEmpty(), OfficialCommandErrorCode.WIKI_PAGE_NOT_FOUND);
        int choice = warframeWikiQuery.choice();
        BusinessAssert.isTrue(choice > 0 && choice <= pages.size(), OfficialCommandErrorCode.WIKI_CHOICE_INVALID);
        int start = (choice - 1) / CANDIDATES_PER_REPLY * CANDIDATES_PER_REPLY;
        int end = Math.min(start + CANDIDATES_PER_REPLY, pages.size());
        List<WarframeWikiPageDTO> shown = new ArrayList<>(pages.subList(start, end));
        WarframeWikiPageDTO selected = shown.remove(choice - start - 1);
        shown.addFirst(selected);
        List<BotMarkdownMessage.Button> buttons = new ArrayList<>(shown.size());
        for (WarframeWikiPageDTO warframeWikiPage : shown) {
            String pageTitle = warframeWikiPage.pageTitle();
            buttons.add(new BotMarkdownMessage.Button(StrUtil.subPre(pageTitle, MAX_BUTTON_LABEL_LENGTH),
                WIKI_ARTICLE_BASE_URL + UriUtils.encodePath(pageTitle, StandardCharsets.UTF_8), true, buttons.size()));
        }
        String text = "Warframe Wiki";
        if (pages.size() > 1)
            text += "\n第 %d–%d 项，共 %d 项。".formatted(start + 1, end, pages.size());
        if (end < pages.size())
            text += "\n更多结果可用「%s %s %d」查看。".formatted(commandInvocation.matchedAlias(), warframeWikiQuery.keyword(),
                end + 1);
        return CommandResult
            .of(List.of(new ReplyBlock.Markdown(BotMarkdownMessage.content(text).withButtons(buttons), text)));
    }
}
