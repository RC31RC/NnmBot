package com.nnm.bot.warframe.persistent.official.service.worldstate.impl;

import com.nnm.bot.warframe.persistent.official.constant.WarframeReferenceType;

/** 熔城集团和阵营记录尚未发布时，关联已采纳的官方语言键。 */
final class WarframeTauReferenceFallback {
    private static final String FORNAX = "TauFornaxSyndicate";
    private static final String FORNAX_NAME = "/Lotus/Language/TauFornaxSyndicate/TauFornaxSyndicateName";

    private static final String TAU_SENTIENT = "FC_TAU_SENTIENT";
    private static final String TAU_SENTIENT_NAME = "/Lotus/Language/Factions/Faction_TauSentientUC";

    /** 仅保存尚未发布的代码与语言键的关联。 */
    private WarframeTauReferenceFallback() {}

    /** 在对应代码簿缺失时按引用类型补语言键，译名仍从已采纳语言表查询。 */
    static String languageKey(WarframeReferenceType type, String reference) {
        return switch (type) {
            case SYNDICATE -> FORNAX.equalsIgnoreCase(reference) ? FORNAX_NAME : null;
            case FACTION -> TAU_SENTIENT.equalsIgnoreCase(reference) ? TAU_SENTIENT_NAME : null;
            default -> null;
        };
    }

}
