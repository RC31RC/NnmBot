package com.nnm.bot.warframe.plugin.persistent.official.reference;

import cn.hutool.core.util.StrUtil;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.constant.WarframeCommandInputConstants;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeWikiPageDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.query.reference.WarframeWikiQuery;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeWikiSearchService;
import com.nnm.bot.warframe.persistent.official.constant.OfficialCommandErrorCode;
import com.nnm.bot.warframe.plugin.WarframeCommandArguments;
import jakarta.annotation.Resource;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 返回最相关的 Wiki 页面，并允许玩家通过序号重新选择。 */
@BotPluginCommand(code = WarframeCommandCodes.WIKI, matchType = MatchType.PREFIX)
public class WikiPlugin extends BotPlugin<Void, WarframeWikiQuery> {
    private static final String WIKI_BASE_URL = "https://warframe.huijiwiki.com/wiki/";
    private static final Pattern CHOICE_SUFFIX = Pattern.compile("\\s+([0-9]+)$");
    private static final int CANDIDATES_PER_REPLY = 12;

    /** 匹配受管资料和 Wiki 页名，提供稳定的候选顺序。 */
    @Resource
    private WarframeWikiSearchService wikiSearch;

    @Override
    protected String usageText(CommandInvocation invocation) {
        return "格式：%s 关键词 [候选序号]，例如：%s 暗影福马 1".formatted(invocation.matchedAlias(), invocation.matchedAlias());
    }

    @Override
    protected WarframeWikiQuery parse(CommandInvocation invocation, Void prepared) {
        String input = StrUtil.trim(StrUtil.nullToEmpty(invocation.arguments()));
        BusinessAssert.isTrue(input.length() <= WarframeCommandInputConstants.MAX_QUERY_LENGTH,
            OfficialCommandErrorCode.QUERY_TOO_LONG);
        Matcher suffix = CHOICE_SUFFIX.matcher(input);
        if (!suffix.find())
            return new WarframeWikiQuery(input, 1);
        return new WarframeWikiQuery(input.substring(0, suffix.start()),
            WarframeCommandArguments.readPageNumber(suffix.group(1)));
    }

    @Override
    public CommandResult handle(CommandInvocation invocation, Void prepared, WarframeWikiQuery query) {
        if (StrUtil.isBlank(query.keyword()))
            return CommandResult.text(usageText(invocation));
        List<WarframeWikiPageDTO> pages = wikiSearch.search(query.keyword());
        BusinessAssert.isTrue(!pages.isEmpty(), OfficialCommandErrorCode.WIKI_PAGE_NOT_FOUND);
        int choice = query.choice();
        BusinessAssert.isTrue(choice > 0 && choice <= pages.size(), OfficialCommandErrorCode.WIKI_CHOICE_INVALID);
        WarframeWikiPageDTO selected = pages.get(choice - 1);
        String slug = URLEncoder.encode(selected.pageName(), StandardCharsets.UTF_8).replace("+", "%20");
        StringBuilder reply = new StringBuilder("Warframe Wiki：").append(selected.title()).append('\n')
            .append(WIKI_BASE_URL).append(slug);
        if (pages.size() == 1)
            return CommandResult.text(reply.toString());

        int start = (choice - 1) / CANDIDATES_PER_REPLY * CANDIDATES_PER_REPLY;
        int end = Math.min(start + CANDIDATES_PER_REPLY, pages.size());
        reply.append("\n候选（共 ").append(pages.size()).append(" 项）");
        for (int index = start; index < end; index++) {
            reply.append('\n').append(index + 1).append(". ").append(pages.get(index).title());
            if (index + 1 == choice)
                reply.append("（当前）");
        }
        reply.append("\n使用「").append(invocation.matchedAlias()).append(' ').append(query.keyword()).append(" 序号」选择候选。");
        if (end < pages.size())
            reply.append(" 输入序号 ").append(end + 1).append(" 可查看下一组。");
        return CommandResult.text(reply.toString());
    }
}
