package com.nnm.bot.core.messaging.service;

import com.nnm.bot.core.plugin.api.CommandInvocation;
import java.util.Optional;

/** 图片命令的按需输入读取；普通命令不会调用此服务。 */
public interface MessageInputService {

    /**
     * 通过原接收渠道读取随消息发送或明确引用的第一张图片，统一使用 OCR 输入大小上限。
     *
     * @param invocation 已匹配且取得执行权的命令
     * @return 图片内容，MCP 子命令或无图且无引用时为空
     */
    Optional<byte[]> readFirstImage(CommandInvocation invocation);

    /** 补录等要求输入唯一的命令，在下载前排除多图或来源歧义，包含引用缓存和渠道返回的图片。 */
    Optional<byte[]> readSingleImage(CommandInvocation invocation);
}
