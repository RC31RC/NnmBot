package com.nnm.bot.core.onebot.message.read;

import com.nnm.bot.core.onebot.message.context.OneBotMessageAttachmentMapper;
import com.nnm.bot.core.onebot.message.context.OneBotMessageSource;
import com.nnm.bot.core.onebot.constant.OneBotProtocolConstants.ResponseStatus;
import com.mikuac.shiro.common.utils.JsonObjectWrapper;
import com.mikuac.shiro.core.Bot;
import com.mikuac.shiro.dto.action.common.ActionData;
import com.mikuac.shiro.dto.action.response.MsgResp;
import com.mikuac.shiro.handler.ActionHandler;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.http.HttpClient;
import com.nnm.bot.core.channel.port.BotMessageReadProvider;
import com.nnm.bot.core.channel.constant.BotChannelErrorCode;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.messaging.constant.BotMessageConstants.ReferenceKind;
import com.nnm.bot.core.messaging.model.BotIncomingAttachment;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import jakarta.annotation.Resource;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** OneBot 原消息和图片文件标识读取，沿用 SDK 的回执等待与当前连接。 */
@Component
public class OneBotMessageReadProvider implements BotMessageReadProvider {

    /** SDK 允许扩展动作，不另建 WebSocket 请求链。 */
    private static final String GET_IMAGE = "get_image";
    @Resource
    private ActionHandler actionHandler;
    @Resource
    private HttpClient httpClient;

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
     * 判断当前条件是否允许读取引用。
     *
     * @param botMessageContext 机器人消息上下文
     * @return 当前条件是否允许读取引用
     */
    @Override
    public boolean canReadReference(BotMessageContext botMessageContext) {
        return botMessageContext.reference() != null
            && botMessageContext.reference().kind() == ReferenceKind.MESSAGE_ID;
    }

    /**
     * 读取引用。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @return 匹配到的机器人入站附件列表
     */
    @Override
    public List<BotIncomingAttachment> readReference(BotMessageContext context) {
        String id = context.reference().id();
        if (!id.matches("-?[0-9]{1,10}"))
            throw unavailable();
        long parsed = Long.parseLong(id);
        if (parsed < Integer.MIN_VALUE || parsed > Integer.MAX_VALUE)
            throw unavailable();
        Bot bot = context.nativeSource(OneBotMessageSource.class).bot();
        ActionData<MsgResp> actionData = bot.getMsg((int)parsed);
        if (actionData == null || !ResponseStatus.fromCode(actionData.getStatus()).isSuccess()
            || actionData.getData() == null) {
            throw unavailable();
        }
        // 标准 get_msg 没有保证返回 group_id；只接受当前协议事件提供的显式引用。
        return OneBotMessageAttachmentMapper.from(actionData.getData().getArrayMsg());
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
        if (!isHttpUrl(url)) {
            url = resolveImageUrl(context, attachment);
        }
        return httpClient.getLimitedBytes(url, Map.of("Accept", "image/*"), maxBytes);
    }

    /**
     * 解析图像URL。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @param attachment 附件
     * @return 构造或解析后的地址
     */
    private String resolveImageUrl(BotMessageContext context, BotIncomingAttachment attachment) {
        if (attachment.fileId() == null)
            throw unavailable();
        Bot bot = context.nativeSource(OneBotMessageSource.class).bot();
        JsonObjectWrapper jsonObjectWrapper =
            actionHandler.action(bot.getSession(), () -> GET_IMAGE, Map.of("file", attachment.fileId()));
        if (jsonObjectWrapper == null || !ResponseStatus.fromCode(jsonObjectWrapper.getString("status")).isSuccess())
            throw unavailable();
        // SDK 使用 Jackson 3，保留协议库类型在适配器内，不泄漏到核心模型。
        tools.jackson.databind.JsonNode data = jsonObjectWrapper.raw().path("data");
        String url = data.path("url").asString("");
        if (!isHttpUrl(url))
            throw unavailable();
        return url;
    }

    /**
     * 判断HTTP URL是否成立。
     *
     * @param url URL
     * @return HTTP URL是否成立
     */
    private boolean isHttpUrl(String url) {
        return url != null && (url.startsWith("http://") || url.startsWith("https://"));
    }

    /** 不把远端文件系统路径当作当前服务器的本地路径读取。 */
    private BusinessException unavailable() {
        return new BusinessException(BotChannelErrorCode.REFERENCED_IMAGE_UNAVAILABLE);
    }
}
