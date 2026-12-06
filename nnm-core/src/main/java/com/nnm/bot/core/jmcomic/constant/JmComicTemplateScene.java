package com.nnm.bot.core.jmcomic.constant;

import com.nnm.bot.core.plugin.constant.CommandTemplateScene;

/** JM 插件的业务图片场景。 */
public enum JmComicTemplateScene implements CommandTemplateScene {
    CATALOG("catalog", "章节目录");

    private final String code;
    private final String label;

    /**
     * 初始化JM模板场景持有的状态与依赖。
     *
     * @param code 协议或业务定义中的编码
     * @param label 标签
     */
    JmComicTemplateScene(String code, String label) {
        this.code = code;
        this.label = label;
    }

    /**
     * 提供稳定编码。
     *
     * @return 稳定编码
     */
    @Override
    public String code() {
        return code;
    }

    /**
     * 提供展示标签。
     *
     * @return 展示标签
     */
    @Override
    public String label() {
        return label;
    }
}
