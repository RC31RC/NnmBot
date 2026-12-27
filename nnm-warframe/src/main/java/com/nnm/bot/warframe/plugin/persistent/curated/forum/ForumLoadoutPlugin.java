package com.nnm.bot.warframe.plugin.persistent.curated.forum;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.core.messaging.constant.BotMessageConstants;
import com.nnm.bot.core.messaging.model.RelatedCommand;
import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandPage;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.PagedCommand;
import com.nnm.bot.core.plugin.api.ReplyAction;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.persistent.curated.config.forum.ForumProperties;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.forum.ForumLoadoutCommandDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.query.forum.ForumArticleSearchQuery;
import com.nnm.bot.warframe.persistent.curated.pojo.vo.forum.ForumArticleVO;
import com.nnm.bot.warframe.persistent.curated.service.forum.ForumArticleService;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 查询管理端维护的配装文章，只返回文章地址，不把正文塞进机器人消息。
 */
@BotPluginCommand(code = WarframeCommandCodes.FORUM_LOADOUT, matchType = MatchType.PREFIX)
// wf_forum_article：按标题、分类和标签检索文章 URL；正文只保留在文章页面，不作为机器人数据返回。
public class ForumLoadoutPlugin extends BotPlugin<ForumLoadoutCommandDTO> implements PagedCommand {

    /**
     * 提供命令的使用说明回复块。
     *
     * @param invocation 已经匹配的命令及其触发消息上下文
     * @return 命令的使用说明回复块
     */
    @Override
    public ReplyBlock.HtmlData<?> usage(CommandInvocation invocation) {
        return ReplyBlock.HtmlData.usage(
            "格式：%s 关键词，也可以按分类或标签查询，例如：%s 分类:钓鱼攻略".formatted(invocation.matchedAlias(), invocation.matchedAlias()));
    }

    /** {@inheritDoc} 结果模板展示当前触发词的简短示例。 */
    @Override
    public String resultUsage(CommandInvocation invocation) {
        return "「%1$s 标题:伯斯顿 标签:暴击」".formatted(invocation.matchedAlias());
    }

    /**
     * 取得已匹配的命令参数，供业务命令解析。
     *
     * @param invocation 当前命令调用
     * @return 已规范化的命令参数
     */
    @Override
    public ForumLoadoutCommandDTO parse(CommandInvocation invocation) {
        String input = CharSequenceUtil.trim(invocation.arguments());
        return CharSequenceUtil.isBlank(input) ? null : new ForumLoadoutCommandDTO(input, parseQuery(input));
    }

    /** 按启用状态和搜索条件获取有序文章。 */
    @Resource
    private ForumArticleService forumArticleService;

    /** 使用论坛配置构造公开文章链接。 */
    @Resource
    private ForumProperties forumProperties;

    /**
     * 根据命令参数调用业务服务并组装命令结果。
     *
     * @param invocation 命令执行上下文，包含用户、作用域和已匹配参数。
     * @return 命令处理结果，包含文本、展示对象或明确的输入错误。
     */
    @Override
    public CommandResult handle(CommandInvocation invocation, ForumLoadoutCommandDTO parsed) {
        if (parsed == null || parsed.query().isBlank()) {
            return null;
        }
        List<ForumArticleVO> articles = forumArticleService.searchEnabled(parsed.query());
        if (CollUtil.isEmpty(articles)) {
            return null;
        }
        int rows = BotMessageConstants.MAX_KEYBOARD_ROWS;
        int pageSize = articles.size() > rows ? rows - 1 : rows;
        CommandPage page = CommandPage.select(invocation, articles.size(), pageSize);
        List<ReplyAction> links = new ArrayList<>();
        StringBuilder summary = new StringBuilder("找到 ").append(articles.size()).append(" 篇相关配装文章");
        if (page.total() > 1)
            summary.append(" · ").append(page.number()).append(" / ").append(page.total());
        for (ForumArticleVO article : articles.subList(page.start(), page.end())) {
            String category = CharSequenceUtil.blankToDefault(article.category(), "未分类");
            String label = (article.title() + " · " + category).replaceAll("(?U)\\s+", " ").strip();
            if (label.length() > BotMessageConstants.MAX_BUTTON_LABEL_LENGTH) {
                summary.append("\n").append(page.start() + links.size() + 1).append(". ").append(label);
                label = "打开第 " + (page.start() + links.size() + 1) + " 篇配装";
            }
            links.add(new ReplyAction.Link(label, forumProperties.publicArticleUrl(article.id()), true));
        }
        // 文章链接是查询结果，翻页是可选操作；无键盘时仍要保留完整 URL。
        // 配装搜索支持带引号的标题与分类，沿用本次解析前的检索串，不能拆词后重组。
        // 为本次触发词和最大页码留足空间，超长查询保留原文并提示手动翻页。
        int longestPageLength = invocation.matchedAlias().length() + 1 + invocation.arguments().length()
            + (" 第" + page.total() + "页").length();
        List<RelatedCommand> paging = longestPageLength > BotMessageConstants.MAX_COMMAND_ACTION_LENGTH ? List.of()
            : CommandPage.navigation(invocation.commandCode(), invocation.arguments(), page.number(), page.total());
        if (page.total() > 1 && paging.isEmpty())
            summary.append("\n翻页请在原命令后加「第N页」。");
        List<ReplyBlock> blocks = new ArrayList<>();
        blocks.add(new ReplyBlock.Text(summary.toString()));
        blocks.add(new ReplyBlock.Actions(1, links));
        if (!paging.isEmpty())
            blocks.add(navigation(paging.size(), paging));
        return CommandResult.of(blocks);
    }

    /**
     * 支持“标题:”、“分类:”和“标签:”字段条件；没有前缀的多个词要求同时命中， 这样既兼容简单的 wf配装 词条，也能精确筛选分类和标签。
     *
     * @param raw 原始。
     * @return 论坛文章搜索查询对象。
     */
    private static ForumArticleSearchQuery parseQuery(String raw) {
        List<String> keywords = new ArrayList<>();
        List<String> tags = new ArrayList<>();
        StringBuilder title = new StringBuilder();
        StringBuilder category = new StringBuilder();
        List<String> tokens = tokenize(raw);
        for (int index = 0; index < tokens.size(); index++) {
            String token = tokens.get(index);
            int separator = fieldSeparator(token);
            if (separator < 1) {
                keywords.add(token);
                continue;
            }
            String prefix = token.substring(0, separator).toLowerCase(Locale.ROOT);
            String value = CharSequenceUtil.trim(token.substring(separator + 1));
            // 兼容“标题: "带空格的标题"”这种写法；tokenizer 会把引号内容保留为一个 token。
            if (CharSequenceUtil.isBlank(value) && index + 1 < tokens.size()) {
                value = tokens.get(++index);
            }
            switch (prefix) {
                case "标题", "title" -> append(title, value);
                case "分类", "category", "分类名" -> append(category, value);
                case "标签", "tag", "tags" -> splitTags(value, tags);
                default -> keywords.add(token);
            }
        }
        return new ForumArticleSearchQuery(title.toString(), category.toString(), tags, keywords);
    }

    /**
     * 一个标签字段可以携带多个完整标签，例如： {@code 标签:melee,steel-path} 或 {@code 标签:melee、steel-path}。 标题和分类不在这里拆分，因为它们允许包含空格。
     *
     * @param value 待校验或规范化的文本。
     * @param target 本次操作的目标对象或路径。
     */
    private static void splitTags(String value, List<String> target) {
        for (String tag : CharSequenceUtil.emptyIfNull(value).split("[,，、\\s]+")) {
            if (CharSequenceUtil.isNotBlank(tag)) {
                target.add(CharSequenceUtil.trim(tag));
            }
        }
    }

    /**
     * 按聊天命令语法切分参数：连续空白分隔普通词，单引号和双引号保留其中的空格。 未闭合引号也按普通文本收尾，避免用户输入错误导致整个插件抛异常。
     *
     * @param raw 原始。
     * @return 按当前条件筛选或转换后的数据集合。
     */
    private static List<String> tokenize(String raw) {
        List<String> tokens = new ArrayList<>();
        StringBuilder token = new StringBuilder();
        char quote = 0;
        boolean escaped = false;
        for (char current : CharSequenceUtil.trim(CharSequenceUtil.emptyIfNull(raw)).toCharArray()) {
            if (escaped) {
                token.append(current);
                escaped = false;
                continue;
            }
            if (current == '\\' && quote != 0) {
                escaped = true;
                continue;
            }
            if (quote != 0) {
                if (current == quote) {
                    quote = 0;
                } else {
                    token.append(current);
                }
                continue;
            }
            if (current == '\'' || current == '"') {
                quote = current;
            } else if (Character.isWhitespace(current)) {
                if (CharSequenceUtil.isNotEmpty(token)) {
                    tokens.add(token.toString());
                    token.setLength(0);
                }
            } else {
                token.append(current);
            }
        }
        if (escaped) {
            token.append('\\');
        }
        if (CharSequenceUtil.isNotEmpty(token)) {
            tokens.add(token.toString());
        }
        return tokens;
    }

    /**
     * 查找命令词中首个半角或全角冒号，确定字段名与值的分界。
     *
     * @param token 已完成引号和转义处理的单个命令词。
     * @return 首个字段分隔符的下标；不存在时返回 -1。
     */
    private static int fieldSeparator(String token) {
        int ascii = token.indexOf(':');
        int fullWidth = token.indexOf('：');
        if (ascii < 0) {
            return fullWidth;
        }
        if (fullWidth < 0) {
            return ascii;
        }
        return Math.min(ascii, fullWidth);
    }

    /**
     * 将一段字段值追加到目标文本，已有内容时先补一个空格。
     *
     * @param textBuilder 本次操作的目标对象或路径。
     * @param value 待校验或规范化的文本。
     */
    private static void append(StringBuilder textBuilder, String value) {
        if (CharSequenceUtil.isNotEmpty(textBuilder)) {
            textBuilder.append(' ');
        }
        textBuilder.append(value);
    }
}
