package com.nnm.bot.core.plugin.response;

import com.nnm.bot.core.messaging.render.BotImageRenderer;
import com.nnm.bot.core.messaging.render.RenderedCommandImage;
import com.nnm.bot.core.plugin.api.CommandTemplateDTO;
import com.nnm.bot.core.plugin.constant.CommandTemplateScene;

import java.util.Map;
import java.util.Optional;

/**
 * 为特定命令提供最终图片缓存的扩展点。
 *
 * <p>
 * 返回空值表示当前命令不由该实现处理，响应分发器将直接调用渲染器。
 * </p>
 */
public interface CommandImageCache {

    /**
     * 处理支持的模板，缓存命中或并发合并时不重复截图。
     *
     * @param commandCode 注册命令编码
     * @param scene 本次回复的实际场景
     * @param template 模板
     * @param data 数据
     * @param botImageRenderer 渲染器
     * @return 匹配到的结果，找不到时为空
     */
    Optional<RenderedCommandImage> renderIfSupported(String commandCode, CommandTemplateScene scene,
        CommandTemplateDTO template, Map<String, Object> data, BotImageRenderer botImageRenderer);
}
