package com.nnm.bot.core.plugin.constant;

/** 命令回复中可独立选择 HTML 模板的场景；各业务可以补充自己的枚举。 */
public interface CommandTemplateScene {

    /** @return 持久化及管理端共用的稳定场景编码 */
    String code();

    /** @return 管理端显示的场景名称 */
    String label();

    /** 多个命令共用的图片场景。 */
    enum Common implements CommandTemplateScene {
        USAGE("usage", "使用说明"), PRIMARY("primary", "主要数据");

        private final String code;
        private final String label;

        /**
         * 初始化公共持有的状态与依赖。
         *
         * @param code 协议或业务定义中的编码
         * @param label 标签
         */
        Common(String code, String label) {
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
}
