package com.nnm.bot.core.messaging.service;

import com.nnm.bot.core.plugin.api.CommandInvocation;
import java.util.Optional;

/** 图片命令的按需输入读取；普通命令不会调用此服务。 */
public interface MessageInputService {

    /**
     * 通过原接收渠道读取随消息发送或明确引用的第一张图片。
     *
     * @param invocation 已匹配且取得执行权的命令
     * @param maxBytes 读取字节数上限
     * @return 图片内容，没有图且没有显式引用时为空
     */
    Optional<byte[]> readFirstImage(CommandInvocation invocation, long maxBytes);
}
