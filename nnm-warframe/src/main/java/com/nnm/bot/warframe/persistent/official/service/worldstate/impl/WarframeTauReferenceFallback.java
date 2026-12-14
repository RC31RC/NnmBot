package com.nnm.bot.warframe.persistent.official.service.worldstate.impl;

import com.nnm.bot.warframe.persistent.official.constant.WarframeReferenceType;

/** 熔城集团记录尚未发布时，关联已采纳的官方语言键。 */
final class WarframeTauReferenceFallback {
    private static final String FORNAX = "TauFornaxSyndicate";
    private static final String FORNAX_NAME = "/Lotus/Language/TauFornaxSyndicate/TauFornaxSyndicateName";

    /** 只提供待补充的集团名称引用。 */
    private WarframeTauReferenceFallback() {}

    /** 集团代码尚未入库时，优先查询已知的官方集团名称语言键。 */
    static String languageKey(WarframeReferenceType type, String reference) {
        return type == WarframeReferenceType.SYNDICATE && FORNAX.equalsIgnoreCase(reference) ? FORNAX_NAME : null;
    }

}
