package com.nnm.bot.warframe.runtime.pojo.query.worldstate;

import java.time.Instant;
import java.util.Set;

/** 熔城任务补充范围。轮次来自官方世界状态，据点身份来自已采纳的赏金池。 */
public record WarframeFornaxRoundQuery(Instant activation, Instant expiry, Set<String> siteTags) {
    /** 同一轮次内采纳新奖池时，旧的据点集合不能随调用方变化。 */
    public WarframeFornaxRoundQuery {
        siteTags = Set.copyOf(siteTags);
    }
}
