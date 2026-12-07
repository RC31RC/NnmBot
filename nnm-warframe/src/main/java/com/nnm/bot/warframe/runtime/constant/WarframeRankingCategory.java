package com.nnm.bot.warframe.runtime.constant;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/** 以市场目录标签归类商品，装备主体与零件分开比较。 */
public enum WarframeRankingCategory {
    WARFRAME("战甲"),
    WEAPON("武器"),
    PRIMARY("主武器"),
    SECONDARY("副武器"),
    MELEE("近战"),
    MOD("MOD"),
    ARCANE("赋能"),
    RELIC("遗物"),
    COMPONENT("部件"),
    COMPANION("同伴"),
    APPEARANCE("外观"),
    MATERIAL("材料"),
    OTHER("其他"),
    RIVEN("紫卡");

    private static final String SET_TAG = "set";

    private final String label;

    /** 定义显示分类。 */
    WarframeRankingCategory(String label) {
        this.label = label;
    }

    /** @return 群聊使用的分类名称。 */
    public String label() {
        return label;
    }

    /** @return 识别分类名，英文 MOD 不区分大小写。 */
    public static Optional<WarframeRankingCategory> fromLabel(String label) {
        String category = label.toUpperCase(Locale.ROOT);
        return Arrays.stream(values()).filter(candidate -> candidate.label.equals(category)).findFirst();
    }

    /** 依据已采纳市场目录的标签给每个普通商品确定一个主分类。 */
    public static WarframeRankingCategory classify(Set<String> tags) {
        if (tags.contains("arcane_enhancement"))
            return ARCANE;
        if (tags.contains("mod"))
            return MOD;
        if (tags.contains("relic"))
            return RELIC;
        if (tags.contains("component") || tags.contains("blueprint"))
            return COMPONENT;
        if (tags.contains("skin") || tags.contains("scene") || tags.contains("emote") || tags.contains("arcane_helmet"))
            return APPEARANCE;
        if (tags.contains("weapon"))
            return WEAPON;
        if (tags.contains("warframe"))
            return WARFRAME;
        if (tags.contains("companion") || tags.contains("sentinel") || tags.contains("imprint"))
            return COMPANION;
        if (tags.contains("resource") || tags.contains("gem") || tags.contains("fish"))
            return MATERIAL;
        return OTHER;
    }

    /** 武器子榜沿用同一价格，仅按槽位标签限制商品。 */
    public boolean includes(WarframeRankingCategory category, Set<String> tags) {
        return switch (this) {
            case PRIMARY -> category == WEAPON && tags.contains("primary");
            case SECONDARY -> category == WEAPON && tags.contains("secondary");
            case MELEE -> category == WEAPON && tags.contains("melee");
            default -> this == category;
        };
    }

    /** 战甲和武器按整套成交统计，明确的部件商品仍参加部件榜。 */
    public boolean acceptsQuote(Set<String> tags) {
        return switch (this) {
            case WARFRAME, WEAPON -> tags.contains(SET_TAG);
            default -> true;
        };
    }
}
