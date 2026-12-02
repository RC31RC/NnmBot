package com.nnm.bot.core.jmcomic.constant;

import com.nnm.bot.core.plugin.constant.CommandTemplateScene;

/** JM 插件的业务图片场景。 */
public enum JmComicTemplateScene implements CommandTemplateScene {
    CATALOG("catalog", "章节目录");

    private final String code;
    private final String label;

    JmComicTemplateScene(String code, String label) {
        this.code = code;
        this.label = label;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public String label() {
        return label;
    }
}
