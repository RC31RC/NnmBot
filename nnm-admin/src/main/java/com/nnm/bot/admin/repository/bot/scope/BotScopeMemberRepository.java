package com.nnm.bot.admin.repository.bot.scope;

import java.util.Optional;
import com.nnm.bot.admin.pojo.entity.bot.scope.BotScopeMember;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** 查询平台作用域内同步的群成员身份与状态。 */
public interface BotScopeMemberRepository extends JpaRepository<BotScopeMember, Long> {

    /**
     * 按作用域标识查找机器人作用域成员，并按成员角色升序、平台用户标识升序排序。
     *
     * @param scopeId 作用域标识
     * @return 匹配到的机器人作用域成员列表
     */
    List<BotScopeMember> findAllByScopeIdOrderByMemberRoleAscPlatformUserIdAsc(Long scopeId);

    /**
     * 按作用域标识统计机器人作用域成员。
     *
     * @param scopeId 作用域标识
     * @return 符合条件的记录条数
     */
    long countByScopeId(Long scopeId);

    /**
     * 按作用域标识删除机器人作用域成员。
     *
     * @param scopeId 作用域标识
     */
    void deleteAllByScopeId(Long scopeId);

    /**
     * 按作用域标识与平台用户标识查找机器人作用域成员。
     *
     * @param scopeId 作用域标识
     * @param platformUserId 平台用户标识
     * @return 匹配到的结果，找不到时为空
     */
    Optional<BotScopeMember> findByScopeIdAndPlatformUserId(Long scopeId, String platformUserId);
}
