package com.nnm.bot.core.group.repository;

import com.nnm.bot.core.group.domain.BotGroupBot;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** 查询和维护逻辑群组到机器人实例的绑定。 */
public interface BotGroupBotRepository extends JpaRepository<BotGroupBot, Long> {

    List<BotGroupBot> findAllByGroup_IdOrderByPlatformAscIdAsc(Long groupId);

    List<BotGroupBot> findAllByGroup_IdInAndEnabledTrue(Collection<Long> groupIds);

    Optional<BotGroupBot> findByGroup_IdAndBotInstanceId(Long groupId, Long botInstanceId);

    boolean existsByGroup_IdAndPlatform(Long groupId, String platform);

    boolean existsByBotInstanceId(Long instanceId);

    void deleteAllByGroup_Id(Long groupId);
}
