package com.nnm.bot.warframe.constant;

import java.util.Arrays;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/** 资料视图的群聊语法。示例也用于 MCP 目录，命令触发词始终采用当前群的配置。 */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum WarframeCatalogSection {
    RESOLVE_ENTITY("识别", "充沛"), SEARCH_ITEMS("搜索", "Nukor"), GET_WEAPON("武器", "赤毒努寇微波枪"), GET_WARFRAME("战甲", "小丑"),
    GET_MOD("MOD", "弱点吸引"), GET_ARCANE("赋能", "热学"), GET_DROP_SOURCES("掉落", "弱点吸引"), GET_SOURCE_DROPS("掉落表", "溺亡帮空飞翼"),
    GET_BLUEPRINT("蓝图", "小丑"), COMPARE_WEAPONS("对比", "Nukor | Kuva Nukor");

    private final String label;
    private final String sample;

    /** 只识别独立的分类词，不能把物品名开头的「赋能」等字样拆掉。 */
    public static WarframeCatalogSection fromLabel(String token) {
        return Arrays.stream(values()).filter(section -> section.label.equalsIgnoreCase(token)).findFirst()
            .orElse(null);
    }

    /** 生成可直接使用的群命令，默认身份查询无需分类前缀。 */
    public String example(String trigger) {
        return "「" + trigger + " " + (this == RESOLVE_ENTITY ? "" : label + " ") + sample + "」";
    }
}
