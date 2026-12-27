package com.nnm.bot.core.messaging.model;

import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandExecutionSource;
import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.core.channel.constant.BotChannelErrorCode;
import com.nnm.bot.core.messaging.constant.BotMessageScope;
import com.nnm.bot.core.messaging.constant.BotMessageConstants.SenderGroupRole;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.plugin.execution.CommandExecutionContext;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.util.Assert;

/**
 * 与平台无关的消息上下文，供插件处理消息时使用。
 *
 * <p>
 * 上下文同时携带规范化消息和原始消息，插件只依赖平台无关字段； {@code nativeSource} 仅在确实需要读取渠道扩展信息时使用。
 * </p>
 */
public final class BotMessageContext {

    /** 当次执行入口，平台和群身份不随授权方式改变。 */
    private final CommandExecutionSource executionSource;
    /** 消息来源平台。 */
    private final BotPlatform platform;
    /** 消息所在作用域类型。 */
    private final BotMessageScope scope;
    /** 当前处理消息的机器人账号。 */
    private final String botAccountId;
    /** 发起消息的平台侧用户标识。 */
    private final String senderId;
    /** 会话或群组标识。 */
    private final String conversationId;
    /** 平台侧消息标识。 */
    private final String messageId;
    /** 平台原始消息内容。 */
    private final String rawMessage;
    /** 去除命令前缀后供插件使用的消息内容。 */
    private final String message;
    /** 平台原生消息对象。 */
    private final Object nativeSource;
    /** 入站消息中的图片和文件引用。 */
    private final List<BotIncomingAttachment> attachments;
    /** 当前事件中的一层显式引用；没有引用时为空。 */
    private final BotMessageReference reference;
    /** QQ 当前消息自身的引用索引，与平台 messageId 分别保存。 */
    private final String referenceIndex;
    /** 本次接收事件的稳定调用 ID，用于同一调用内重试幂等。 */
    private final String invocationId;
    /** 当前派发尝试的 ID，可在重派时更新而不改变调用身份。 */
    private final String dispatchId;
    /** 接收时间，Unix epoch 毫秒。 */
    private final long receivedAt;
    /** 核心命令执行阶段附加的已解析上下文。 */
    private final CommandExecutionContext execution;
    private final SenderGroupRole senderGroupRole;
    /** 群名片优先的发送者显示名，不参与身份解析和权限判断。 */
    private final String senderDisplayName;
    /** 本条消息显式提及的群成员，不含机器人自身。 */
    private final List<String> mentionedMemberIds;

    /**
     * 初始化机器人消息上下文持有的状态与依赖。
     *
     * @param platform 平台
     * @param scope 作用域
     * @param botAccountId 机器人账号标识
     * @param senderId 发送者标识
     * @param conversationId 会话标识
     * @param messageId 消息标识
     * @param rawMessage 原始消息
     * @param message 消息
     * @param nativeSource {@code native}来源
     * @param attachments 附件
     */
    private BotMessageContext(BotPlatform platform, BotMessageScope scope, String botAccountId, String senderId,
        String conversationId, String messageId, String rawMessage, String message, Object nativeSource,
        List<BotIncomingAttachment> attachments) {
        this(platform, scope, botAccountId, senderId, conversationId, messageId, rawMessage, message, nativeSource,
            attachments, UUID.randomUUID().toString(), null, System.currentTimeMillis(), null, null, null, null, null,
            List.of(), CommandExecutionSource.BOT_MESSAGE);
    }

    /**
     * 初始化机器人消息上下文持有的状态与依赖。
     *
     * @param platform 平台
     * @param scope 作用域
     * @param botAccountId 机器人账号标识
     * @param senderId 发送者标识
     * @param conversationId 会话标识
     * @param messageId 消息标识
     * @param rawMessage 原始消息
     * @param message 消息
     * @param nativeSource {@code native}来源
     * @param attachments 附件
     * @param invocationId {@code invocation}标识
     * @param dispatchId 分发标识
     * @param receivedAt 接收时间时间
     * @param execution 执行
     * @param reference 引用
     * @param referenceIndex 引用索引
     * @param senderGroupRole 发送器群内角色
     * @param senderDisplayName 群内显示名，可空
     * @param mentionedMemberIds 群内提及的成员身份
     * @param executionSource 由内部入口确定的执行来源
     */
    private BotMessageContext(BotPlatform platform, BotMessageScope scope, String botAccountId, String senderId,
        String conversationId, String messageId, String rawMessage, String message, Object nativeSource,
        List<BotIncomingAttachment> attachments, String invocationId, String dispatchId, long receivedAt,
        CommandExecutionContext execution, BotMessageReference reference, String referenceIndex,
        SenderGroupRole senderGroupRole, String senderDisplayName, List<String> mentionedMemberIds,
        CommandExecutionSource executionSource) {
        this.executionSource = executionSource;
        this.platform = platform;
        this.scope = scope;
        this.botAccountId = botAccountId;
        this.senderId = senderId;
        this.conversationId = conversationId;
        this.messageId = messageId;
        this.rawMessage = rawMessage;
        this.message = message;
        this.nativeSource = nativeSource;
        this.attachments = attachments == null ? List.of() : List.copyOf(attachments);
        this.invocationId = invocationId;
        this.dispatchId = dispatchId;
        this.receivedAt = receivedAt;
        this.execution = execution;
        this.reference = reference;
        this.referenceIndex = referenceIndex;
        this.senderGroupRole = senderGroupRole;
        this.senderDisplayName = senderDisplayName;
        this.mentionedMemberIds = List.copyOf(mentionedMemberIds);
    }

    /**
     * 创建不带附件的跨平台消息上下文。
     *
     * @param platform 来源平台
     * @param scope 消息作用域
     * @param botAccountId 接收消息的机器人账号
     * @param senderId 发送者平台标识
     * @param conversationId 会话或群组标识
     * @param messageId 平台消息标识
     * @param rawMessage 平台原文
     * @param message 供插件处理的规范化内容
     * @param nativeSource 平台原生消息对象
     * @return 不可变消息上下文
     */
    public static BotMessageContext of(BotPlatform platform, BotMessageScope scope, String botAccountId,
        String senderId, String conversationId, String messageId, String rawMessage, String message,
        Object nativeSource) {
        return of(platform, scope, botAccountId, senderId, conversationId, messageId, rawMessage, message, nativeSource,
            List.of());
    }

    /**
     * 创建包含附件的跨平台消息上下文，并校验必需身份字段。
     *
     * @param platform 来源平台
     * @param scope 消息作用域
     * @param botAccountId 接收消息的机器人账号
     * @param senderId 发送者平台标识
     * @param conversationId 会话或群组标识
     * @param messageId 平台消息标识
     * @param rawMessage 平台原文
     * @param message 供插件处理的规范化内容
     * @param nativeSource 平台原生消息对象
     * @param attachments 入站附件引用
     * @return 不可变消息上下文
     * @throws IllegalArgumentException 必需身份字段为空
     */
    public static BotMessageContext of(BotPlatform platform, BotMessageScope scope, String botAccountId,
        String senderId, String conversationId, String messageId, String rawMessage, String message,
        Object nativeSource, List<BotIncomingAttachment> attachments) {
        Assert.notNull(platform, "platform must not be null");
        Assert.notNull(scope, "scope must not be null");
        Assert.hasText(botAccountId, "botAccountId must not be blank");
        Assert.hasText(senderId, "senderId must not be blank");
        Assert.hasText(conversationId, "conversationId must not be blank");
        return new BotMessageContext(platform, scope, botAccountId, senderId, conversationId, messageId,
            Objects.requireNonNullElse(rawMessage, ""), normalizeMessage(message), nativeSource, attachments);
    }

    /** 创建受托子命令。独立回执，不继承原消息内容、附件、渠道回调或过期的执行视图。 */
    public BotMessageContext forMcpCommand(String eventId, String commandCode) {
        return new BotMessageContext(platform, scope, botAccountId, senderId, conversationId, eventId, commandCode,
            commandCode, null, List.of(), UUID.randomUUID().toString(), null, System.currentTimeMillis(), null, null,
            null, senderGroupRole, null, List.of(), CommandExecutionSource.MCP);
    }

    /** 区分分派来源，不根据文本、消息编号或参数格式猜测。 */
    public boolean isMcpCommand() {
        return executionSource == CommandExecutionSource.MCP;
    }

    /**
     * 规范化消息。
     *
     * @param message 消息
     * @return 规范化消息文本
     */
    private static String normalizeMessage(String message) {
        return CharSequenceUtil.trim(Objects.requireNonNullElse(message, ""));
    }

    /**
     * 复制上下文并更新本次派发标识，不改变原始调用 ID。
     *
     * @param id 派发标识
     * @return 新上下文
     */
    public BotMessageContext withDispatchId(String id) {
        return new BotMessageContext(platform, scope, botAccountId, senderId, conversationId, messageId, rawMessage,
            message, nativeSource, attachments, invocationId, id, receivedAt, execution, reference, referenceIndex,
            senderGroupRole, senderDisplayName, mentionedMemberIds, executionSource);
    }

    /**
     * 复制上下文并覆盖接收时间。
     *
     * @param timestamp Unix epoch 毫秒
     * @return 新上下文
     */
    public BotMessageContext withReceivedAt(long timestamp) {
        Assert.isTrue(timestamp > 0, "receivedAt must be positive");
        return new BotMessageContext(platform, scope, botAccountId, senderId, conversationId, messageId, rawMessage,
            message, nativeSource, attachments, invocationId, dispatchId, timestamp, execution, reference,
            referenceIndex, senderGroupRole, senderDisplayName, mentionedMemberIds, executionSource);
    }

    /**
     * 复制上下文并附加命令执行元数据。
     *
     * @param commandExecutionContext 已解析的执行上下文
     * @return 新上下文
     */
    public BotMessageContext withExecution(CommandExecutionContext commandExecutionContext) {
        return new BotMessageContext(platform, scope, botAccountId, senderId, conversationId, messageId, rawMessage,
            message, nativeSource, attachments, invocationId, dispatchId, receivedAt, commandExecutionContext,
            reference, referenceIndex, senderGroupRole, senderDisplayName, mentionedMemberIds, executionSource);
    }

    /** 复制平台引用元数据，不发起网络读取。 */
    public BotMessageContext withReference(BotMessageReference botMessageReference, String index) {
        return new BotMessageContext(platform, scope, botAccountId, senderId, conversationId, messageId, rawMessage,
            message, nativeSource, attachments, invocationId, dispatchId, receivedAt, execution, botMessageReference,
            index, senderGroupRole, senderDisplayName, mentionedMemberIds, executionSource);
    }

    /** 适配器附加本条消息的目标，不改变通用命令的匹配文本。 */
    public BotMessageContext withMentionedMemberIds(List<String> identities) {
        if (identities.isEmpty() && mentionedMemberIds.isEmpty())
            return this;
        return new BotMessageContext(platform, scope, botAccountId, senderId, conversationId, messageId, rawMessage,
            message, nativeSource, attachments, invocationId, dispatchId, receivedAt, execution, reference,
            referenceIndex, senderGroupRole, senderDisplayName, identities, executionSource);
    }

    /** 保留多目标信息，调用方可拒绝歧义操作。 */
    public List<String> mentionedMemberIds() {
        return mentionedMemberIds;
    }

    /** 返回显式引用；普通消息为空。 */
    public BotMessageReference reference() {
        return reference;
    }

    /** 返回当前消息自身的渠道引用索引，未提供时为空。 */
    public String referenceIndex() {
        return referenceIndex;
    }

    /**
     * 将渠道在群消息事件中报告的角色和显示名附加到上下文。
     *
     * @param role 发送者角色，渠道未提供时为空
     * @param displayName 群名片或昵称，缺失时为空
     * @return 新的消息上下文
     */
    public BotMessageContext withGroupSender(SenderGroupRole role, String displayName) {
        return new BotMessageContext(platform, scope, botAccountId, senderId, conversationId, messageId, rawMessage,
            message, nativeSource, attachments, invocationId, dispatchId, receivedAt, execution, reference,
            referenceIndex, role, displayName, mentionedMemberIds, executionSource);
    }

    /** @return 群内发送者展示名称，不提供时为空 */
    public String senderDisplayName() {
        return senderDisplayName;
    }

    /** @return 发送者在这条群消息中的角色，渠道未提供时为空 */
    public SenderGroupRole senderGroupRole() {
        return senderGroupRole;
    }

    /**
     * 返回执行。
     *
     * @return 命令执行上下文
     */
    public CommandExecutionContext execution() {
        return execution;
    }

    /** 本次进入系统的调用身份；无平台消息 ID 时只能保证同一次调用内的重试幂等。 */
    public String invocationId() {
        return invocationId;
    }

    /** @return 从接收事件的调用 ID 提取的短追踪号，仅用于日志关联。 */
    public String traceId() {
        return invocationId.substring(0, 18).replace("-", "");
    }

    /**
     * 派发标识。
     *
     * @return 对应的分发标识
     */
    public String dispatchId() {
        return dispatchId;
    }

    /**
     * 计算或读取接收时间时间。
     *
     * @return 接收时间时间
     */
    public long receivedAt() {
        return receivedAt;
    }

    /**
     * 提供该实现适用的机器人渠道平台。
     *
     * @return 该实现适用的机器人渠道平台
     */
    public BotPlatform platform() {
        return platform;
    }

    /**
     * 提供消息或资源的作用域。
     *
     * @return 消息或资源的作用域
     */
    public BotMessageScope scope() {
        return scope;
    }

    /**
     * 返回机器人账号标识。
     *
     * @return 对应的机器人账号标识
     */
    public String botAccountId() {
        return botAccountId;
    }

    /**
     * 返回发送者标识。
     *
     * @return 对应的发送者标识
     */
    public String senderId() {
        return senderId;
    }

    /**
     * 返回会话标识。
     *
     * @return 对应的会话标识
     */
    public String conversationId() {
        return conversationId;
    }

    /**
     * 返回消息标识。
     *
     * @return 对应的消息标识
     */
    public String messageId() {
        return messageId;
    }

    /**
     * 返回原始消息。
     *
     * @return 原始消息文本
     */
    public String rawMessage() {
        return rawMessage;
    }

    /**
     * 返回消息。
     *
     * @return 消息文本
     */
    public String message() {
        return message;
    }

    /**
     * 返回符合当前条件的附件集合。
     *
     * @return 匹配到的机器人入站附件列表
     */
    public List<BotIncomingAttachment> attachments() {
        return attachments;
    }

    /** @return 原生客户端独有的交互事件。 */
    public boolean channelOnly() {
        return nativeSource instanceof BotInboundSource source && source.channelOnly();
    }

    /**
     * 判断群消息是否成立。
     *
     * @return 群消息是否成立
     */
    public boolean isGroupMessage() {
        return scope == BotMessageScope.GROUP;
    }

    /**
     * 判断私聊消息是否成立。
     *
     * @return 私聊消息是否成立
     */
    public boolean isPrivateMessage() {
        return scope == BotMessageScope.PRIVATE;
    }

    /**
     * 判断频道消息是否成立。
     *
     * @return 频道消息是否成立
     */
    public boolean isChannelMessage() {
        return scope == BotMessageScope.CHANNEL;
    }

    /**
     * 按预期协议类型读取平台原生事件对象。
     *
     * @param type 适配器事件类型
     * @param <T> 平台事件类型
     * @return 原生事件实例
     * @throws BusinessException 原生对象与请求类型不匹配
     */
    public <T> T nativeSource(Class<T> type) {
        Assert.notNull(type, "type must not be null");
        if (!type.isInstance(nativeSource)) {
            throw new BusinessException(BotChannelErrorCode.MESSAGE_SOURCE_INVALID);
        }
        return type.cast(nativeSource);
    }
}
