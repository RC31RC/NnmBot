package com.nnm.bot.warframe.runtime.constant;

import com.nnm.bot.warframe.persistent.official.constant.WarframeMarketItemTags;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/** 以市场目录标签归类商品，装备主体与零件分开比较。 */
public enum WarframeRankingCategory {
    OVERVIEW("综合"), WARFRAME("战甲", "甲"), WEAPON("武器"), PRIME_WEAPON("武器P"), PRIMARY("主武器"), SECONDARY("副武器"),
    MELEE("近战"), MOD("MOD"), PRIME_MOD("P卡"), ARCANE("赋能"), RELIC("遗物"), COMPONENT("部件"), COMPANION("同伴"),
    APPEARANCE("外观"), MATERIAL("材料"), OTHER("其他"), RIVEN("紫卡"), RIVEN_RIFLE("步枪"), RIVEN_SHOTGUN("霰弹", "霰弹枪"),
    RIVEN_PISTOL("手枪"), RIVEN_MELEE("近战紫卡"), RIVEN_ARCHGUN("空战", "空战枪");

    private static final String SET_TAG = "set";
    private static final String PRIME_TAG = "prime";
    /** 综合图依次列出六类物品的最高排名。 */
    public static final List<WarframeRankingCategory> OVERVIEW_GROUPS =
        List.of(WARFRAME, WEAPON, PRIME_WEAPON, ARCANE, PRIME_MOD, MOD);
    /** 武器商品按槽位或 Prime 标签继续筛选，和紫卡挂牌分类分开。 */
    public static final List<WarframeRankingCategory> WEAPON_GROUPS =
        List.of(WEAPON, PRIME_WEAPON, PRIMARY, SECONDARY, MELEE);

    private final String label;
    private final List<String> aliases;

    /** 定义显示分类。 */
    WarframeRankingCategory(String label, String... aliases) {
        this.label = label;
        this.aliases = List.of(aliases);
    }

    /** @return 群聊使用的分类名称。 */
    public String label() {
        return label;
    }

    /** 按钮文案同时作为命令参数，紫卡子榜须明确区分普通武器。 */
    public String buttonLabel() {
        return riven() && !label.endsWith("紫卡") ? label + "紫卡" : label;
    }

    /** @return 模板与受管徽记共用的分类键。 */
    public String templateKey() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    /** @return 识别分类名，英文 MOD 不区分大小写。 */
    public static Optional<WarframeRankingCategory> fromLabel(String label) {
        String category = label.toUpperCase(Locale.ROOT);
        return Arrays.stream(values()).filter(candidate -> candidate.label.equalsIgnoreCase(category)
            || candidate.aliases.stream().anyMatch(alias -> alias.equalsIgnoreCase(category))).findFirst();
    }

    /** @return 可写在命令中的分类标签及其别名。 */
    public List<String> keywords() {
        return Stream.concat(Stream.of(label), aliases.stream()).toList();
    }

    /** @return 是否访问紫卡挂牌样本。 */
    public boolean riven() {
        return switch (this) {
            case RIVEN, RIVEN_RIFLE, RIVEN_SHOTGUN, RIVEN_PISTOL, RIVEN_MELEE, RIVEN_ARCHGUN -> true;
            default -> false;
        };
    }

    /** 按紫卡实际类别入榜，组合枪和组合近战分别归入手枪和近战榜。 */
    public boolean includesRiven(WarframeRivenStatType type) {
        return switch (this) {
            case RIVEN -> true;
            case RIVEN_RIFLE -> type == WarframeRivenStatType.RIFLE;
            case RIVEN_SHOTGUN -> type == WarframeRivenStatType.SHOTGUN;
            case RIVEN_PISTOL -> type == WarframeRivenStatType.PISTOL || type == WarframeRivenStatType.KITGUN;
            case RIVEN_MELEE -> type == WarframeRivenStatType.MELEE || type == WarframeRivenStatType.ZAW;
            case RIVEN_ARCHGUN -> type == WarframeRivenStatType.ARCHGUN;
            default -> false;
        };
    }

    /** 依据已采纳市场目录的标签给每个普通商品确定一个主分类。 */
    public static WarframeRankingCategory classify(Set<String> tags) {
        if (tags.contains(WarframeMarketItemTags.ARCANE_TAG))
            return ARCANE;
        if (tags.contains(WarframeMarketItemTags.MOD_TAG))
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
    public boolean includes(WarframeRankingCategory category, Set<String> tags, boolean primedMod) {
        return switch (this) {
            case OVERVIEW -> true;
            case PRIME_WEAPON -> category == WEAPON && tags.contains(PRIME_TAG);
            case WEAPON -> category == WEAPON && !tags.contains(PRIME_TAG);
            case PRIME_MOD -> category == MOD && primedMod;
            case MOD -> category == MOD && !primedMod;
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
