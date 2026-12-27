package com.nnm.bot.core.mq.message.notification;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.core.channel.notification.constant.NotificationConstants.ActionType;
import com.nnm.bot.core.channel.notification.constant.NotificationConstants.BlockType;
import com.nnm.bot.core.config.ReplyProperties;
import com.nnm.bot.core.messaging.constant.BotMessageConstants.CommandDisplay;
import com.nnm.bot.core.messaging.model.BotMarkdownMessage;
import com.nnm.bot.core.plugin.api.CommandAttachment;
import com.nnm.bot.core.plugin.api.PresentationPolicy;
import com.nnm.bot.core.plugin.api.ReplyAction;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.api.ReplyMessage;
import com.nnm.bot.core.plugin.constant.CommandPresentationConstants.CompositionPolicy;
import com.nnm.bot.core.plugin.constant.CommandPresentationConstants.InteractionPolicy;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;

/** 队列只承载有限的描述与资源 ID，不承载本地路径、图片字节或任意多态对象。 */
public record NotificationContent(List<Message> messages, CompositionPolicy composition,
    InteractionPolicy interaction) {
    /**
     * 初始化通知内容持有的状态与依赖。
     *
     * @param messages 消息
     * @param composition 组合
     * @param interaction 交互
     */
    public NotificationContent {
        messages = List.copyOf(messages);
        if (messages.isEmpty())
            throw new IllegalArgumentException("通知至少需要一条逻辑消息");
        Objects.requireNonNull(composition, "composition");
        Objects.requireNonNull(interaction, "interaction");
        if (interaction == InteractionPolicy.DISABLED
            && messages.stream().flatMap(message -> message.actions().stream()).anyMatch(Action::required))
            throw new IllegalArgumentException("必要动作不能关闭");
    }

    /** 按部署时生效的回复预算校验请求和队列内容。 */
    public void validate(ReplyProperties limits) {
        Objects.requireNonNull(limits, "limits");
        if (messages.size() > limits.getMaxLogicalMessages()) {
            throw new IllegalArgumentException("通知逻辑消息数量超过限制");
        }
        int blocks = messages.stream().mapToInt(message -> message.blocks().size()).sum();
        if (blocks > limits.getMaxBlocks())
            throw new IllegalArgumentException("通知内容块不能超过限制");
        int actions = messages.stream().mapToInt(message -> message.actions().size()).sum();
        if (actions > limits.getMaxActions())
            throw new IllegalArgumentException("通知动作数量超过限制");
        long characters = messages.stream().flatMap(message -> message.blocks().stream())
            .mapToLong(block -> length(block.text()) + length(block.plainText())).sum();
        if (characters > limits.getMaxTextCharacters())
            throw new IllegalArgumentException("通知文字总量超过限制");
    }

    /**
     * 返回呈现。
     *
     * @return 呈现策略
     */
    public PresentationPolicy presentation() {
        return new PresentationPolicy(interaction, List.of());
    }

    /**
     * 返回符合当前条件的资源标识集合。
     *
     * @return 匹配到的{@code UUID}列表
     */
    public List<UUID> resourceIds() {
        return messages.stream().flatMap(message -> message.blocks().stream()).map(Block::resourceId)
            .filter(Objects::nonNull).distinct().toList();
    }

    /**
     * 返回通知包含的回复数据。
     *
     * @param resources 资源集合
     * @return 匹配到的回复消息列表
     */
    public List<ReplyMessage> replies(Function<UUID, CommandAttachment> resources) {
        return messages.stream()
            .map(message -> new ReplyMessage(message.blocks().stream().map(block -> switch (block.type()) {
                case TEXT -> (ReplyBlock)new ReplyBlock.Text(block.text());
                case MARKDOWN -> new ReplyBlock.Markdown(BotMarkdownMessage.content(block.text()), block.plainText());
                case IMAGE -> new ReplyBlock.Image(resources.apply(block.resourceId()));
            }).toList(),
                message.actions().isEmpty() ? List.of()
                    : List.of(new ReplyBlock.Actions(2, message.actions().stream().map(Action::replyAction).toList())),
                message.composition() == null ? composition : message.composition()))
            .toList();
    }

    /**
     * 计算或读取长度。
     *
     * @param value 本次操作接收的值
     * @return 长度
     */
    private static int length(String value) {
        return value == null ? 0 : value.length();
    }

    public record Message(List<Block> blocks, List<Action> actions, CompositionPolicy composition) {
        /**
         * 构造消息，校验其输入约束。
         *
         * @param blocks 内容块
         * @param actions 交互集合
         * @param composition 组合
         */
        public Message {
            blocks = List.copyOf(blocks);
            actions = List.copyOf(actions);
            if (blocks.isEmpty())
                throw new IllegalArgumentException("通知至少需要一个内容块");
        }
    }

    public record Block(BlockType type, String text, UUID resourceId, String plainText) {
        /**
         * 初始化内容块持有的状态与依赖。
         *
         * @param type 类型
         * @param text 文本
         * @param resourceId 资源标识
         * @param plainText 纯文本文本
         */
        public Block {
            Objects.requireNonNull(type, "type");
            if (type == BlockType.IMAGE) {
                if (resourceId == null || text != null || plainText != null)
                    throw new IllegalArgumentException("图片仅引用上传资源 ID");
            } else {
                if (text == null || CharSequenceUtil.isBlank(text) || resourceId != null
                    || type == BlockType.TEXT && plainText != null) {
                    throw new IllegalArgumentException("无效通知文字块");
                }
                if (plainText != null && CharSequenceUtil.isBlank(plainText))
                    throw new IllegalArgumentException("Markdown 文字替代不能为空");
            }
        }
    }

    public record Action(ActionType type, String label, String value, boolean required) {
        /**
         * 初始化交互持有的状态与依赖。
         *
         * @param type 类型
         * @param label 标签
         * @param value 本次操作接收的值
         * @param required 必需的
         */
        public Action {
            Objects.requireNonNull(type, "type");
            // 共用动作边界校验，禁止平台 JSON、控制字符与非 HTTP(S) 链接。
            if (type == ActionType.LINK)
                new ReplyAction.Link(label, value, required);
            else
                new ReplyAction.Command(label, value, required ? CommandDisplay.REQUIRED : CommandDisplay.OPTIONAL);
        }

        /**
         * 返回回复交互。
         *
         * @return 回复交互
         */
        public ReplyAction replyAction() {
            return type == ActionType.LINK ? new ReplyAction.Link(label, value, required)
                : new ReplyAction.Command(label, value, required ? CommandDisplay.REQUIRED : CommandDisplay.OPTIONAL);
        }
    }
}
