package com.nnm.bot.core.messaging.service.impl;

import com.nnm.bot.common.config.ocr.OcrProperties;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.core.channel.model.BotChannelKey;
import com.nnm.bot.core.channel.port.BotMessageReadProvider;
import com.nnm.bot.core.channel.registry.ChannelProviderRegistry;
import com.nnm.bot.core.channel.runtime.ClusterBotRuntime;
import com.nnm.bot.core.channel.constant.BotChannelErrorCode;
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
        BotMessageContext botMessageContext = invocation.context();
        if (!clusterBotRuntime
            .isLocalOwner(new BotChannelKey(botMessageContext.platform(), botMessageContext.botAccountId()))) {
            throw new BusinessException(BotChannelErrorCode.INSTANCE_DISABLED);
        }
        return findImage(invocation, botMessageContext).map(
            image -> provider(botMessageContext).readImage(botMessageContext, image, ocrProperties.getMaxInputBytes()));
    }

    /**
     * 查找图像。
     *
     * @param invocation 已经匹配的命令及其触发消息上下文
     * @param context 当前操作使用的机器人消息上下文
     * @return 匹配到的结果，找不到时为空
     */
    private Optional<BotIncomingAttachment> findImage(CommandInvocation invocation, BotMessageContext context) {
        Optional<BotIncomingAttachment> direct = image(invocation.attachments());
        if (direct.isPresent())
            return direct;
        BotMessageReference reference = invocation.reference();
        if (reference == null)
            return Optional.empty();
        Optional<BotIncomingAttachment> embedded = image(reference.attachments());
        if (embedded.isPresent())
            return embedded;
        Optional<List<BotIncomingAttachment>> cached = messageReferenceCache.find(context, reference);
        if (cached.isPresent()) {
            return Optional.of(image(cached.get()).orElseThrow(this::unavailable));
        }
        BotMessageReadProvider botMessageReadProvider = provider(context);
        if (!botMessageReadProvider.canReadReference(context))
            throw unavailable();
        return Optional.of(image(botMessageReadProvider.readReference(context)).orElseThrow(this::unavailable));
    }

    /** 第一张图片一经选定不悄悄切换来源。 */
    private Optional<BotIncomingAttachment> image(List<BotIncomingAttachment> values) {
        return values.stream().filter(BotIncomingAttachment::isImage).findFirst();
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
