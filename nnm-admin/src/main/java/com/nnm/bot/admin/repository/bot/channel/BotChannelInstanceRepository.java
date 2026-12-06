package com.nnm.bot.admin.repository.bot.channel;

import com.nnm.bot.admin.pojo.entity.bot.channel.BotChannelInstance;
import com.nnm.bot.core.channel.constant.BotPlatform;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.util.List;
import java.util.Optional;

/** 查询持久化渠道账号配置及其连接实例身份。 */
public interface BotChannelInstanceRepository extends JpaRepository<BotChannelInstance, Long> {

    /**
     * 查找机器人渠道实例，并按平台升序、实例标识升序排序。
     *
     * @return 匹配到的机器人渠道实例列表
     */
    @EntityGraph(attributePaths = {"oneBotConfig", "qqOfficialConfig"})
    List<BotChannelInstance> findAllByOrderByPlatformAscInstanceIdAsc();

    /**
     * 按实例标识忽略大小写查找机器人渠道实例。
     *
     * @param instanceId 实例标识
     * @return 匹配到的结果，找不到时为空
     */
    @EntityGraph(attributePaths = {"oneBotConfig", "qqOfficialConfig"})
    Optional<BotChannelInstance> findByInstanceIdIgnoreCase(String instanceId);

    /**
     * 按平台与机器人账号标识查找机器人渠道实例。
     *
     * @param platform 平台
     * @param botAccountId 机器人账号标识
     * @return 匹配到的结果，找不到时为空
     */
    @EntityGraph(attributePaths = {"oneBotConfig", "qqOfficialConfig"})
    Optional<BotChannelInstance> findByPlatformAndBotAccountId(BotPlatform platform, String botAccountId);

    /** @param id 实例主键；@return 加写锁的实例，供群聊授权、删除及身份修改串行使用。 */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<BotChannelInstance> findLockedById(Long id);

}
