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
import com.nnm.bot.core.plugin.api.CommandInput;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandInputMode;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.core.plugin.constant.SystemCommandCodes;
import jakarta.annotation.Resource;
import java.util.Optional;
import java.util.function.Supplier;

/** 查询作品，或在事务外准备单章 PDF 和整部 ZIP 下载链接。 */
@BotPluginCommand(code = SystemCommandCodes.JM, matchType = MatchType.PREFIX)
public class JmPlugin extends BotPlugin<CommandResult, String> {
    private static final String USAGE = "用法：jm <作品号> 查询章节，追加 zip 下载整部，追加章节序号下载单章";

    /** 执行查询和章节下载，不占用命令扣费事务。 */
    @Resource
    private JmComicDownloadService downloadService;

    /**
     * 无参数或参数形态不完整时走数据库维护的 JM 使用说明图片，避免启动下载或扣除命令成本。
     *
     * @param invocation 当前命令调用
     * @return 参数为空或不符合 JM 命令形态时为真
     */
    @Override
    public boolean shouldShowFunctionDescription(CommandInvocation invocation) {
        return super.shouldShowFunctionDescription(invocation) || !supportedArgumentShape(invocation.arguments());
    }

    @Override
    public Optional<Supplier<CommandResult>> preparation(CommandInvocation invocation, CommandInput<String> input) {
        String arguments = input.mode() == CommandInputMode.TEXT ? invocation.arguments() : input.parameters();
        if (StrUtil.isBlank(arguments)) {
            return Optional.empty();
        }
        String[] parts = arguments.trim().split("\\s+");
        if (!supportedArgumentShape(arguments)) {
            return Optional.empty();
        }
        String id = parts[0];
        if (parts.length == 1) {
            return Optional.of(() -> CommandResult.html(JmComicTemplateScene.CATALOG, null,
                JmComicCatalogVO.from(downloadService.findAlbum(id))));
        }
        String mode = parts[1];
        String traceId = invocation.context().traceId();
        if ("zip".equalsIgnoreCase(mode)) {
            return Optional.of(() -> albumLink(downloadService.downloadAlbum(id, traceId)));
        }
        return mode.matches("[0-9]{1,9}")
            ? Optional.of(() -> attachment(downloadService.downloadChapter(id, Integer.parseInt(mode), traceId)))
            : Optional.empty();
    }

    @Override
    protected String usageText(CommandInvocation invocation) {
        return USAGE;
    }

    private static boolean supportedArgumentShape(String arguments) {
        if (StrUtil.isBlank(arguments))
            return false;
        String[] parts = arguments.trim().split("\\s+");
        if (parts.length == 1)
            return true;
        if (parts.length != 2)
            return false;
        String mode = parts[1];
        return "zip".equalsIgnoreCase(mode) || mode.matches("[0-9]{1,9}");
    }

    @Override
    public CommandResult handle(CommandInvocation invocation, CommandResult prepared, String parsed) {
        return prepared == null ? CommandResult.rejected(USAGE) : prepared;
    }

    private CommandResult albumLink(JmComicDownloadLinkVO link) {
        long seconds = link.validity().toSeconds();
        String validity = seconds % 60 == 0 ? seconds / 60 + " 分钟" : seconds + " 秒";
        return CommandResult.text("JM %s 整部 ZIP，共 %d 页\n链接自签发起 %s 内有效\n%s".formatted(link.albumId(), link.pageCount(),
            validity, link.url().toASCIIString()));
    }

    private CommandResult attachment(JmComicDocument file) {
        String suffix = "." + file.format().extension();
        String name =
            StrUtil.removeSuffix(file.path().getFileName().toString(), suffix) + "-" + file.pageCount() + "页" + suffix;
        CommandAttachment attachment =
            CommandAttachment.temporaryFile(name, file.format().contentType(), file.path(), file.workspace());
        return CommandResult.file(null, attachment);
    }

}
