package com.nnm.bot.core.messaging.exception;

import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.core.channel.constant.BotChannelErrorCode;

/**
 * 命令图片渲染失败。
 *
 * <p>
 * 这是响应层唯一允许转换为文字回退的渲染异常。网络、发送和业务异常 不应包装成此异常，否则会掩盖真实故障。
 * </p>
 */
public class BotImageRenderException extends SystemException {

    /**
     * 构造机器人图像渲染异常，保留错误定位所需的信息。
     *
     * @param detail 明细
     * @param cause 提供底层诊断的原始异常
     */
    public BotImageRenderException(String detail, Throwable cause) {
        super(BotChannelErrorCode.IMAGE_RENDER_FAILED, "命令图片渲染失败: " + detail, cause);
    }
}
