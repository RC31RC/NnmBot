package com.nnm.bot.core.plugin.api;

import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandErrorCode;
import com.nnm.bot.core.plugin.constant.CommandTemplateScene;
import com.nnm.bot.core.plugin.constant.CommandTemplateScene.Common;

import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandResultStatus;

import com.nnm.bot.core.plugin.api.ReplyBlock.File;
import com.nnm.bot.core.plugin.api.ReplyBlock.Image;
import java.util.Collection;
import java.util.Map;
import java.util.List;
import java.util.Objects;
import java.util.ArrayList;

/** 单条命令逻辑消息及业务状态；最终渠道消息由对应适配器编译。 */
public record CommandResult(CommandResultStatus status, List<ReplyBlock> blocks) {
    /**
     * 初始化命令结果持有的状态与依赖。
     *
     * @param status 状态
     * @param blocks 内容块
     */
    public CommandResult {
        Objects.requireNonNull(status, "status");
        blocks = List.copyOf(blocks);
        if (blocks.isEmpty())
            throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID,
                "A command result requires message content");
        if (blocks.stream().filter(block -> block instanceof ReplyBlock.HtmlData<?> || block instanceof Image)
            .count() > 1)
            throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID,
                "A command result can contain at most one image");
        if (blocks.stream().filter(ReplyBlock.Navigation.class::isInstance).count() > 1)
            throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID,
                "A command result can contain at most one navigation block");
    }

    /**
     * 用指定文字内容构造回复内容。
     *
     * @param text 文本
     * @return 文字内容
     */
    public static CommandResult text(String text) {
        return new CommandResult(CommandResultStatus.SUCCESS, List.of(new ReplyBlock.Text(text)));
    }

    /** 组装主要数据图片；主题缺少模板时使用结构化文字。 */
    public static CommandResult html(String title, Object data) {
        return html(Common.PRIMARY, title, data);
    }

    /**
     * 用主要数据模板展示结果，在图片不可用时自动格式化为文字。
     *
     * @param data 两种呈现共用的展示数据
     * @return 主要数据的逻辑回复
     */
    public static CommandResult html(Object data) {
        return html(Common.PRIMARY, null, data);
    }

    /**
     * 组装主要数据图片和专用降级文案，文案只在图片回复不可用时使用。
     *
     * @param data 模板读取的展示数据
     * @param plainText 图片不可用时使用的文案，为空时自动格式化结构化结果
     * @return 主要数据的逻辑回复
     */
    public static CommandResult htmlWithFallback(Object data, String plainText) {
        return of(List.of(new ReplyBlock.HtmlData<>(Common.PRIMARY, data, plainText)));
    }

    /**
     * 组装指定场景的 HTML 图片内容。
     *
     * @param scene 插件选中的业务模板场景
     * @param title 图片前的可选短标题
     * @param data 模板和纯文本格式化共享的业务结果
     * @return 可独立投递的命令结果
     */
    public static CommandResult html(CommandTemplateScene scene, String title, Object data) {
        ArrayList<ReplyBlock> blocks = new ArrayList<>();
        if (title != null && !CharSequenceUtil.isBlank(title))
            blocks.add(new ReplyBlock.Text(title));
        if (hasContent(data))
            blocks.add(new ReplyBlock.HtmlData<>(scene, data));
        if (blocks.isEmpty())
            return text("没有可展示的数据");
        return new CommandResult(CommandResultStatus.SUCCESS, blocks);
    }

    /**
     * 使用给定数据构造命令结果。
     *
     * @param blocks 内容块
     * @return 包含业务状态和待回复内容的命令结果
     */
    public static CommandResult of(List<ReplyBlock> blocks) {
        return new CommandResult(CommandResultStatus.SUCCESS, blocks);
    }

    /**
     * 构造或读取命令结果使用的文件回复。
     *
     * @param text 文本
     * @param attachment 附件
     * @return 包含业务状态和待回复内容的命令结果
     */
    public static CommandResult file(String text, CommandAttachment attachment) {
        ArrayList<ReplyBlock> blocks = new ArrayList<>();
        if (text != null && !CharSequenceUtil.isBlank(text))
            blocks.add(new ReplyBlock.Text(text));
        blocks.add(new ReplyBlock.File(attachment));
        return new CommandResult(CommandResultStatus.SUCCESS, blocks);
    }

    /**
     * 返回已拒绝。
     *
     * @param text 文本
     * @return 包含业务状态和待回复内容的命令结果
     */
    public static CommandResult rejected(String text) {
        return rejected(new ReplyBlock.Text(text));
    }

    /** @return 指定内容块的业务拒绝回复。 */
    public static CommandResult rejected(ReplyBlock block) {
        return new CommandResult(CommandResultStatus.REJECTED, List.of(block));
    }

    /**
     * 检查{@code successful}是否满足条件。
     *
     * @return 检查通过时返回 true
     */
    public boolean successful() {
        return status == CommandResultStatus.SUCCESS;
    }

    /**
     * 返回符合当前条件的资源集合。
     *
     * @return 匹配到的命令附件列表
     */
    public List<CommandAttachment> resources() {
        return blocks.stream().<CommandAttachment>map(block -> switch (block) {
            case Image image -> image.resource();
            case File file -> file.resource();
            default -> null;
        }).filter(Objects::nonNull).distinct().toList();
    }

    /**
     * 返回包含指定内容块的命令结果。
     *
     * @param nextBlocks 下一个内容块
     * @return 包含业务状态和待回复内容的命令结果
     */
    public CommandResult withBlocks(List<ReplyBlock> nextBlocks) {
        return new CommandResult(status, nextBlocks);
    }

    /**
     * 判断是否存在内容。
     *
     * @param data 数据
     * @return 是否存在内容
     */
    private static boolean hasContent(Object data) {
        if (data == null)
            return false;
        if (data instanceof Map<?, ?> map)
            return !map.isEmpty();
        if (data instanceof Collection<?> items)
            return !items.isEmpty();
        if (data instanceof CharSequence text)
            return CharSequenceUtil.isNotEmpty(text);
        return true;
    }
}
