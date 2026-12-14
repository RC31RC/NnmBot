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

    /** 在调用线程生成有大小上限的渲染快照。 */
    RenderInput snapshot(Map<String, Object> data);

    /**
     * 使用已冻结的展示数据渲染数据库 HTML。
     *
     * @param html 数据库中的模板
     * @param data 模板展示变量
     * @return 一张图片及其素材完整性
     */
    RenderedCommandImage renderHtml(String html, RenderInput data);
}
