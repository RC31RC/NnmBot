package com.nnm.bot.core.qqofficial.message.read;

import com.nnm.bot.common.http.HttpClient;
import com.nnm.bot.core.qqofficial.message.context.QqOfficialMessageSource;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.core.channel.port.BotMessageReadProvider;
import com.nnm.bot.core.channel.constant.BotChannelErrorCode;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.messaging.constant.BotMessageConstants.ReferenceKind;
import com.nnm.bot.qqsdk.constant.QqOfficialChatType;
import com.nnm.bot.core.messaging.model.BotIncomingAttachment;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.qqofficial.gateway.QqOfficialGatewayClient;
import com.nnm.bot.core.qqofficial.message.context.QqOfficialMessageAttachmentMapper;
import jakarta.annotation.Resource;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** QQ 引用优先由事件及缓存解析；只有频道提供按消息 ID 读取的协议接口。 */
@Component
public class QqOfficialMessageReadProvider implements BotMessageReadProvider {

    @Resource
    private QqOfficialGatewayClient qqOfficialGatewayClient;
    @Resource
    private HttpClient httpClient;

    /**
     * 提供该实现适用的机器人渠道平台。
     *
     * @return 该实现适用的机器人渠道平台
     */
    @Override
    public BotPlatform platform() {
        return BotPlatform.QQ_OFFICIAL;
    }

    /**
     * 判断当前条件是否允许读取引用。
     *
     * @param botMessageContext 机器人消息上下文
     * @return 当前条件是否允许读取引用
     */
    @Override
    public boolean canReadReference(BotMessageContext botMessageContext) {
        return botMessageContext.reference() != null && botMessageContext.reference().kind() == ReferenceKind.MESSAGE_ID
            && botMessageContext.nativeSource(QqOfficialMessageSource.class).chatType() == QqOfficialChatType.CHANNEL;
    }

    /**
     * 读取引用。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @return 匹配到的机器人入站附件列表
     */
    @Override
    public List<BotIncomingAttachment> readReference(BotMessageContext context) {
        if (!canReadReference(context))
            throw unavailable();
        return QqOfficialMessageAttachmentMapper.from(qqOfficialGatewayClient.apiClient(context.botAccountId())
            .readChannelMessage(context.conversationId(), context.reference().id()));
    }

    /**
     * 读取图像。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @param attachment 附件
     * @param maxBytes 允许的最大字节数
     * @return 读取图像
     */
    @Override
    public byte[] readImage(BotMessageContext context, BotIncomingAttachment attachment, long maxBytes) {
        String url = attachment.url();
        if (url == null || !(url.startsWith("https://") || url.startsWith("http://"))) {
            throw unavailable();
        }
        return httpClient.getLimitedBytes(url, Map.of("Accept", "image/*"), maxBytes);
    }

    /** 不虚构群聊/C2C 的历史或文件 ID 下载接口。 */
    private BusinessException unavailable() {
        return new BusinessException(BotChannelErrorCode.REFERENCED_IMAGE_UNAVAILABLE);
    }
}
