package com.nnm.bot.warframe.runtime.constant;

/** 周商品最后一次实际编辑的入口，由服务端识别。 */
public enum WeeklyShopSource {
    GITHUB("GitHub"), ADMIN("管理端"), GROUP("群内补录"), AGENT("Agent 补录");

    private final String label;

    /** 保存统一展示名称。 */
    WeeklyShopSource(String label) {
        this.label = label;
    }

    /** 商人页面和查询命令共用来源名。 */
    public String label() {
        return label;
    }
}
