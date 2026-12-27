package com.nnm.bot.core.jmcomic.plugin;

import cn.hutool.core.util.StrUtil;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.core.jmcomic.constant.JmComicErrorCode;
import com.nnm.bot.core.jmcomic.constant.JmComicTemplateScene;
import com.nnm.bot.core.jmcomic.model.JmComicCatalogVO;
import com.nnm.bot.core.jmcomic.model.JmComicDocument;
import com.nnm.bot.core.jmcomic.model.JmComicDownloadLinkVO;
import com.nnm.bot.core.jmcomic.service.JmComicDownloadService;
import com.nnm.bot.core.messaging.constant.BotMessageConstants.CommandDisplay;
import com.nnm.bot.core.messaging.model.RelatedCommand;
import com.nnm.bot.core.messaging.model.RelatedParameter;
import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandAttachment;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.constant.CommandPresentationConstants.ParameterType;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.core.plugin.constant.SystemCommandCodes;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 查询作品，或在事务外生成单章 PDF 和整部 ZIP 下载链接。 */
@BotPluginCommand(code = SystemCommandCodes.JM, matchType = MatchType.PREFIX)
public class JmPlugin extends BotPlugin<String> {
    private static final String USAGE = """
        %1$s <作品号>             查询章节目录
        %1$s <作品号> p2          查看第 2 页目录
        %1$s <作品号> <章节序号>  下载指定章节
        %1$s <作品号> zip         下载整部
        """;
    private static final Pattern CATALOG_PAGE = Pattern.compile("p([0-9]{1,9})", Pattern.CASE_INSENSITIVE);
    private static final Pattern CHAPTER_NUMBER = Pattern.compile("[0-9]{1,9}");
    private static final RelatedParameter ALBUM_ID = new RelatedParameter("albumId", ParameterType.TOKEN, 16);
    private static final RelatedParameter PAGE_SELECTOR = new RelatedParameter("page", ParameterType.TOKEN, 10);

    /** 执行查询和章节下载，不占用命令扣费事务。 */
    @Resource
    private JmComicDownloadService jmComicDownloadService;

    /**
     * 提供命令的使用说明回复块。
     *
     * @param invocation 已经匹配的命令及其触发消息上下文
     * @return 命令的使用说明回复块
     */
    @Override
    public ReplyBlock.HtmlData<?> usage(CommandInvocation invocation) {
        return ReplyBlock.HtmlData.usage(USAGE.formatted(invocation.matchedAlias()));
    }

    /** {@inheritDoc} 结果模板展示当前触发词的简短示例。 */
    @Override
    public String resultUsage(CommandInvocation invocation) {
        return "「%1$s 作品号 p2」「%1$s 作品号 3」「%1$s 作品号 zip」".formatted(invocation.matchedAlias());
    }

    /**
     * 返回解析。
     *
     * @param invocation 已经匹配的命令及其触发消息上下文
     * @return 解析文本
     */
    @Override
    public String parse(CommandInvocation invocation) {
        return invocation.arguments();
    }

    /**
     * 执行JM插件命令，并组装可供回复层投递的数据。
     *
     * @param invocation 已经匹配的命令及其触发消息上下文
     * @param arguments 参数
     * @return 包含业务状态和待回复内容的命令结果
     */
    @Override
    public CommandResult handle(CommandInvocation invocation, String arguments) {
        if (StrUtil.isBlank(arguments))
            return null;
        String[] parts = arguments.strip().split("\\s+");
        if (parts.length > 2)
            return null;
        try {
            return query(parts, invocation.context().traceId());
        } catch (BusinessException failure) {
            int code = failure.getCode();
            if (code == JmComicErrorCode.INVALID_ALBUM_ID.getCode()
                || code == JmComicErrorCode.INVALID_CHAPTER_NUMBER.getCode()
                || code == JmComicErrorCode.CHAPTER_NUMBER_OUT_OF_RANGE.getCode()
                || code == JmComicErrorCode.CATALOG_PAGE_OUT_OF_RANGE.getCode())
                return null;
            throw failure;
        }
    }

    /** 按已拆分的作品号及可选操作读取目录或生成下载链接。 */
    private CommandResult query(String[] parts, String traceId) {
        if (parts.length == 1)
            return catalog(parts[0], 1);
        // p2 和 zip 是可识别的操作。两个数字依次解释为作品号、章节号。
        boolean modeFirst = CATALOG_PAGE.matcher(parts[0]).matches() || "zip".equalsIgnoreCase(parts[0]);
        String id = parts[modeFirst ? 1 : 0];
        String mode = parts[modeFirst ? 0 : 1];
        Matcher catalogPage = CATALOG_PAGE.matcher(mode);
        if (catalogPage.matches())
            return catalog(id, Integer.parseInt(catalogPage.group(1)));
        if ("zip".equalsIgnoreCase(mode))
            return albumLink(jmComicDownloadService.downloadAlbum(id, traceId));
        if (!CHAPTER_NUMBER.matcher(mode).matches())
            return null;
        return attachment(jmComicDownloadService.downloadChapter(id, Integer.parseInt(mode), traceId));
    }

    /**
     * 用一张图回复当前目录页，前后页以渠道导航块交付。
     *
     * @param albumId 用户指定的作品编号
     * @param page 从 1 开始的目录页码
     * @return 含当页目录及可用导航的命令结果
     */
    private CommandResult catalog(String albumId, int page) {
        JmComicCatalogVO catalog = JmComicCatalogVO.from(jmComicDownloadService.findAlbum(albumId), page);
        List<ReplyBlock> blocks = new ArrayList<>();
        blocks.add(new ReplyBlock.HtmlData<>(JmComicTemplateScene.CATALOG, catalog));
        List<RelatedCommand> pages = new ArrayList<>();
        if (catalog.page() > 1)
            pages.add(catalogPage(catalog.albumId(), "上一页", catalog.page() - 1));
        if (catalog.page() < catalog.totalPages())
            pages.add(catalogPage(catalog.albumId(), "下一页", catalog.page() + 1));
        if (!pages.isEmpty())
            blocks.add(navigation(2, pages));
        return CommandResult.of(blocks);
    }

    /**
     * @param albumId 上游已核对的作品编号
     * @param label 渠道展示的导航文字
     * @param page 目标目录页码
     * @return 对应目录页的快捷入口
     */
    private static RelatedCommand catalogPage(String albumId, String label, int page) {
        return new RelatedCommand(SystemCommandCodes.JM, label, CommandDisplay.OPTIONAL, List.of(
            new RelatedCommand.Argument(ALBUM_ID, albumId), new RelatedCommand.Argument(PAGE_SELECTOR, "p" + page)));
    }

    /**
     * 返回作品链接。
     *
     * @param link 链接
     * @return 包含业务状态和待回复内容的命令结果
     */
    private CommandResult albumLink(JmComicDownloadLinkVO link) {
        long seconds = link.validity().toSeconds();
        String validity = seconds % 60 == 0 ? seconds / 60 + " 分钟" : seconds + " 秒";
        return CommandResult.text("JM %s 整部 ZIP，共 %d 页\n链接自签发起 %s 内有效\n%s".formatted(link.albumId(), link.pageCount(),
            validity, link.url().toASCIIString()));
    }

    /**
     * 返回附件。
     *
     * @param file 文件
     * @return 包含业务状态和待回复内容的命令结果
     */
    private CommandResult attachment(JmComicDocument file) {
        String suffix = "." + file.format().extension();
        String name =
            StrUtil.removeSuffix(file.path().getFileName().toString(), suffix) + "-" + file.pageCount() + "页" + suffix;
        CommandAttachment attachment =
            CommandAttachment.temporaryFile(name, file.format().contentType(), file.path(), file.workspace());
        return CommandResult.file(null, attachment);
    }

}
