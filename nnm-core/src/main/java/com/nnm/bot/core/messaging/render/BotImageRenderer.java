package com.nnm.bot.core.messaging.render;

import java.util.Map;

/**
 * 命令层使用的图片渲染抽象。
 *
 * <p>
 * 核心模块只依赖这个接口，不直接依赖具体的 HTML、PDF 或浏览器渲染实现。
 * </p>
 */
public interface BotImageRenderer {

    /**
     * 渲染数据库 HTML。超长模板可按内容顺序返回多张图片。
     *
     * @param html 数据库中的模板
     * @param data 模板展示变量
     * @return 一张或多张按顺序发送的图片
     */
    RenderedCommandImage renderHtml(String html, Map<String, Object> data);
}
