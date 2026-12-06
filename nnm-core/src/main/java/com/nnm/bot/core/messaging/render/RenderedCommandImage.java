package com.nnm.bot.core.messaging.render;

/** 一张完整命令位图，资源暂缺的版本可发送并在下一次查询重新渲染。 */
public record RenderedCommandImage(byte[] content, boolean assetsComplete) {
}
