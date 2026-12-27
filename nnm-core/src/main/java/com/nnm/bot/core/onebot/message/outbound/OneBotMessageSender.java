package com.nnm.bot.core.onebot.message.outbound;

import com.nnm.bot.core.group.cache.GroupMessageEchoGuard;
import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.core.onebot.message.outbound.OneBotFileStager;
import com.nnm.bot.core.onebot.message.context.OneBotMessageSource;
import com.nnm.bot.core.onebot.message.outbound.OneBotFileStager.StagedFile;
import com.nnm.bot.core.onebot.constant.OneBotProtocolConstants.ResponseStatus;
import com.nnm.bot.core.messaging.model.BotMessagePart.File;
import com.nnm.bot.core.messaging.model.BotMessagePart.Image;
import com.nnm.bot.core.messaging.constant.BotMessageConstants.PartKind;
import com.nnm.bot.core.messaging.model.BotMessagePart.Text;
import cn.hutool.core.util.ObjUtil;

import com.mikuac.shiro.common.utils.MsgUtils;
import com.mikuac.shiro.dto.action.common.ActionData;
import com.mikuac.shiro.dto.action.common.ActionRaw;
import com.mikuac.shiro.dto.action.common.MsgId;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.core.channel.constant.BotChannelCapability;
import com.nnm.bot.core.channel.constant.BotChannelErrorCode;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.messaging.exception.BotChannelCapabilityException;
import com.nnm.bot.core.messaging.exception.BotMessageRejectedException;
import com.nnm.bot.core.messaging.model.BotFile;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.messaging.model.BotMemberMention;
import com.nnm.bot.core.messaging.model.BotMessageReceipt;
import com.nnm.bot.core.messaging.model.PreparedBotMessage;
import com.nnm.bot.core.messaging.model.BotMessageSendPermit;
import com.nnm.bot.core.messaging.sender.BotMessageSender;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.List;
import com.nnm.bot.core.messaging.model.BotMessagePart;
import com.nnm.bot.core.config.ReplyProperties;

/** OneBot 消息传输及远端确认校验；发送失败不重试，避免确认超时时重复投递。 */
@Component
public class OneBotMessageSender implements BotMessageSender {
    /** 在提交群消息时登记文本摘要，供官方渠道识别回声。 */
    @Resource
    private GroupMessageEchoGuard groupMessageEchoGuard;

    @Resource
    private OneBotFileStager oneBotFileStager;
    @Resource
    private ReplyProperties replyProperties;

    /**
     * 提供该实现适用的机器人渠道平台。
     *
     * @return 该实现适用的机器人渠道平台
     */
    @Override
    public BotPlatform platform() {
        return BotPlatform.ONEBOT;
    }

    /**
     * 判断当前实现是否支持指定能力。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @param capability 能力
     * @return 当前实现是否支持指定能力
     */
    @Override
    public boolean supports(BotMessageContext context, BotChannelCapability capability) {
        return capability == BotChannelCapability.TEXT_MESSAGE || capability == BotChannelCapability.IMAGE_MESSAGE
            || capability == BotChannelCapability.FILE_MESSAGE;
    }

    /**
     * 判断当前实现是否支持组合。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @param parts 分片集合
     * @return 当前实现是否支持组合
     */
    @Override
    public boolean supportsComposition(BotMessageContext context, List<PartKind> parts) {
        return !parts.isEmpty() && parts.stream()
            .allMatch(kind -> kind == PartKind.TEXT || kind == PartKind.IMAGE || kind == PartKind.MARKDOWN);
    }

    /**
     * 准备预处理完成的机器人消息。
     *
     * @param botMessageContext 机器人消息上下文
     * @param blocks 内容块
     * @param mentionUserId 提及后台用户标识
     * @param permit 许可
     * @return 预处理完成的机器人消息
     */
    @Override
    public PreparedBotMessage prepare(BotMessageContext botMessageContext, List<BotMessagePart> blocks,
        String mentionUserId, BotMessageSendPermit permit) {
        if (blocks.size() == 1 && blocks.getFirst() instanceof File file) {
            return prepareFile(botMessageContext, file.resource(), permit);
        }
        if (blocks.size() == 1 && blocks.getFirst() instanceof Text text && text.mentions().isEmpty()) {
            boolean hasMention = mentionUserIdIsUsable(botMessageContext, mentionUserId);
            String message =
                hasMention ? withMention(botMessageContext, text.content(), mentionUserId) : text.content();
            return prepareMessage(botMessageContext, message, !hasMention, text.content(), permit);
        }
        if (blocks.isEmpty())
            throw new IllegalArgumentException("Message blocks must not be empty");
        // 指令启用了回复时提及发送者时，正文已有的同一成员只提醒一次。
        boolean alreadyMentioned = mentionUserId != null && blocks.stream().anyMatch(block -> block instanceof Text text
            && text.mentions().stream().anyMatch(member -> mentionUserId.equals(member.qqId())));
        MsgUtils message = messageBuilder(botMessageContext, alreadyMentioned ? null : mentionUserId);
        // 同步提取会在官方渠道进入匹配的纯文本，不扫描编码后的图片或解析用户输入的 CQ 字符。
        StringBuilder plainText = new StringBuilder();
        for (BotMessagePart block : blocks) {
            switch (block) {
                case Text text -> appendText(message, botMessageContext, text, plainText);
                case Image image -> {
                    try {
                        message.img(image.resource().readAllBytes(replyProperties.getMaxImageBytes()));
                    } catch (IOException failure) {
                        throw new SystemException(BotChannelErrorCode.FILE_STAGING_FAILED, "读取待发送图片失败", failure);
                    }
                }
                case BotMessagePart.Markdown markdown -> {
                    String text = markdown.plainText();
                    if (!CharSequenceUtil.isBlank(text)) {
                        message.text(escapeText(text));
                        plainText.append(text);
                    }
                }
                default ->
                    throw new BotChannelCapabilityException(platform(), BotChannelCapability.IMAGE_MESSAGE, "非法顺序图文内容");
            }
        }
        return prepareMessage(botMessageContext, message.build(), false, plainText.toString(), permit);
    }

    /** 只有群内已解析的成员才能生成原生 at 段，普通正文仍转义 CQ 控制字符。 */
    private static void appendText(MsgUtils message, BotMessageContext context, Text text, StringBuilder plainText) {
        BotMemberMention.render(text.content(), text.mentions(), part -> {
            message.text(escapeText(part));
            plainText.append(part);
        }, member -> {
            if (!mentionUserIdIsUsable(context, member.qqId()))
                return false;
            message.at(Long.parseLong(member.qqId()));
            plainText.append(' ');
            return true;
        });
    }

    /**
     * 返回{@code escape}文本。
     *
     * @param text 文本
     * @return {@code escape}文本文本
     */
    static String escapeText(String text) {
        return text.replace("&", "&amp;").replace("[", "&#91;").replace("]", "&#93;");
    }

    /**
     * 准备消息。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @param message 消息
     * @param escape 是否由 SDK 将整段内容作为纯文本处理
     * @param plainText 官方群消息可见的正文，不含图片及原生提及
     * @param permit 许可
     * @return 预处理完成的机器人消息
     */
    private PreparedBotMessage prepareMessage(BotMessageContext context, String message, boolean escape,
        String plainText, BotMessageSendPermit permit) {
        OneBotMessageSource oneBotMessageSource = context.nativeSource(OneBotMessageSource.class);
        return new PreparedBotMessage(() -> {
            if (context.isGroupMessage())
                groupMessageEchoGuard.recordOneBotSend(context.botAccountId(), context.conversationId(), plainText);
            return receipt(oneBotMessageSource.bot().sendMsg(oneBotMessageSource.event(), message, escape));
        }, () -> {
        }, permit);
    }

    /**
     * 准备文件。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @param file 文件
     * @param permit 许可
     * @return 预处理完成的机器人消息
     */
    private PreparedBotMessage prepareFile(BotMessageContext context, BotFile file, BotMessageSendPermit permit) {
        OneBotMessageSource source = context.nativeSource(OneBotMessageSource.class);
        if (!context.isGroupMessage() && !context.isPrivateMessage()) {
            throw new BotChannelCapabilityException(platform(), BotChannelCapability.FILE_MESSAGE,
                "作用域 " + context.scope());
        }
        long targetId = Long.parseLong(context.conversationId());
        StagedFile staged;
        try {
            staged = oneBotFileStager.stage(source.bot(), file);
        } catch (IOException exception) {
            throw new SystemException(BotChannelErrorCode.FILE_STAGING_FAILED, "暂存 OneBot 文件失败: " + file.fileName(),
                exception);
        }
        // upload_*_file 是产生文件消息的动作，不能在资源准备阶段执行，也不额外发一条提及。
        return new PreparedBotMessage(() -> {
            ActionRaw actionRaw = context.isGroupMessage()
                ? source.bot().uploadGroupFile(targetId, staged.uploadReference(), file.fileName())
                : source.bot().uploadPrivateFile(targetId, staged.uploadReference(), file.fileName());
            ensureFileSuccess(actionRaw, file, staged);
            return new BotMessageReceipt(null);
        }, () -> {
            try {
                staged.close();
            } catch (IOException exception) {
                throw new SystemException(BotChannelErrorCode.FILE_CLEANUP_FAILED,
                    "清理 OneBot 临时文件失败: " + staged.cleanupPath(), exception);
            }
        }, permit);
    }

    /**
     * 返回包含指定提及的OneBot消息发送器。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @param text 文本
     * @param mentionUserId 提及后台用户标识
     * @return 包含提及文本
     */
    private static String withMention(BotMessageContext context, String text, String mentionUserId) {
        // 附加 at 后 auto_escape 必须关闭；正文单独转义，避免用户文本被解释为 CQ 指令。
        String escaped = text.replace("&", "&amp;").replace("[", "&#91;").replace("]", "&#93;");
        return messageBuilder(context, mentionUserId).text(escaped).build();
    }

    /**
     * 返回消息构建器。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @param mentionUserId 提及后台用户标识
     * @return {@code MsgUtils}
     */
    private static MsgUtils messageBuilder(BotMessageContext context, String mentionUserId) {
        MsgUtils builder = MsgUtils.builder();
        if (mentionUserIdIsUsable(context, mentionUserId)) {
            builder.at(Long.parseLong(mentionUserId));
        }
        return builder;
    }

    /**
     * 检查提及后台用户标识{@code IsUsable}是否满足条件。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @param mentionUserId 提及后台用户标识
     * @return 检查通过时返回 true
     */
    private static boolean mentionUserIdIsUsable(BotMessageContext context, String mentionUserId) {
        if (!context.isGroupMessage() || mentionUserId == null || CharSequenceUtil.isBlank(mentionUserId)) {
            return false;
        }
        try {
            Long.parseLong(mentionUserId);
            return true;
        } catch (NumberFormatException exception) {
            return false;
        }
    }

    /**
     * 返回回执。
     *
     * @param actionData 交互数据
     * @return 机器人消息回执
     */
    static BotMessageReceipt receipt(ActionData<MsgId> actionData) {
        if (actionData != null && ResponseStatus.fromCode(actionData.getStatus()).isFailure()) {
            // SDK 超时也合成 failed，缺少足以确认平台未接受的回执。
            throw new SystemException(BotChannelErrorCode.MESSAGE_SEND_FAILED, "OneBot 消息结果无法确认: " + actionData);
        }
        if (ObjUtil.isNull(actionData) || !ResponseStatus.fromCode(actionData.getStatus()).isSuccess()
            || (ObjUtil.isNotNull(actionData.getRetCode()) && actionData.getRetCode() != 0)) {
            throw new SystemException(BotChannelErrorCode.MESSAGE_SEND_FAILED, "OneBot 消息发送失败: " + actionData);
        }
        if (actionData.getData() == null || actionData.getData().getMessageId() == null) {
            throw new SystemException(BotChannelErrorCode.UPSTREAM_RESPONSE_INVALID, "OneBot 消息创建回执缺少 message_id");
        }
        return new BotMessageReceipt(actionData.getData().getMessageId().toString());
    }

    /**
     * 确认文件成功。
     *
     * @param result 当前操作使用的交互原始
     * @param file 文件
     * @param stagedFile 暂存文件
     */
    private static void ensureFileSuccess(ActionRaw result, BotFile file, StagedFile stagedFile) {
        if (result != null && ResponseStatus.fromCode(result.getStatus()).isFailure()) {
            throw new SystemException(BotChannelErrorCode.MESSAGE_SEND_FAILED, "OneBot 文件结果无法确认: " + result);
        }
        if (ObjUtil.isNull(result) || !ResponseStatus.fromCode(result.getStatus()).isSuccess()
            || (ObjUtil.isNotNull(result.getRetCode()) && result.getRetCode() != 0)) {
            throw new SystemException(BotChannelErrorCode.MESSAGE_SEND_FAILED,
                "OneBot 文件发送失败: result=" + result + ", file=" + file.fileName() + ", size=" + stagedFile.fileSize()
                    + ", transferMode=" + stagedFile.transferMode() + ", uploadReference="
                    + stagedFile.uploadReference());
        }
    }
}
