package com.nnm.bot.core.render.constant;

/** 渲染引擎选择策略。 */
public enum RenderEngineType {
    /** 按提供者顺序选择可用的渲染引擎。 */
    AUTO,
    /** 使用无头 Chromium 渲染。 */
    PLAYWRIGHT
}
