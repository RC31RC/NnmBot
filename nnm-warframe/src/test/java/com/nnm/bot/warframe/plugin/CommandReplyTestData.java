package com.nnm.bot.warframe.plugin;

import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.ReplyBlock;

import java.util.Objects;
import java.util.stream.Collectors;

/** 插件测试读取显式块，不给生产结果模型保留旧固定槽位接口。 */
public final class CommandReplyTestData {
    private CommandReplyTestData() {}

    public static String text(CommandResult result) {
        return result.blocks().stream().map(block -> switch (block) {
            case ReplyBlock.Text text -> text.content();
            case ReplyBlock.HtmlData<?> html -> html.plainText();
            case ReplyBlock.Markdown markdown -> markdown.plainTextContent();
            default -> null;
        }).filter(Objects::nonNull).collect(Collectors.joining("\n"));
    }

    public static Object data(CommandResult result) {
        return result.blocks().stream().filter(ReplyBlock.HtmlData.class::isInstance)
            .map(block -> ((ReplyBlock.HtmlData<?>)block).data()).findFirst().orElse(null);
    }
}
