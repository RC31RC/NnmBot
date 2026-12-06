package com.nnm.bot.core.channel.runtime;

import com.nnm.bot.core.channel.model.BotChannelInstanceRecord;
import com.nnm.bot.core.channel.model.BotChannelKey;
import com.nnm.bot.core.channel.topology.BotTopologyStore;
import com.nnm.bot.core.channel.topology.BotTopologySnapshot;
import com.nnm.bot.core.group.domain.BotGroupBot;
import jakarta.annotation.Resource;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** 共享群组绑定构成连通分量，同一分量必须运行在同一节点。 */
@Component
public class BotConnectionAffinityResolver {
    @Resource
    private BotTopologyStore botTopologyStore;

    /**
     * 解析当前连接的所属组件或放置亲和性。
     *
     * @param records 记录集合
     * @return 按键组织的字符串映射
     */
    public Map<String, String> resolve(List<BotChannelInstanceRecord> records) {
        BotTopologySnapshot botTopologySnapshot = botTopologyStore.snapshot();
        return botTopologySnapshot.connectionGroups();
    }

    /**
     * 解析当前连接的所属组件或放置亲和性。
     *
     * @param records 记录集合
     * @param candidates 候选项
     * @return 按键组织的字符串映射
     */
    public Map<String, String> resolve(List<BotChannelInstanceRecord> records, List<BotGroupBot> candidates) {
        Set<Long> enabledGroups = botTopologyStore.snapshot().groups().values().stream()
            .filter(group -> group.enabled()).map(group -> group.id()).collect(Collectors.toSet());
        return resolve(records, candidates, enabledGroups);
    }

    /**
     * 解析当前连接的所属组件或放置亲和性。
     *
     * @param records 记录集合
     * @param candidates 候选项
     * @param enabledGroups 启用群组集合
     * @return 按键组织的字符串映射
     */
    public Map<String, String> resolve(List<BotChannelInstanceRecord> records, List<BotGroupBot> candidates,
        Set<Long> enabledGroups) {
        Map<Long, BotChannelInstanceRecord> indexed = new HashMap<>();
        BotTopologySnapshot snapshot = botTopologyStore.snapshot();
        records.forEach(record -> {
            Long id = snapshot.instanceIds().get(new BotChannelKey(record.platform(), record.botAccountId()));
            if (id != null)
                indexed.put(id, record);
        });
        return resolve(indexed, candidates, enabledGroups);
    }

    /**
     * 解析当前连接的所属组件或放置亲和性。
     *
     * @param records 记录集合
     * @param candidates 候选项
     * @param enabledGroups 启用群组集合
     * @return 按键组织的字符串映射
     */
    public Map<String, String> resolve(Map<Long, BotChannelInstanceRecord> records, List<BotGroupBot> candidates,
        Set<Long> enabledGroups) {
        return BotTopologySnapshot.connectionGroups(records, candidates, enabledGroups);
    }

    /**
     * 返回实例标识。
     *
     * @param records 记录集合
     * @param id 当前业务对象的唯一标识
     * @return 匹配到的结果，找不到时为空
     */
    public Optional<String> instanceId(List<BotChannelInstanceRecord> records, Long id) {
        return Optional.ofNullable(botTopologyStore.snapshot().instances().get(id))
            .map(BotChannelInstanceRecord::instanceId);
    }

}
