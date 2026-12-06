package com.nnm.bot.core.jmcomic.plugin;

import cn.hutool.core.util.StrUtil;
import com.nnm.bot.core.jmcomic.model.JmComicCatalogVO;
import com.nnm.bot.core.jmcomic.model.JmComicDocument;
import com.nnm.bot.core.jmcomic.model.JmComicDownloadLinkVO;
import com.nnm.bot.core.jmcomic.service.JmComicDownloadService;
import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.jmcomic.constant.JmComicTemplateScene;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandAttachment;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.core.plugin.constant.SystemCommandCodes;
import jakarta.annotation.Resource;

/** 查询作品，或在事务外生成单章 PDF 和整部 ZIP 下载链接。 */
@BotPluginCommand(code = SystemCommandCodes.JM, matchType = MatchType.PREFIX)
public class JmPlugin extends BotPlugin<String> {
    private static final String USAGE = "用法：jm <作品号> 查询章节，追加 zip 下载整部，追加章节序号下载单章";

    /** 执行查询和章节下载，不占用命令扣费事务。 */
    @Resource
    private JmComicDownloadService downloadService;

    /**
     * 提供命令的使用说明回复块。
     *
     * @param invocation 已经匹配的命令及其触发消息上下文
     * @return 命令的使用说明回复块
     */
    @Override
    public ReplyBlock.HtmlData<?> usage(CommandInvocation invocation) {
        return ReplyBlock.HtmlData.usage(USAGE);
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
            return CommandResult.rejected(usage(invocation));
        String[] parts = arguments.strip().split("\\s+");
        String id = parts[0];
        if (parts.length == 1)
            return CommandResult.html(JmComicTemplateScene.CATALOG, null,
                JmComicCatalogVO.from(downloadService.findAlbum(id)));
        if (parts.length != 2)
            return CommandResult.rejected(usage(invocation));
        String mode = parts[1];
        String traceId = invocation.context().traceId();
        if ("zip".equalsIgnoreCase(mode))
            return albumLink(downloadService.downloadAlbum(id, traceId));
        if (!mode.matches("[0-9]{1,9}"))
            return CommandResult.rejected(usage(invocation));
        return attachment(downloadService.downloadChapter(id, Integer.parseInt(mode), traceId));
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
