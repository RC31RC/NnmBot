package com.nnm.bot.core.qqofficial.api;

import com.nnm.bot.core.messaging.constant.BotMessageConstants;
import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.core.channel.constant.BotChannelCapability;
import com.nnm.bot.core.channel.constant.BotChannelErrorCode;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.messaging.exception.BotChannelCapabilityException;
import com.nnm.bot.core.messaging.exception.BotMessageNotSentException;
import com.nnm.bot.core.messaging.exception.BotMessageQuotaExceededException;
import com.nnm.bot.core.messaging.model.BotFile;
import com.nnm.bot.core.messaging.model.BotMarkdownMessage;
import com.nnm.bot.core.messaging.model.BotMessagePart.Button;
import com.nnm.bot.core.messaging.model.BotMessagePart.File;
import com.nnm.bot.core.messaging.model.BotMessagePart.Image;
import com.nnm.bot.core.messaging.model.BotMessagePart.Keyboard;
import com.nnm.bot.core.messaging.model.BotMessagePart.Markdown;
import com.nnm.bot.core.messaging.model.BotMessagePart.Text;
import com.nnm.bot.core.messaging.model.BotMessagePart;
import com.nnm.bot.core.messaging.model.BotMessageReceipt;
import com.nnm.bot.core.messaging.model.BotMessageSendPermit;
import com.nnm.bot.core.messaging.model.PreparedBotMessage;
import com.nnm.bot.core.messaging.render.ButtonLayout;
import com.nnm.bot.core.metrics.BotMetrics;
import com.nnm.bot.core.messaging.exception.BotMessageDiagnostics;
import com.nnm.bot.core.qqofficial.message.context.QqOfficialCommandInteraction;
import com.nnm.bot.core.qqofficial.message.context.QqOfficialMessageSource;
import com.nnm.bot.qqsdk.api.QqOfficialEndpointClient;
import com.nnm.bot.qqsdk.api.QqOfficialException;
import com.nnm.bot.qqsdk.api.QqOfficialHttpClient;
import com.nnm.bot.qqsdk.api.QqOfficialHttpException;
import com.nnm.bot.qqsdk.api.QqOfficialTokenClient;
import com.nnm.bot.qqsdk.api.QqOfficialTransport;
import com.nnm.bot.qqsdk.api.dto.QqOfficialApiRequestDTO;
import com.nnm.bot.qqsdk.api.dto.QqOfficialApiResponseDTO.MessageDTO;
import com.nnm.bot.qqsdk.api.dto.QqOfficialApiResponseDTO;
import com.nnm.bot.qqsdk.api.dto.QqOfficialInteractionDTO.InteractionAckDTO;
import com.nnm.bot.qqsdk.config.QqOfficialConnection;
import com.nnm.bot.qqsdk.constant.QqOfficialApiEndpoint;
import com.nnm.bot.qqsdk.constant.QqOfficialChatType;
import com.nnm.bot.qqsdk.constant.QqOfficialErrorCode;
import com.nnm.bot.qqsdk.gateway.dto.QqOfficialGatewayEventDTO;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;

/** 执行 QQ 官方 API 请求并管理消息素材协议与回执。 */
@Slf4j
public class QqOfficialApiClient {

    /** QQ 群消息创建接口明确区分主动频控与被动窗口耗尽。 */
    private static final int GROUP_PUSH_QUOTA_EXCEEDED = 40034100;
    private static final int GROUP_REPLY_WINDOW_EXHAUSTED = 40034128;
    private static final int HTTP_TOO_MANY_REQUESTS = 429;
    private static final int MEDIA_FETCH_REJECTED = 304082;
    private static final int MEDIA_CONVERSION_REJECTED = 304083;
    private static final Pattern MARKDOWN_TEXT_SYNTAX = Pattern.compile("[\\\\`*_{}\\[\\]()<>#!|&$~]");
    // 可复制正文保留普通括号、感叹号及单词内部下划线。方括号和反斜杠仍转义，避免形成链接或公式。
    private static final Pattern COPYABLE_MARKDOWN_SYNTAX =
        Pattern.compile("[\\\\`*{}\\[\\]<>#|&$~]|(?<![\\p{L}\\p{N}])_|_(?![\\p{L}\\p{N}])");

    /** 负责令牌和网关地址查询。 */
    private final QqOfficialHttpClient qqOfficialHttpClient;
    /** 负责按官方端点目录编码路径和参数。 */
    private final QqOfficialEndpointClient qqOfficialEndpointClient;
    /** 按当前会话上传素材，临时 Markdown 图片由消息回执决定清理时机。 */
    private final QqMediaTransfer media;
    /** 只使用固定阶段名称，避免用户标识成为监控标签。 */
    private final MeterRegistry meterRegistry;
    /** 被动回复消息类型使用的递增序号。 */
    private final AtomicInteger messageSequence = new AtomicInteger(1);
    /** 校验当前连接是否仍拥有发送租约。 */
    private final BooleanSupplier ownership;

    /**
     * 创建单个 QQ 连接的 API 客户端，分片工作线程和素材缓存由应用提供。
     *
     * @param qqOfficialTransport QQ 官方 JSON 和素材传输器
     * @param qqOfficialTokenClient 当前账号的令牌维护器
     * @param connection 当前账号的 API 配置
     * @param ownership 可由分片线程调用的连接所有权校验
     * @param mediaCache JVM 级素材引用缓存
     * @param partExecutor 有界分片执行器
     * @param partWorkers JVM 级分片并发上限
     * @param meterRegistry 本机指标，未启用时为空
     */
    public QqOfficialApiClient(QqOfficialTransport qqOfficialTransport, QqOfficialTokenClient qqOfficialTokenClient,
        QqOfficialConnection connection, BooleanSupplier ownership, QqOfficialMediaCache mediaCache,
        Executor partExecutor, int partWorkers, MeterRegistry meterRegistry) {
        this.qqOfficialHttpClient = new QqOfficialHttpClient(qqOfficialTransport, qqOfficialTokenClient, connection);
        this.qqOfficialEndpointClient = new QqOfficialEndpointClient(qqOfficialHttpClient);
        this.meterRegistry = meterRegistry;
        this.media = new QqMediaTransfer(qqOfficialTransport, qqOfficialEndpointClient, connection, ownership,
            mediaCache, partExecutor, partWorkers, meterRegistry);
        this.ownership = ownership;
    }

    /**
     * 读取当前实例的 Gateway 地址。
     *
     * @return 已配置或由官方接口返回的 Gateway 地址
     * @throws QqOfficialBusinessException 连接租约失效或官方响应缺少地址时抛出
     */
    public String gatewayUrl() {
        requireOwnership();
        String url = qqOfficialHttpClient.gatewayUrl();
        if (CharSequenceUtil.isBlank(url)) {
            throw new QqOfficialBusinessException(QqOfficialErrorCode.GATEWAY_URL_MISSING);
        }
        return url;
    }

    /**
     * 将平台无关消息块编译为一条 QQ 官方消息，并在需要时准备临时素材。
     *
     * @param qqOfficialMessageSource 当前 QQ 会话来源
     * @param blocks 平台无关消息块
     * @param permit 当前回复发送许可
     * @return 可延迟发送并负责清理素材的消息
     * @throws BotChannelCapabilityException 会话不支持当前消息组合时
     * @throws QqOfficialBusinessException 素材或消息准备失败且无法降级时
     * @throws QqOfficialHttpException QQ 拒绝准备请求且无法降级时
     */
    public PreparedBotMessage prepare(QqOfficialMessageSource qqOfficialMessageSource, List<BotMessagePart> blocks,
        BotMessageSendPermit permit) {
        return prepare(qqOfficialMessageSource, blocks, permit, true);
    }

    /**
     * 准备图文消息，主动提醒需要保留 Markdown 中的群成员提及。
     *
     * @param qqOfficialMessageSource 目标会话
     * @param blocks 消息内容
     * @param permit 发送许可
     * @param allowPlainImageFallback Markdown 图片准备失败时是否可以降级为普通图片
     * @return 尚未发送的消息
     */
    public PreparedBotMessage prepare(QqOfficialMessageSource qqOfficialMessageSource, List<BotMessagePart> blocks,
        BotMessageSendPermit permit, boolean allowPlainImageFallback) {
        List<Button> keyboard = keyboard(blocks);
        boolean copyable = blocks.stream().anyMatch(part -> part instanceof Text text && text.copyable());
        Keyboard nativeKeyboard = keyboard.isEmpty() ? null : new Keyboard(keyboard);
        List<Image> images = blocks.stream().filter(Image.class::isInstance).map(Image.class::cast).toList();
        if (!images.isEmpty()) {
            if (images.size() != 1 || blocks.stream().anyMatch(File.class::isInstance))
                throw new BotChannelCapabilityException(BotPlatform.QQ_OFFICIAL, BotChannelCapability.IMAGE_MESSAGE,
                    "一条消息仅能包含一张图片且不能同时包含文件");
            // 部分 QQ 客户端会接收富媒体却不显示附带的键盘。只要有按钮，图片和可复制正文也走同一条 Markdown。
            boolean inlineMarkdown = nativeKeyboard != null || (!copyable && blocks.stream()
                .anyMatch(block -> block instanceof Markdown markdown && markdown.message().content() != null));
            if (inlineMarkdown && qqOfficialMessageSource.supportsMedia()) {
                try {
                    return prepareMarkdownImage(qqOfficialMessageSource, blocks, images.getFirst().resource(), permit,
                        keyboard);
                } catch (QqOfficialHttpException | QqOfficialBusinessException unavailable) {
                    if (!allowPlainImageFallback)
                        throw unavailable;
                    // 此时尚未创建消息，可以继续尝试普通富媒体。
                    log.warn("QQ Markdown 图片素材不可用，尝试普通富媒体 原因={}", BotMessageDiagnostics.reason(unavailable));
                }
            }
            // 仅在提交前降级。保留原图、正文和键盘字段，不为补按钮追加第二条消息。
            Text caption = new Text(plainContent(blocks), copyable, List.of());
            return prepareMedia(qqOfficialMessageSource, caption, images.getFirst().resource(), 1,
                BotChannelCapability.IMAGE_MESSAGE, nativeKeyboard, permit);
        }
        if (copyable && nativeKeyboard == null && blocks.stream().noneMatch(File.class::isInstance))
            return prepareText(qqOfficialMessageSource, plainContent(blocks), permit);
        if (nativeKeyboard != null || blocks.size() > 1 && blocks.stream().anyMatch(Markdown.class::isInstance)) {
            return prepareMarkdownComposition(qqOfficialMessageSource, blocks, permit, keyboard);
        }
        if (blocks.size() == 1) {
            return switch (blocks.getFirst()) {
                case Keyboard ignored ->
                    throw new QqOfficialBusinessException(QqOfficialErrorCode.BUTTON_MARKDOWN_REQUIRED);
                case Text text -> prepareText(qqOfficialMessageSource, text.content(), permit);
                case Markdown markdown ->
                    prepareMarkdown(qqOfficialMessageSource, markdown.message(), permit, nativeKeyboard);
                case Image ignored -> throw new IllegalStateException("图片消息应已在素材分支处理");
                case File file -> prepareMedia(qqOfficialMessageSource, null, file.resource(), 4,
                    BotChannelCapability.FILE_MESSAGE, null, permit);
            };
        }
        if (blocks.size() == 2 && blocks.getFirst() instanceof Text text) {
            if (blocks.getLast() instanceof File file) {
                return prepareMedia(qqOfficialMessageSource, text, file.resource(), 4,
                    BotChannelCapability.FILE_MESSAGE, null, permit);
            }
        }
        throw new BotChannelCapabilityException(BotPlatform.QQ_OFFICIAL, BotChannelCapability.IMAGE_MESSAGE,
            "QQ 不支持本次消息的内容组合");
    }

    /** 仅提取正文，保持密语中的标点和空格原样，按钮统一由键盘输出。 */
    private String plainContent(List<BotMessagePart> blocks) {
        return String.join("\n", blocks.stream().map(block -> switch (block) {
            case Text value -> value.content();
            case Markdown value -> value.plainText();
            default -> null;
        }).filter(CharSequenceUtil::isNotBlank).toList());
    }

    /** 通过平台素材引用把渲染图、Markdown 正文和按钮编译成一条 Markdown 消息。 */
    private PreparedBotMessage prepareMarkdownImage(QqOfficialMessageSource source, List<BotMessagePart> blocks,
        BotFile image, BotMessageSendPermit permit, List<Button> buttons) {
        Keyboard keyboard = buttons.isEmpty() ? null : new Keyboard(buttons);
        QqMediaTransfer.MarkdownImage uploaded = media.uploadMarkdownImage(image);
        try {
            List<String> content = new ArrayList<>();
            for (BotMessagePart block : blocks) {
                switch (block) {
                    case Image ignored -> content.add("![" + uploaded.label() + "](" + uploaded.url() + ")");
                    case Text value -> content.add(markdownText(value));
                    case Markdown value -> {
                        if (value.message().content() == null)
                            throw new QqOfficialBusinessException(QqOfficialErrorCode.IMAGE_TEMPLATE_UNSUPPORTED);
                        content.add(value.message().content());
                    }
                    case Keyboard ignored -> {
                    }
                    default -> throw new BotChannelCapabilityException(BotPlatform.QQ_OFFICIAL,
                        BotChannelCapability.FILE_MESSAGE, "QQ 图片 Markdown 不能同时包含文件");
                }
            }
            QqOfficialApiRequestDTO.MessageDTO body = message(source, permit, 2, null,
                new QqOfficialApiRequestDTO.MarkdownDTO(String.join("\n\n", content), null, null, true, null), null,
                keyboard);
            AtomicBoolean acceptanceUnknown = new AtomicBoolean(false);
            return prepareCreate(source, body, permit, () -> {
                if (acceptanceUnknown.get()) {
                    // 创建结果未知时保留素材，避免使可能已接受的消息引用失效。
                    log.warn("QQ 消息创建结果未知，暂不清理 Markdown 图片素材 imageId={}", uploaded.imageId());
                } else {
                    // QQ 已受理的消息使用平台转存副本，可以回收本次临时引用。
                    media.deleteMarkdownImage(uploaded.imageId());
                }
            }, acceptanceUnknown);
        } catch (RuntimeException | Error failure) {
            try {
                media.deleteMarkdownImage(uploaded.imageId());
            } catch (RuntimeException cleanup) {
                failure.addSuppressed(cleanup);
            }
            throw failure;
        }
    }

    /**
     * 准备文本。
     *
     * @param source 业务输入中的QQ 官方消息来源
     * @param text 文本
     * @param permit 许可
     * @return 预处理完成的机器人消息
     */
    private PreparedBotMessage prepareText(QqOfficialMessageSource source, String text, BotMessageSendPermit permit) {
        return prepareCreate(source,
            message(source, permit, source.requiresMessageType() ? 0 : null, text, null, null, null), permit);
    }

    /**
     * 准备媒体。
     *
     * @param source 业务输入中的QQ 官方消息来源
     * @param caption 随附正文及可复制标记，纯文件时为空
     * @param file 文件
     * @param fileType 文件类型
     * @param capability 能力
     * @param keyboard 随富媒体发送的独立键盘，可为空
     * @param permit 许可
     * @return 预处理完成的机器人消息
     */
    private PreparedBotMessage prepareMedia(QqOfficialMessageSource source, Text caption, BotFile file, int fileType,
        BotChannelCapability capability, Keyboard keyboard, BotMessageSendPermit permit) {
        if (!source.supportsMedia()) {
            throw new BotChannelCapabilityException(BotPlatform.QQ_OFFICIAL, capability, "当前会话类型 " + source.chatType());
        }
        String text = caption == null ? null : caption.content();
        String fileInfo;
        try {
            fileInfo = media.uploadMedia(source, file, fileType);
        } catch (QqOfficialBusinessException | QqOfficialHttpException failure) {
            if (capability != BotChannelCapability.IMAGE_MESSAGE || CharSequenceUtil.isBlank(text)
                || Thread.currentThread().isInterrupted() || !ownership.getAsBoolean())
                throw failure;
            // 素材上传失败发生在消息提交之前，可以沿用原发送许可回传已有正文。
            log.warn("QQ 图片素材不可用，改发单条文字回复 原因={}", BotMessageDiagnostics.reason(failure));
            if (keyboard != null)
                return prepareMarkdown(source, BotMarkdownMessage.content(markdownText(caption)), permit, keyboard);
            return prepareText(source, text, permit);
        }
        // 纯媒体只发送素材引用，空格也会被 QQ 客户端排成一行正文。
        return prepareCreate(source, message(source, permit, 7, CharSequenceUtil.blankToDefault(text, null), null,
            new QqOfficialApiRequestDTO.MediaDTO(fileInfo), keyboard), permit);
    }

    /** 合并适合平台 Markdown 的文字和交互元素。 */
    private PreparedBotMessage prepareMarkdownComposition(QqOfficialMessageSource source, List<BotMessagePart> parts,
        BotMessageSendPermit permit, List<Button> buttons) {
        List<BotMessagePart> content =
            parts.stream().filter(part -> !(part instanceof BotMessagePart.Keyboard)).toList();
        if (content.size() == 1 && content.getFirst() instanceof Markdown markdown) {
            return prepareMarkdown(source, markdown.message(), permit,
                buttons.isEmpty() ? null : new Keyboard(buttons));
        }
        List<String> text = new ArrayList<>();
        for (BotMessagePart part : content) {
            if (part instanceof Text plain)
                text.add(markdownText(plain));
            else if (part instanceof Markdown markdown && markdown.message().content() != null) {
                text.add(markdown.message().content());
            } else
                throw new QqOfficialBusinessException(QqOfficialErrorCode.MARKDOWN_COMBINATION_UNSUPPORTED);
        }
        if (text.isEmpty())
            throw new QqOfficialBusinessException(QqOfficialErrorCode.BUTTON_MARKDOWN_REQUIRED);
        return prepareMarkdown(source, BotMarkdownMessage.content(String.join("\n", text)), permit,
            buttons.isEmpty() ? null : new Keyboard(buttons));
    }

    /** 将普通文本作为字面量嵌入 Markdown，避免反斜杠和圆括号被 QQ 识别为公式边界。 */
    private static String markdownText(Text text) {
        Pattern syntax = text.copyable() ? COPYABLE_MARKDOWN_SYNTAX : MARKDOWN_TEXT_SYNTAX;
        return syntax.matcher(text.content()).replaceAll(character -> "&#" + character.group().codePointAt(0) + ";");
    }

    /**
     * 准备Markdown。
     *
     * @param source 业务输入中的QQ 官方消息来源
     * @param markdown Markdown
     * @param permit 许可
     * @param keyboard 键盘
     * @return 预处理完成的机器人消息
     */
    private PreparedBotMessage prepareMarkdown(QqOfficialMessageSource source, BotMarkdownMessage markdown,
        BotMessageSendPermit permit, Keyboard keyboard) {
        List<QqOfficialApiRequestDTO.MarkdownParamDTO> params =
            markdown.params().isEmpty() ? null : markdown.params().entrySet().stream()
                .map(entry -> new QqOfficialApiRequestDTO.MarkdownParamDTO(entry.getKey(), entry.getValue())).toList();
        return prepareCreate(source,
            message(source, permit, source.requiresMessageType() ? 2 : null, null,
                new QqOfficialApiRequestDTO.MarkdownDTO(markdown.content(), markdown.customTemplateId(), params, null,
                    null),
                null, keyboard),
            permit);
    }

    /**
     * 返回消息。
     *
     * @param source 业务输入中的QQ 官方消息来源
     * @param permit 许可
     * @param type 类型
     * @param content 内容
     * @param markdown Markdown
     * @param media 媒体
     * @param keyboard 键盘
     * @return 消息
     */
    private QqOfficialApiRequestDTO.MessageDTO message(QqOfficialMessageSource source, BotMessageSendPermit permit,
        Integer type, String content, QqOfficialApiRequestDTO.MarkdownDTO markdown,
        QqOfficialApiRequestDTO.MediaDTO media, Keyboard keyboard) {
        return new QqOfficialApiRequestDTO.MessageDTO(content, type, type == null ? null : sequence(permit),
            source.channelOnly() ? null : source.messageId(), markdown, media, keyboardPayload(source, keyboard),
            source.eventId(), null, null, null, null);
    }

    /**
     * 返回符合当前条件的键盘集合。
     *
     * @param parts 分片集合
     * @return 匹配到的按钮列表
     */
    private List<Button> keyboard(List<BotMessagePart> parts) {
        List<Button> buttons = new ArrayList<>();
        int nextRow = 0;
        for (BotMessagePart part : parts) {
            if (part instanceof Keyboard keyboard) {
                int offset = buttons.isEmpty() ? 0 : nextRow;
                for (Button button : keyboard.buttons()) {
                    buttons.add(new Button(button.label(), button.value(), button.link(), button.row() + offset));
                    nextRow = Math.max(nextRow, button.row() + offset + 1);
                }
            }
        }
        if (buttons.size() > BotMessageConstants.MAX_KEYBOARD_BUTTONS)
            throw new QqOfficialBusinessException(QqOfficialErrorCode.BUTTON_COUNT_EXCEEDED);
        return List.copyOf(buttons);
    }

    /**
     * 返回键盘载荷。
     *
     * @param source 业务输入中的QQ 官方消息来源
     * @param keyboard 键盘
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    private QqOfficialApiRequestDTO.KeyboardDTO keyboardPayload(QqOfficialMessageSource source, Keyboard keyboard) {
        if (keyboard == null)
            return null;
        List<QqOfficialApiRequestDTO.KeyboardRowDTO> rows = new ArrayList<>();
        List<QqOfficialApiRequestDTO.KeyboardButtonDTO> buttons = null;
        // 预留所有原始行，只使用富余行拆分，避免挤掉末尾操作。
        int spareRows = BotMessageConstants.MAX_KEYBOARD_ROWS - 1;
        for (int index = 1; index < keyboard.buttons().size(); index++) {
            if (keyboard.buttons().get(index).row() != keyboard.buttons().get(index - 1).row())
                spareRows--;
        }
        int widest = 0;
        int currentRow = -1;
        for (int index = 0; index < keyboard.buttons().size(); index++) {
            Button button = keyboard.buttons().get(index);
            int width = ButtonLayout.width(button.label());
            boolean split = currentRow == button.row() && spareRows > 0
                && Math.max(widest, width) * (buttons.size() + 1) > ButtonLayout.ROW_WIDTH;
            if (button.row() != currentRow || split) {
                if (split)
                    spareRows--;
                widest = 0;
                currentRow = button.row();
                buttons = new ArrayList<>();
                rows.add(new QqOfficialApiRequestDTO.KeyboardRowDTO(buttons));
            }
            widest = Math.max(widest, width);
            boolean callback = !button.link() && source.chatType() == QqOfficialChatType.GROUP;
            int type = button.link() ? 0 : callback ? 1 : 2;
            String data = callback ? QqOfficialCommandInteraction.encode(button.value()) : button.value();
            Boolean enter = type == 2 && source.chatType() == QqOfficialChatType.C2C ? Boolean.TRUE : null;
            buttons.add(new QqOfficialApiRequestDTO.KeyboardButtonDTO("action-" + index,
                new QqOfficialApiRequestDTO.KeyboardRenderDTO(button.label(), button.label(), 0),
                new QqOfficialApiRequestDTO.KeyboardActionDTO(type, data, enter,
                    new QqOfficialApiRequestDTO.KeyboardPermissionDTO(2, null, null), null, null, null, null, null),
                null));
        }
        return new QqOfficialApiRequestDTO.KeyboardDTO(null, new QqOfficialApiRequestDTO.KeyboardContentDTO(rows));
    }

    /** @param interactionId QQ 正常接纳的按钮互动事件标识。 */
    public void acknowledgeInteraction(String interactionId) {
        qqOfficialEndpointClient.call(QqOfficialApiEndpoint.INTERACTION_PUT, Map.of("interaction_id", interactionId),
            Map.of(), new InteractionAckDTO(0), Void.class);
    }

    /** 读取当前账号有权限访问的频道消息，不适用于群聊及 C2C 引用索引。 */
    public QqOfficialGatewayEventDTO readChannelMessage(String channelId, String messageId) {
        if (!channelId.matches("[A-Za-z0-9_-]+") || !messageId.matches("[A-Za-z0-9_-]+")) {
            throw new BusinessException(BotChannelErrorCode.REFERENCED_IMAGE_UNAVAILABLE);
        }
        QqOfficialGatewayEventDTO qqOfficialGatewayEvent = request(QqOfficialApiEndpoint.CHANNEL_MESSAGE_GET,
            Map.of("channel_id", channelId, "message_id", messageId), null, QqOfficialGatewayEventDTO.class);
        if (qqOfficialGatewayEvent == null || CharSequenceUtil.isBlank(qqOfficialGatewayEvent.id())) {
            throw new QqOfficialBusinessException(QqOfficialErrorCode.CHANNEL_RECEIPT_ID_MISSING);
        }
        return qqOfficialGatewayEvent;
    }

    /**
     * 计算或读取序号。
     *
     * @param permit 许可
     * @return 序号
     */
    private int sequence(BotMessageSendPermit permit) {
        Integer reserved = permit.messageSequence();
        return reserved == null ? nextMessageSequence() : reserved;
    }

    /**
     * 准备创建。
     *
     * @param source 业务输入中的QQ 官方消息来源
     * @param body 正文
     * @param permit 许可
     * @return 预处理完成的机器人消息
     */
    private PreparedBotMessage prepareCreate(QqOfficialMessageSource source, QqOfficialApiRequestDTO.MessageDTO body,
        BotMessageSendPermit permit) {
        return prepareCreate(source, body, permit, () -> {
        }, null);
    }

    /**
     * 准备创建。
     *
     * @param source 业务输入中的QQ 官方消息来源
     * @param body 正文
     * @param permit 许可
     * @param cleanup 清理
     * @param acceptanceUnknown {@code acceptance}未知
     * @return 预处理完成的机器人消息
     */
    private PreparedBotMessage prepareCreate(QqOfficialMessageSource source, QqOfficialApiRequestDTO.MessageDTO body,
        BotMessageSendPermit permit, Runnable cleanup, AtomicBoolean acceptanceUnknown) {
        // 取 token 失败属于准备失败；真正创建前再校验 owner，不把已失效租约当作发送超时。
        Supplier<MessageDTO> create = qqOfficialEndpointClient.prepare(source.chatType().messageEndpoint(),
            source.chatType().target(source.targetId()), Map.of(), body, QqOfficialApiResponseDTO.MessageDTO.class);
        return new PreparedBotMessage(() -> {
            if (!ownership.getAsBoolean())
                throw new BotMessageNotSentException("机器人连接租约已失效");
            QqOfficialApiResponseDTO.MessageDTO response;
            // 只记录最终请求的展示信息，不记录命令参数、密语或素材地址。
            if (log.isInfoEnabled()) {
                List<String> labels = body.keyboard() == null || body.keyboard().content() == null ? List.of()
                    : body.keyboard().content().rows().stream().flatMap(row -> row.buttons().stream())
                        .map(button -> button.renderData().label().replaceAll("\\p{Cntrl}", " ")).toList();
                log.info("QQ 发送消息 会话={} msg_type={} 按钮数={} 按钮名称={}", source.chatType(), body.msgType(), labels.size(),
                    labels);
            }
            long requestStarted = System.nanoTime();
            if (acceptanceUnknown != null)
                acceptanceUnknown.set(true);
            try {
                response = create.get();
            } catch (QqOfficialHttpException exception) {
                // 只认群消息创建接口的明确拒绝。禁言、内容拦截、重复提交和其他 400 不可重发。
                Integer code = exception.qqCode();
                if (source.chatType() == QqOfficialChatType.GROUP && exception.status() < 500
                    && (code == null || code == 0 ? exception.status() == HTTP_TOO_MANY_REQUESTS
                        : code == GROUP_PUSH_QUOTA_EXCEEDED || code == GROUP_REPLY_WINDOW_EXHAUSTED)) {
                    if (acceptanceUnknown != null)
                        acceptanceUnknown.set(false);
                    throw new BotMessageQuotaExceededException(exception);
                }
                if (exception.status() >= 400 && exception.status() < 500) {
                    throw new SystemException(BotChannelErrorCode.MESSAGE_SEND_FAILED,
                        "QQ 消息创建未获得可靠接受证据: HTTP " + exception.status(), exception);
                }
                throw exception;
            } finally {
                BotMetrics.duration(meterRegistry, "qqMessageCreate", System.nanoTime() - requestStarted);
            }
            int responseError = response == null || response.code() == null ? -1 : response.code();
            if (isMediaFallbackError(responseError)) {
                throw new SystemException(BotChannelErrorCode.MESSAGE_SEND_FAILED, "QQ 媒体创建未证明整条请求零接受");
            }
            String id = response == null ? null : response.id();
            if (CharSequenceUtil.isBlank(id))
                throw new SystemException(BotChannelErrorCode.UPSTREAM_RESPONSE_INVALID, "QQ 消息创建回执缺少 id");
            if (acceptanceUnknown != null)
                acceptanceUnknown.set(false);
            return new BotMessageReceipt(id);
        }, cleanup, permit);
    }

    /**
     * 判断该 QQ 错误是否允许降级到其他媒体投递路径。
     *
     * @param code 协议或业务定义中的编码
     * @return 该 QQ 错误是否允许降级到其他媒体投递路径
     */
    private boolean isMediaFallbackError(int code) {
        return code == MEDIA_FETCH_REJECTED || code == MEDIA_CONVERSION_REJECTED;
    }

    /**
     * 准备请求，在实际发出前复核机器人连接归属。
     *
     * @param endpoint 端点
     * @param parameters 参数
     * @param body 正文
     * @param responseType 响应类型
     * @return T
     */
    private <T> T request(QqOfficialApiEndpoint endpoint, Map<String, ?> parameters, Object body,
        Class<T> responseType) {
        requireOwnership();
        try {
            Supplier<T> send = qqOfficialEndpointClient.prepare(endpoint, parameters, Map.of(), body, responseType);
            requireOwnership();
            return send.get();
        } catch (QqOfficialException failure) {
            throw new QqOfficialBusinessException(failure);
        }
    }

    /** 校验必需的所有权。 */
    private void requireOwnership() {
        if (!ownership.getAsBoolean()) {
            throw new QqOfficialBusinessException(QqOfficialErrorCode.CONNECTION_LEASE_EXPIRED);
        }
    }

    /**
     * 计算或读取下一个消息序号。
     *
     * @return 下一个消息序号
     */
    private int nextMessageSequence() {
        return messageSequence.getAndUpdate(current -> current >= 65535 ? 1 : current + 1);
    }

}
