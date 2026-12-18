package com.nnm.bot.core.group.service;

import com.nnm.bot.core.group.domain.BotGroup;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** 逻辑群目录、拓扑写锁与群组整体清理。 */
public interface BotGroupService {
    /** 按名称列出管理端群组。 */
    List<BotGroup> groupsByName();

    /** 读取拓扑快照需要的全部群组。 */
    List<BotGroup> topologyGroups();

    /** 按通知目标批量读取群组。 */
    List<BotGroup> findGroups(Collection<Long> groupIds);

    /** 按站内标识读取群组。 */
    Optional<BotGroup> findGroup(Long groupId);

    /** 检查订阅所属群是否仍然存在。 */
    boolean groupExists(Long groupId);

    /** 按真实群号查询逻辑群。 */
    Optional<BotGroup> findByOneBotGroupId(String groupNumber);

    /** 在当前事务锁定真实群号对应的成员身份写入范围。 */
    Optional<BotGroup> lockByOneBotGroupId(String groupNumber);

    /** 查询指定机器人身份下已登记的群。 */
    Optional<BotGroup> findOfficialGroup(Long instanceId, String openid);

    /** 检查实例是否仍持有官方渠道群标识。 */
    boolean usesOfficialInstance(Long instanceId);

    /** 检查主题是否仍被群引用。 */
    boolean usesTheme(long themeId);

    /** 按固定顺序锁定拓扑，锁随调用事务结束释放。 */
    List<BotGroup> lockTopology();

    /** 保存新建或更新的逻辑群。 */
    BotGroup saveGroup(BotGroup botGroup);

    /** 删除主题前先写出群组主题引用变更。 */
    void flushThemeChanges();

    /** 在群拓扑写锁内先锁成员并同步通知订阅方，再清理所有从属记录。 */
    void deleteGroup(long groupId);
}
