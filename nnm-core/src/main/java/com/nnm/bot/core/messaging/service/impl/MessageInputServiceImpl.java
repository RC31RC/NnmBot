package com.nnm.bot.core.messaging.service.impl;

import com.nnm.bot.common.config.ocr.OcrProperties;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.core.channel.constant.BotChannelErrorCode;
import com.nnm.bot.core.channel.model.BotChannelKey;
import com.nnm.bot.core.channel.port.BotMessageReadProvider;
import com.nnm.bot.core.channel.registry.ChannelProviderRegistry;
import com.nnm.bot.core.channel.runtime.ClusterBotRuntime;
import com.nnm.bot.core.messaging.cache.MessageReferenceCache;
import com.nnm.bot.core.messaging.model.BotIncomingAttachment;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.messaging.model.BotMessageReference;
import com.nnm.bot.core.messaging.service.MessageInputService;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import jakarta.annotation.Resource;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

/** 统一图片来源选择和原接收账号访问校验，不把渠道协议泄漏到 Warframe。 */
@Service
public class MessageInputServiceImpl implements MessageInputService {

    @Resource
    private ChannelProviderRegistry channelProviderRegistry;
    @Resource
    private MessageReferenceCache messageReferenceCache;
    @Resource
    private ClusterBotRuntime clusterBotRuntime;
    /** 下载与 OCR 解码共用的图片字节上限。 */
    @Resource
    private OcrProperties ocrProperties;

    /** {@inheritDoc} */
    @Override
    public Optional<byte[]> readFirstImage(CommandInvocation invocation) {
        return readImage(invocation, false);
    }

    /** {@inheritDoc} */
    @Override
    public Optional<byte[]> readSingleImage(CommandInvocation invocation) {
        return readImage(invocation, true);
    }

    /** 来源先按同一规则解析，再按命令用途选择第一张或要求只有一张。 */
    private Optional<byte[]> readImage(CommandInvocation invocation, boolean unique) {
        BotMessageContext botMessageContext = invocation.context();
        // MCP 子命令只有显式参数，不继承群附件或引用。纯文字解析不要求 Java 持有 AstrBot 的渠道连接。
        if (botMessageContext.isMcpCommand())
            return Optional.empty();
        if (!clusterBotRuntime
            .isLocalOwner(new BotChannelKey(botMessageContext.platform(), botMessageContext.botAccountId()))) {
            throw new BusinessException(BotChannelErrorCode.INSTANCE_DISABLED);
        }
        if (unique && invocation.reference() != null && !invocation.attachments().isEmpty())
            return Optional.empty();
        List<BotIncomingAttachment> images =
            invocation.attachments().stream().filter(BotIncomingAttachment::isImage).toList();
        BotMessageReference reference = invocation.reference();
        if (images.isEmpty() && reference != null) {
            List<BotIncomingAttachment> attachments = reference.attachments();
            if (attachments.stream().noneMatch(BotIncomingAttachment::isImage)) {
                attachments = messageReferenceCache.find(botMessageContext, reference).orElseGet(() -> {
                    BotMessageReadProvider reader = provider(botMessageContext);
                    if (!reader.canReadReference(botMessageContext))
                        throw unavailable();
                    return reader.readReference(botMessageContext);
                });
            }
            images = attachments.stream().filter(BotIncomingAttachment::isImage).toList();
            if (images.isEmpty())
                throw unavailable();
        }
        if (images.isEmpty() || unique && images.size() != 1)
            return Optional.empty();
        return Optional.of(provider(botMessageContext).readImage(botMessageContext, images.getFirst(),
            ocrProperties.getMaxInputBytes()));
    }

    /** 使用原接收平台的 Provider，不经回复路由选择其他账号。 */
    private BotMessageReadProvider provider(BotMessageContext context) {
        return channelProviderRegistry.messageRead(context.platform()).orElseThrow(this::unavailable);
    }

    /** 原图不可用属于可由用户重新上传解决的输入失败。 */
    private BusinessException unavailable() {
        return new BusinessException(BotChannelErrorCode.REFERENCED_IMAGE_UNAVAILABLE);
    }
}
