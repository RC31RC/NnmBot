package com.nnm.bot.core.group.service;

import com.nnm.bot.core.group.domain.BotGroupBot;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** 群与机器人实例的绑定关系。 */
public interface BotGroupBindingService {
    /** 一次构建管理端群绑定分组，组内按平台与标识排序。 */
    Map<Long, List<BotGroupBot>> bindingsByGroup();

    /** 读取拓扑快照的全部绑定。 */
    List<BotGroupBot> topologyBindings();

    /** 查找一批目标群的可用绑定。 */
    List<BotGroupBot> enabledBindings(Collection<Long> groupIds);

    /** 按群和实例确定唯一绑定。 */
    Optional<BotGroupBot> findInstanceBinding(Long groupId, Long instanceId);

    /** 按标识查找绑定。 */
    Optional<BotGroupBot> findBinding(Long bindingId);

    /** 核对迁移审批对应的绑定是否存在。 */
    boolean bindingExists(Long bindingId);

    /** 检查群是否已绑定指定平台。 */
    boolean usesPlatform(Long groupId, String platform);

    /** 检查机器人实例是否仍有关联群。 */
    boolean usesInstance(Long instanceId);

    /** 保存绑定关系。 */
    BotGroupBot saveBinding(BotGroupBot botGroupBot);

    /** 移除已经核对所属群的绑定。 */
    void removeBinding(BotGroupBot botGroupBot);
}
