package com.nnm.bot.core.plugin.response;

import com.nnm.bot.core.plugin.api.CommandAttachment;
import com.nnm.bot.core.plugin.api.ReplyAction;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.constant.CommandPresentationConstants.CompositionPolicy;

import com.nnm.bot.core.plugin.constant.CommandDeliveryConstants.Presentation;

import com.nnm.bot.core.messaging.model.BotMessagePart;
import com.nnm.bot.core.messaging.model.BotMessagePart.Button;
import com.nnm.bot.core.plugin.api.ReplyBlock.File;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandErrorCode;
import com.nnm.bot.core.plugin.api.ReplyBlock.Image;
import com.nnm.bot.core.plugin.api.ReplyBlock.Markdown;
import com.nnm.bot.core.plugin.api.ReplyBlock.Text;
import java.util.List;
import java.util.ArrayList;
import java.util.stream.Collectors;

/** 单条逻辑消息的渠道编译结果，不含互斥的命令返回模式。 */
public record ResponsePlan(int logicalMessage, int part, List<ReplyBlock> blocks, List<PlannedReplyAction> actions,
    String mentionUserId, CompositionPolicy composition, boolean plainMarkdown) {
    /**
     * 初始化响应方案持有的状态与依赖。
     *
     * @param logicalMessage {@code logical}消息
     * @param part 部分
     * @param blocks 内容块
     * @param actions 交互集合
     * @param mentionUserId 提及后台用户标识
     * @param composition 组合
     * @param plainMarkdown 纯文本Markdown
     */
    public ResponsePlan {
        if (logicalMessage < 0 || part < 0)
            throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "message indexes must not be negative");
        blocks = List.copyOf(blocks);
        actions = List.copyOf(actions);
        if (blocks.isEmpty())
            throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "A platform message requires content");
    }

    /**
     * 返回符合当前条件的分片集合。
     *
     * @return 匹配到的机器人消息部分列表
     */
    public List<BotMessagePart> parts() {
        List<BotMessagePart> parts = new ArrayList<>(blocks.stream().map(block -> switch (block) {
            case Text text -> (BotMessagePart)new BotMessagePart.Text(text.content(), text.copyable());
            case Image image -> new BotMessagePart.Image(image.resource().toBotFile());
            case File file -> new BotMessagePart.File(file.resource().toBotFile());
            case Markdown markdown -> plainMarkdown
                ? new BotMessagePart.Text(markdown.plainTextContent() + markdown.message().buttons().stream()
                    .map(button -> "\n" + button.label() + "：" + button.value()).collect(Collectors.joining()))
                : new BotMessagePart.Markdown(markdown.message(), markdown.plainTextContent());
            default -> throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "Uncompiled content block");
        }).toList());
        List<Button> buttons = actions.stream().filter(action -> action.presentation() == Presentation.NATIVE)
            .map(action -> new BotMessagePart.Button(action.action().label(), action.action().value(),
                action.action() instanceof ReplyAction.Link, 0))
            .toList();
        if (!buttons.isEmpty()) {
            List<BotMessagePart.Button> rows = new ArrayList<>();
            for (int index = 0; index < buttons.size(); index++) {
                BotMessagePart.Button button = buttons.get(index);
                rows.add(new BotMessagePart.Button(button.label(), button.value(), button.link(), index / 2));
            }
            parts.add(new BotMessagePart.Keyboard(rows));
        }
        return List.copyOf(parts);
    }

    /**
     * 提供文字内容。
     *
     * @return 文字内容
     */
    public String text() {
        return String.join("\n", blocks.stream().filter(ReplyBlock.Text.class::isInstance)
            .map(ReplyBlock.Text.class::cast).map(ReplyBlock.Text::content).toList());
    }

    /**
     * 返回符合当前条件的文件集合。
     *
     * @return 匹配到的命令附件列表
     */
    public List<CommandAttachment> files() {
        return blocks.stream().filter(ReplyBlock.File.class::isInstance).map(ReplyBlock.File.class::cast)
            .map(ReplyBlock.File::resource).toList();
    }
}
