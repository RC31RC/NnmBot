package com.nnm.bot.core.render;

/** 业务模块按已渲染的图片身份补充展示层，保留原始模板及业务数据。 */
public interface TemplateImageDecorator {
    /** 返回补充素材后的 HTML，不适用时原样返回。 */
    String decorate(String html);
}
