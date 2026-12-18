package com.nnm.bot.warframe.persistent.official.service.worldstate;

import com.nnm.bot.warframe.persistent.official.pojo.dto.worldstate.WarframeBountySnapshotDTO;
import com.nnm.bot.warframe.persistent.official.pojo.query.worldstate.WarframeBountyReferenceQuery;
import java.util.Collection;
import java.util.Map;

/** 向动态赏金提供已确认的静态引用，不暴露底层索引。 */
public interface WarframeBountyReferenceService {
    /** 仅装载当前轮次需要的节点、挑战和候选池。 */
    WarframeBountySnapshotDTO current(WarframeBountyReferenceQuery warframeBountyReferenceQuery);

    /** 批量按语言键补齐可用的展示名称。 */
    Map<String, String> language(Collection<String> keys);
}
