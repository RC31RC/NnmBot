package com.nnm.bot.warframe.persistent.official.constant;

/** 普通虚空遗物的纪元名称及其游戏内中文称呼。 */
public enum WarframeRelicEra {
    LITH("Lith", "古纪"),
    MESO("Meso", "前纪"),
    NEO("Neo", "中纪"),
    AXI("Axi", "后纪");

    private final String english;
    private final String chinese;

    /** 关联同一纪元的中英文名称。 */
    WarframeRelicEra(String english, String chinese) {
        this.english = english;
        this.chinese = chinese;
    }

    /** @return 目录中的英文纪元名称。 */
    public String english() {
        return english;
    }

    /** @return 已采纳目录使用的中文纪元。 */
    public String chinese() {
        return chinese;
    }
}
