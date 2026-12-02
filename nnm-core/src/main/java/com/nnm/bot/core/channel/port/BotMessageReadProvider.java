package com.nnm.bot.core.channel.port;

import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.messaging.model.BotIncomingAttachment;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import java.util.List;

/** 与群组发现并列的消息读取端口，能力按具体会话及实际连接判断。 */
public interface BotMessageReadProvider {

    /** 返回本实现所属的平台。 */
    BotPlatform platform();

    /** 当前会话是否提供远程原消息查询；不等同于可以读取事件已带的引用。 */
    boolean canReadReference(BotMessageContext context);

    /** 按原接收账号读取一层引用的附件，不递归展开引用。 */
    List<BotIncomingAttachment> readReference(BotMessageContext context);

    /**
     * 按本渠道的媒体协议读取图片。
     *
     * @param context 接收到附件的消息
     * @param attachment 已选中的图片引用
     * @param maxBytes 下载的字节数上限
     * @return 图片内容
     */
    byte[] readImage(BotMessageContext context, BotIncomingAttachment attachment, long maxBytes);
}
