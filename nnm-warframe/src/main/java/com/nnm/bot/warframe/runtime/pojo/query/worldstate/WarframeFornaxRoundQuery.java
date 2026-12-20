package com.nnm.bot.warframe.runtime.pojo.query.worldstate;

import java.time.Instant;
import java.util.Set;

/** 熔城任务补充范围。轮次来自官方世界状态，据点身份限定为熔城三个任务组。 */
public record WarframeFornaxRoundQuery(Instant activation, Instant expiry, Long seed, Set<String> siteTags) {
    /** 快照键中的据点集合不能随调用方变化。 */
    public WarframeFornaxRoundQuery {
        siteTags = Set.copyOf(siteTags);
    }
}
