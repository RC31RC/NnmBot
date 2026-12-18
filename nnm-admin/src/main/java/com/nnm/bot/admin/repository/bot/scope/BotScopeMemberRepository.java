package com.nnm.bot.admin.repository.bot.scope;

import com.nnm.bot.admin.pojo.dto.bot.scope.BotScopeMemberCountDTO;
import com.nnm.bot.admin.pojo.entity.bot.scope.BotScopeMember;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** 查询平台作用域内同步的群成员身份与状态。 */
public interface BotScopeMemberRepository extends JpaRepository<BotScopeMember, Long> {

    /**
     * 按作用域标识查找机器人作用域成员，并按成员角色升序、平台用户标识升序排序。
     *
     * @param scopeId 作用域标识
     * @return 匹配到的机器人作用域成员列表
     */
    List<BotScopeMember> findAllByScopeIdOrderByMemberRoleAscPlatformUserIdAsc(Long scopeId);

    /** 为作用域列表一次统计成员数，避免逐行执行计数。 */
    @Query("select m.scopeId, count(m) from BotScopeMember m group by m.scopeId")
    List<BotScopeMemberCountDTO> countMembersByScope();

    /**
     * 按作用域标识删除机器人作用域成员。
     *
     * @param scopeId 作用域标识
     */
    void deleteAllByScopeId(Long scopeId);
}
