package com.nnm.bot.warframe.runtime.constant;

import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;

/** 虚空商人按官方物品所属目录分组，声明顺序即卡片阅读顺序。 */
public enum WarframeTraderCategory {
    MOD("MOD"), WEAPON("武器"), APPEARANCE("外观"), DECORATION("装饰"), OTHER("其他");

    private final String label;

    WarframeTraderCategory(String label) {
        this.label = label;
    }

    /** @return 卡片上的分组标题。 */
    public String label() {
        return label;
    }

    /** 只认已核实的官方目录，单有翻译或类型不明确时保留在其他商品中。 */
    public static WarframeTraderCategory fromDomain(String domainCode) {
        return switch (WarframeOfficialDataDomain.fromCode(domainCode)) {
            case UPGRADE, MOD_SET -> MOD;
            case WEAPON, RAILJACK_WEAPON -> WEAPON;
            case SKIN, CUSTOMS -> APPEARANCE;
            case DECORATION -> DECORATION;
            default -> OTHER;
        };
    }
}
