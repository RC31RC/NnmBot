package com.nnm.bot.admin.repository.bot.scope;

import java.util.Optional;
import com.nnm.bot.admin.pojo.entity.bot.scope.BotScope;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** 查询和维护机器人平台作用域配置。 */
public interface BotScopeRepository extends JpaRepository<BotScope, Long> {

    /**
     * 查找机器人作用域，并按平台升序、作用域类型升序、作用域键升序排序。
     *
     * @return 匹配到的机器人作用域列表
     */
    List<BotScope> findAllByOrderByPlatformAscScopeTypeAscScopeKeyAsc();

    /**
     * 按平台与作用域类型与作用域键与机器人实例标识查找机器人作用域。
     *
     * @param platform 平台
     * @param scopeType 作用域类型
     * @param scopeKey 作用域键
     * @param botInstanceId 机器人实例标识
     * @return 匹配到的结果，找不到时为空
     */
    Optional<BotScope> findByPlatformAndScopeTypeAndScopeKeyAndBotInstanceId(String platform, String scopeType,
        String scopeKey, Long botInstanceId);
}
