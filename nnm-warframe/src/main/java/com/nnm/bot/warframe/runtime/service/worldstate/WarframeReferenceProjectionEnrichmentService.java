package com.nnm.bot.warframe.runtime.service.worldstate;

import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateCommandVO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO;
import java.util.Collection;
import java.util.List;

/** 统一解析世界状态引用，并补全管理端与命令共用的展示资料。 */
public interface WarframeReferenceProjectionEnrichmentService {
    /** 解析指定快照的公共命令，允许复用同一版本下已查库的资料。 */
    WarframeWorldStateCommandVO enrichCommand(WorldStateDTO state, WarframeWorldStateCommandVO raw, String code);

    /**
     * 结合已采纳静态资料补全运行时数据。
     *
     * @param output 需要补全或转换的输出数据。
     * @return 当前命令的标题、状态及展示条目。
     */
    WarframeWorldStateCommandVO enrich(WarframeWorldStateCommandVO output);

    /**
     * 结合已采纳静态资料补全运行时数据。
     *
     * @param output 需要补全或转换的输出数据。
     * @param commandCode 命令代码。
     * @return 当前命令的标题、状态及展示条目。
     */
    WarframeWorldStateCommandVO enrich(WarframeWorldStateCommandVO output, String commandCode);

    /**
     * 批量收集展示引用后统一解析，并将本地化结果补入各个命令投影。
     *
     * @param outputs 输出集合。
     * @return 当前命令的标题、状态及展示条目组成的列表。
     */
    List<WarframeWorldStateCommandVO> enrichAll(Collection<WarframeWorldStateCommandVO> outputs);

    /**
     * 批量补全展示资料，包括已解析的名称、图片及计价资料。
     *
     * @param outputs 各分区的原始业务投影。
     * @return 与入参顺序相同的完整展示投影。
     */
    List<WarframeWorldStateCommandVO> enrichForDisplay(List<WarframeWorldStateCommandVO> outputs);
}
