package com.nnm.bot.core.group.service.impl;

import com.nnm.bot.core.group.domain.BotGroupBot;
import com.nnm.bot.core.group.repository.BotGroupBotRepository;
import com.nnm.bot.core.group.service.BotGroupBindingService;
import jakarta.annotation.Resource;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/** 群与机器人实例的绑定关系，写入复用调用方事务。 */
@Service
public class BotGroupBindingServiceImpl implements BotGroupBindingService {
    /** 群与机器人实例的绑定关系。 */
    @Resource
    private BotGroupBotRepository botGroupBotRepository;

    /** {@inheritDoc} */
    @Override
    public Map<Long, List<BotGroupBot>> bindingsByGroup() {
        return botGroupBotRepository.findAllByOrderByPlatformAscIdAsc().stream()
            .collect(Collectors.groupingBy(BotGroupBot::getGroupId));
    }

    /** {@inheritDoc} */
    @Override
    public List<BotGroupBot> topologyBindings() {
        return botGroupBotRepository.findAll();
    }

    /** {@inheritDoc} */
    @Override
    public List<BotGroupBot> enabledBindings(Collection<Long> groupIds) {
        return botGroupBotRepository.findAllByGroup_IdInAndEnabledTrue(groupIds);
    }

    /** {@inheritDoc} */
    @Override
    public Optional<BotGroupBot> findInstanceBinding(Long groupId, Long instanceId) {
        return botGroupBotRepository.findByGroup_IdAndBotInstanceId(groupId, instanceId);
    }

    /** {@inheritDoc} */
    @Override
    public Optional<BotGroupBot> findBinding(Long bindingId) {
        return botGroupBotRepository.findById(bindingId);
    }

    /** {@inheritDoc} */
    @Override
    public boolean bindingExists(Long bindingId) {
        return botGroupBotRepository.existsById(bindingId);
    }

    /** {@inheritDoc} */
    @Override
    public boolean usesPlatform(Long groupId, String platform) {
        return botGroupBotRepository.existsByGroup_IdAndPlatform(groupId, platform);
    }

    /** {@inheritDoc} */
    @Override
    public boolean usesInstance(Long instanceId) {
        return botGroupBotRepository.existsByBotInstanceId(instanceId);
    }

    /** {@inheritDoc} */
    @Override
    public BotGroupBot saveBinding(BotGroupBot botGroupBot) {
        return botGroupBotRepository.save(botGroupBot);
    }

    /** {@inheritDoc} */
    @Override
    public void removeBinding(BotGroupBot botGroupBot) {
        botGroupBotRepository.delete(botGroupBot);
    }
}
