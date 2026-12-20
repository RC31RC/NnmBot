package com.nnm.bot.warframe.runtime.constant;

import java.util.Arrays;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 玄骸武器元素加成的稳定输入代码与展示名称。 */
@Getter
@RequiredArgsConstructor
public enum WarframeValenceElement {
    IMPACT("冲击", "DT_IMPACT_COLOR"), HEAT("火焰", "DT_FIRE_COLOR"), COLD("冰冻", "DT_FREEZE_COLOR"),
    ELECTRICITY("电击", "DT_ELECTRICITY_COLOR"), TOXIN("毒素", "DT_POISON_COLOR"), MAGNETIC("磁力", "DT_MAGNETIC_COLOR"),
    RADIATION("辐射", "DT_RADIATION_COLOR");

    private final String label;
    private final String iconToken;

    /** @param code 前端元素代码；@return 可录入的元素或空。 */
    public static WarframeValenceElement find(String code) {
        return Arrays.stream(values()).filter(element -> element.name().equals(code)).findFirst().orElse(null);
    }
}
