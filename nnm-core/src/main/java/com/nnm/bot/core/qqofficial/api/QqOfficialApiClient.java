package com.nnm.bot.core.qqofficial.api;

import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.qqsdk.constant.QqOfficialErrorCode;
import com.nnm.bot.qqsdk.api.QqOfficialHttpClient;
import com.nnm.bot.qqsdk.api.QqOfficialException;
import com.nnm.bot.qqsdk.api.QqOfficialHttpException;
import com.nnm.bot.qqsdk.constant.QqOfficialApiEndpoint;
import com.nnm.bot.qqsdk.api.QqOfficialEndpointClient;
import com.nnm.bot.qqsdk.api.QqOfficialMediaUploader;
import com.nnm.bot.qqsdk.api.QqOfficialMarkdownImages;
import com.nnm.bot.qqsdk.api.QqOfficialUploadFile;
import com.nnm.bot.qqsdk.api.QqOfficialTokenClient;
import com.nnm.bot.qqsdk.api.QqOfficialTransport;

import com.nnm.bot.core.messaging.model.BotMessagePart.Button;
import com.nnm.bot.core.messaging.model.BotMessagePart.File;
import com.nnm.bot.core.messaging.model.BotMessagePart.Image;
import com.nnm.bot.core.messaging.model.BotMessagePart.Keyboard;
import com.nnm.bot.core.messaging.model.BotMessagePart.Markdown;
import com.nnm.bot.core.messaging.model.BotMessagePart.Text;

import com.nnm.bot.qqsdk.api.dto.QqOfficialApiRequestDTO;
import com.nnm.bot.qqsdk.api.dto.QqOfficialApiResponseDTO;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.core.channel.constant.BotChannelErrorCode;
import com.nnm.bot.core.channel.constant.BotChannelCapability;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.messaging.model.BotMarkdownMessage;
import com.nnm.bot.core.messaging.model.BotMessagePart;
import com.nnm.bot.core.messaging.model.BotFile;
import com.nnm.bot.core.messaging.model.BotMessageReceipt;
import com.nnm.bot.core.messaging.model.PreparedBotMessage;
import com.nnm.bot.core.messaging.model.BotMessageSendPermit;
import com.nnm.bot.core.messaging.exception.BotMessageNotSentException;
import com.nnm.bot.core.messaging.exception.BotChannelCapabilityException;
import com.nnm.bot.core.plugin.CommandLog;
import com.nnm.bot.qqsdk.config.QqOfficialConnection;
import com.nnm.bot.core.qqofficial.message.context.QqOfficialMessageSource;
import com.nnm.bot.core.qqofficial.message.context.QqOfficialCommandInteraction;
import com.nnm.bot.qqsdk.api.dto.QqOfficialInteractionDTO.InteractionAckDTO;
import com.nnm.bot.qqsdk.constant.QqOfficialChatType;
import com.nnm.bot.qqsdk.gateway.dto.QqOfficialGatewayEventDTO;

import java.io.IOException;
import java.io.ByteArrayInputStream;
import java.util.Iterator;
import java.util.Map;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.extern.slf4j.Slf4j;
import java.util.function.BooleanSupplier;
import com.nnm.bot.qqsdk.api.QqOfficialMediaUploader.FileMetadata;
import com.nnm.bot.qqsdk.api.dto.QqOfficialApiResponseDTO.MessageDTO;
import java.util.function.Supplier;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;

/** 执行 QQ 官方 API 请求并管理消息素材协议与回执。 */
@Slf4j
public class QqOfficialApiClient {

    private static final int MEDIA_FETCH_REJECTED = 304082;
    private static final int MEDIA_CONVERSION_REJECTED = 304083;

    /** 负责令牌和 JSON 请求的底层客户端。 */
    private final QqOfficialHttpClient api;
    /** 负责按官方端点目录编码路径和参数。 */
    private final QqOfficialEndpointClient endpoints;
    /** 当前机器人实例的 API 配置。 */
    private final QqOfficialConnection connection;
    /** 被动回复消息类型使用的递增序号。 */
    private final AtomicInteger messageSequence = new AtomicInteger(1);
    /** 校验当前连接是否仍拥有发送租约。 */
    private final BooleanSupplier ownership;

    /** 已上传 QQ 素材引用的短期缓存。 */
    private final QqOfficialMediaCache mediaCache;
    /** 文件分片上传器。 */
    private final QqOfficialMediaUploader uploader;
    /** Markdown 图片素材上传器。 */
    private final QqOfficialMarkdownImages markdownImages;

    /**
     * 创建单个 QQ 连接的 API 客户端，分片工作线程和素材缓存由应用提供。
     *
     * @param transport QQ 官方 JSON 和素材传输器
     * @param tokenClient 当前账号的令牌维护器
     * @param connection 当前账号的 API 配置
     * @param ownership 可由分片线程调用的连接所有权校验
     * @param mediaCache JVM 级素材引用缓存
     * @param partExecutor 有界分片执行器
     * @param partWorkers JVM 级分片并发上限
     */
    public QqOfficialApiClient(QqOfficialTransport transport, QqOfficialTokenClient tokenClient,
        QqOfficialConnection connection, BooleanSupplier ownership, QqOfficialMediaCache mediaCache,
        Executor partExecutor, int partWorkers) {
        this.api = new QqOfficialHttpClient(transport, tokenClient, connection);
        this.endpoints = new QqOfficialEndpointClient(api);
        this.connection = connection;
        this.ownership = ownership;
        this.mediaCache = mediaCache;
        this.uploader = new QqOfficialMediaUploader(transport, endpoints, ownership, partExecutor, partWorkers);
        this.markdownImages = new QqOfficialMarkdownImages(transport, endpoints, ownership);
    }

    /**
     * 读取当前实例的 Gateway 地址。
     *
     * @return 已配置或由官方接口返回的 Gateway 地址
     * @throws QqOfficialBusinessException 连接租约失效或官方响应缺少地址时抛出
     */
    public String gatewayUrl() {
        requireOwnership();
        String url = api.gatewayUrl();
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
        List<Image> images = blocks.stream().filter(Image.class::isInstance).map(Image.class::cast).toList();
        if (!images.isEmpty()) {
            if (images.size() != 1 || blocks.stream().anyMatch(File.class::isInstance))
                throw new BotChannelCapabilityException(BotPlatform.QQ_OFFICIAL, BotChannelCapability.IMAGE_MESSAGE,
                    "一条消息仅能包含一张图片且不能同时包含文件");
            String text = String.join("\n", blocks.stream().map(block -> switch (block) {
                case Text value -> value.content();
                case Markdown value -> value.plainText();
                default -> null;
            }).filter(CharSequenceUtil::isNotBlank).toList());
            boolean inlineMarkdown = !keyboard.isEmpty() || blocks.stream()
                .anyMatch(block -> block instanceof Markdown markdown && markdown.message().content() != null);
            if (inlineMarkdown && qqOfficialMessageSource.supportsMedia()) {
                try {
                    return prepareMarkdownImage(qqOfficialMessageSource, blocks, images.getFirst().resource(), permit,
                        keyboard);
                } catch (QqOfficialHttpException | QqOfficialBusinessException unavailable) {
                    if (!allowPlainImageFallback)
                        throw unavailable;
                    // 此时尚未创建消息，可以继续尝试普通富媒体。
                    log.warn("QQ Markdown 图片素材不可用，尝试普通富媒体 原因={}", CommandLog.reason(unavailable));
                    text = String
                        .join("\n", text,
                            String.join("\n",
                                keyboard.stream().map(button -> button.label() + "：" + button.value()).toList()))
                        .strip();
                }
            }
            return prepareMedia(qqOfficialMessageSource, text, images.getFirst().resource(), 1,
                BotChannelCapability.IMAGE_MESSAGE, permit);
        }
        if (blocks.stream().anyMatch(BotMessagePart.Keyboard.class::isInstance)
            || blocks.stream().anyMatch(Markdown.class::isInstance) && (blocks.size() > 1 || !keyboard.isEmpty())) {
            return prepareMarkdownComposition(qqOfficialMessageSource, blocks, permit, keyboard);
        }
        if (blocks.size() == 1) {
            return switch (blocks.getFirst()) {
                case Keyboard ignored ->
                    throw new QqOfficialBusinessException(QqOfficialErrorCode.BUTTON_MARKDOWN_REQUIRED);
                case Text text -> prepareText(qqOfficialMessageSource, text.content(), permit);
                case Markdown markdown -> prepareMarkdown(qqOfficialMessageSource, markdown.message(), permit,
                    keyboard.isEmpty() ? null : new Keyboard(keyboard));
                case Image ignored -> throw new IllegalStateException("图片消息应已在素材分支处理");
                case File file -> prepareMedia(qqOfficialMessageSource, null, file.resource(), 4,
                    BotChannelCapability.FILE_MESSAGE, permit);
            };
        }
        if (blocks.size() == 2 && blocks.getFirst() instanceof Text text) {
            if (blocks.getLast() instanceof File file) {
                return prepareMedia(qqOfficialMessageSource, text.content(), file.resource(), 4,
                    BotChannelCapability.FILE_MESSAGE, permit);
            }
        }
        throw new BotChannelCapabilityException(BotPlatform.QQ_OFFICIAL, BotChannelCapability.IMAGE_MESSAGE,
            "QQ 不支持本次消息的内容组合");
    }

    /** 通过平台素材引用把渲染图、Markdown 正文和按钮编译成一条 Markdown 消息。 */
    private PreparedBotMessage prepareMarkdownImage(QqOfficialMessageSource source, List<BotMessagePart> blocks,
        BotFile image, BotMessageSendPermit permit, List<Button> buttons) {
        Keyboard keyboard = buttons.isEmpty() ? null : new Keyboard(buttons);
        MarkdownImage uploaded = uploadMarkdownImage(image);
        try {
            List<String> content = new ArrayList<>();
            for (BotMessagePart block : blocks) {
                switch (block) {
                    case Image ignored -> content.add("![" + uploaded.label() + "](" + uploaded.url() + ")");
                    case Text value -> content.add(value.content().replaceAll("([\\\\`*_{}\\[\\]()<>#!|])", "\\\\$1"));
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
                    deleteMarkdownImage(uploaded.imageId());
                }
            }, acceptanceUnknown);
        } catch (RuntimeException | Error failure) {
            try {
                deleteMarkdownImage(uploaded.imageId());
            } catch (RuntimeException cleanup) {
                failure.addSuppressed(cleanup);
            }
            throw failure;
        }
    }

    /**
     * 上传Markdown图像。
     *
     * @param image 图像
     * @return Markdown图像
     */
    private MarkdownImage uploadMarkdownImage(BotFile image) {
        try {
            byte[] bytes = image.readAllBytes(QqOfficialMarkdownImages.MAX_IMAGE_BYTES);
            String label = markdownImageLabel(bytes);
            QqOfficialApiResponseDTO.ImageCompleteDTO uploaded = markdownImages.upload(image.contentType(), bytes);
            return new MarkdownImage(uploaded.imageId(), uploaded.url(), label);
        } catch (IOException failure) {
            throw new QqOfficialBusinessException(QqOfficialErrorCode.MARKDOWN_IMAGE_READ_FAILED, failure);
        } catch (QqOfficialException failure) {
            throw new QqOfficialBusinessException(failure);
        }
    }

    /** 只读取图片头尺寸，供 QQ 手机客户端排版。 */
    private static String markdownImageLabel(byte[] bytes) throws IOException {
        try (MemoryCacheImageInputStream memoryCacheImageInputStream =
            new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(memoryCacheImageInputStream);
            if (!readers.hasNext())
                return "图片";
            ImageReader imageReader = readers.next();
            try {
                imageReader.setInput(memoryCacheImageInputStream, true, true);
                return "图片 #%dpx #%dpx".formatted(imageReader.getWidth(0), imageReader.getHeight(0));
            } finally {
                imageReader.dispose();
            }
        }
    }

    /** 素材确认后用于构建 Markdown 图片引用。 */
    private record MarkdownImage(String imageId, String url, String label) {
    }

    /**
     * 删除Markdown图像。
     *
     * @param imageId 图像标识
     */
    private void deleteMarkdownImage(String imageId) {
        try {
            markdownImages.delete(imageId);
        } catch (QqOfficialException failure) {
            throw new QqOfficialBusinessException(failure);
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
     * @param text 文本
     * @param file 文件
     * @param fileType 文件类型
     * @param capability 能力
     * @param permit 许可
     * @return 预处理完成的机器人消息
     */
    private PreparedBotMessage prepareMedia(QqOfficialMessageSource source, String text, BotFile file, int fileType,
        BotChannelCapability capability, BotMessageSendPermit permit) {
        if (!source.supportsMedia()) {
            throw new BotChannelCapabilityException(BotPlatform.QQ_OFFICIAL, capability, "当前会话类型 " + source.chatType());
        }
        String fileInfo;
        try {
            fileInfo = uploadMedia(source, file, fileType);
        } catch (QqOfficialBusinessException | QqOfficialHttpException failure) {
            if (capability != BotChannelCapability.IMAGE_MESSAGE || CharSequenceUtil.isBlank(text)
                || Thread.currentThread().isInterrupted() || !ownership.getAsBoolean())
                throw failure;
            // 素材上传失败发生在消息提交之前，可以沿用原发送许可回传已有正文。
            log.warn("QQ 图片素材不可用，改发单条文字回复 原因={}", CommandLog.reason(failure));
            return prepareText(source, text, permit);
        }
        // 富媒体协议要求 content 非空；图片本身没有正文时使用一个空白占位符。
        return prepareCreate(source, message(source, permit, 7, CharSequenceUtil.isBlank(text) ? " " : text, null,
            new QqOfficialApiRequestDTO.MediaDTO(fileInfo), null), permit);
    }

    /**
     * 上传媒体。
     *
     * @param source 业务输入中的QQ 官方消息来源
     * @param file 文件
     * @param fileType 文件类型
     * @return 上传媒体文本
     */
    private String uploadMedia(QqOfficialMessageSource source, BotFile file, int fileType) {
        try {
            QqOfficialUploadFile qqOfficialUploadFile =
                new QqOfficialUploadFile(file.fileName(), file.size(), file::openStream);
            return cachedUpload(source, fileType, qqOfficialUploadFile);
        } catch (IOException failure) {
            throw new QqOfficialBusinessException(QqOfficialErrorCode.FILE_SIZE_READ_FAILED, failure);
        } catch (QqOfficialException failure) {
            throw new QqOfficialBusinessException(failure);
        }
    }

    /**
     * 返回{@code cached}上传。
     *
     * @param source 业务输入中的QQ 官方消息来源
     * @param fileType 文件类型
     * @param input 业务输入中的QQ 官方上传文件
     * @return {@code cached}上传文本
     */
    private String cachedUpload(QqOfficialMessageSource source, int fileType, QqOfficialUploadFile input) {
        FileMetadata metadata = uploader.inspect(input);
        QqOfficialMediaCache.Key key = new QqOfficialMediaCache.Key(connection.apiBaseUrl(), connection.appId(),
            source.chatType(), source.targetId(), fileType, input.fileName(), metadata.size(), metadata.sha1());
        return mediaCache.fileInfo(key,
            () -> uploader.upload(source.chatType(), source.targetId(), input, fileType, metadata));
    }

    /**
     * 按 QQ 的 Markdown 组合约束准备正文、图片和交互内容。
     *
     * @param source 业务输入中的QQ 官方消息来源
     * @param parts 分片集合
     * @param permit 许可
     * @param buttons 按钮
     * @return 预处理完成的机器人消息
     */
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
                text.add(plain.content().replaceAll("([\\\\`*_{}\\[\\]()<>#!|])", "\\\\$1"));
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

    /**
     * 准备Markdown。
     *
     * @param source 业务输入中的QQ 官方消息来源
     * @param message 消息
     * @param permit 许可
     * @return 预处理完成的机器人消息
     */
    private PreparedBotMessage prepareMarkdown(QqOfficialMessageSource source, BotMarkdownMessage message,
        BotMessageSendPermit permit) {
        return prepareMarkdown(source, message, permit,
            message.buttons().isEmpty() ? null : new Keyboard(message.buttons().stream()
                .map(button -> new Button(button.label(), button.value(), button.link(), button.row())).toList()));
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
            } else if (part instanceof Markdown markdown) {
                int offset = buttons.isEmpty() ? 0 : nextRow;
                for (BotMarkdownMessage.Button button : markdown.message().buttons()) {
                    buttons.add(new Button(button.label(), button.value(), button.link(), button.row() + offset));
                    nextRow = Math.max(nextRow, button.row() + offset + 1);
                }
            }
        }
        if (buttons.size() > 25)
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
        int currentRow = -1;
        for (int index = 0; index < keyboard.buttons().size(); index++) {
            Button button = keyboard.buttons().get(index);
            if (button.row() != currentRow) {
                currentRow = button.row();
                buttons = new ArrayList<>();
                rows.add(new QqOfficialApiRequestDTO.KeyboardRowDTO(buttons));
            }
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
        endpoints.call(QqOfficialApiEndpoint.INTERACTION_PUT, Map.of("interaction_id", interactionId), Map.of(),
            new InteractionAckDTO(0), Void.class);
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
        Supplier<MessageDTO> create = endpoints.prepare(source.chatType().messageEndpoint(),
            source.chatType().target(source.targetId()), Map.of(), body, QqOfficialApiResponseDTO.MessageDTO.class);
        return new PreparedBotMessage(() -> {
            if (!ownership.getAsBoolean())
                throw new BotMessageNotSentException("机器人连接租约已失效");
            QqOfficialApiResponseDTO.MessageDTO response;
            if (acceptanceUnknown != null)
                acceptanceUnknown.set(true);
            try {
                response = create.get();
            } catch (QqOfficialHttpException exception) {
                // 拒绝响应没有证明整个创建请求零接受，不能据此提交替代消息。
                if (exception.status() >= 400 && exception.status() < 500) {
                    throw new SystemException(BotChannelErrorCode.MESSAGE_SEND_FAILED,
                        "QQ 消息创建未获得可靠接受证据: HTTP " + exception.status(), exception);
                }
                throw exception;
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
     * requestT。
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
            Supplier<T> send = endpoints.prepare(endpoint, parameters, Map.of(), body, responseType);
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
