package com.nnm.bot.warframe.persistent.curated.constant;

import java.util.Arrays;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 融合配方中的武器适用范围，代码与社区数据表和管理端一致。 */
@Getter
@RequiredArgsConstructor
public enum WarframeRivenSpliceFamily {
    ANY("any"), GUN("gun"), MELEE("melee");

    private final String code;

    /** @param code 配方范围；@return 是否为登记的范围。 */
    public static boolean supports(String code) {
        return Arrays.stream(values()).anyMatch(family -> family.code.equals(code));
    }
}
