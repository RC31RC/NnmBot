package com.nnm.bot.admin.service.bot.channel.impl;

import com.nnm.bot.admin.repository.bot.channel.BotChannelInstanceRepository;
import com.nnm.bot.admin.security.BotCredentialCipher;
import com.nnm.bot.core.channel.model.BotChannelInstanceRecord;
import com.nnm.bot.core.channel.topology.BotTopologyLoader;
import com.nnm.bot.core.channel.topology.BotTopologySnapshot;
import com.nnm.bot.core.group.service.BotGroupBindingService;
import com.nnm.bot.core.group.service.BotGroupService;
import jakarta.annotation.Resource;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 从管理数据库读取并组装核心运行所需的渠道拓扑快照。 */
@Service
public class DatabaseBotTopologyLoader implements BotTopologyLoader {
    @Resource
    private BotChannelInstanceRepository botChannelInstanceRepository;
    @Resource
    private BotGroupService botGroupService;
    @Resource
    private BotGroupBindingService botGroupBindingService;
    @Resource
    private BotCredentialCipher botCredentialCipher;

    /**
     * 加载机器人拓扑快照。
     *
     * @return 机器人拓扑快照
     */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ, propagation = Propagation.REQUIRES_NEW)
    public BotTopologySnapshot load() {
        // 连接配置、群组和绑定来自同一数据库快照，避免刷新时拼出半新半旧的拓扑。
        Map<Long,
            BotChannelInstanceRecord> records = botChannelInstanceRepository.findAllByOrderByPlatformAscInstanceIdAsc()
                .stream().collect(Collectors.toMap(instance -> instance.getId(),
                    instance -> DatabaseBotChannelInstanceProvider.toRecord(instance, botCredentialCipher)));
        return BotTopologySnapshot.of(records, botGroupService.topologyGroups(),
            botGroupBindingService.topologyBindings());
    }
}
