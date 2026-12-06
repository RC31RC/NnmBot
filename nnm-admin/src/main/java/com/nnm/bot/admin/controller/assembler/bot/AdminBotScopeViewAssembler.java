package com.nnm.bot.admin.controller.assembler.bot;

import com.nnm.bot.admin.pojo.dto.bot.scope.BotScopeDTO;
import com.nnm.bot.admin.pojo.dto.bot.scope.BotScopeDiscoveryDTO;
import com.nnm.bot.admin.pojo.dto.bot.scope.BotScopeDiscoveryMemberDTO;
import com.nnm.bot.admin.pojo.dto.bot.scope.BotScopeDiscoveryScopeDTO;
import com.nnm.bot.admin.pojo.dto.bot.scope.BotScopeMemberDTO;
import com.nnm.bot.admin.pojo.vo.bot.scope.BotScopeDiscoveryMemberVO;
import com.nnm.bot.admin.pojo.vo.bot.scope.BotScopeDiscoveryScopeVO;
import com.nnm.bot.admin.pojo.vo.bot.scope.BotScopeDiscoveryVO;
import com.nnm.bot.admin.pojo.vo.bot.scope.BotScopeMemberVO;
import com.nnm.bot.admin.pojo.vo.bot.scope.BotScopeVO;
import java.util.List;

/** 在 HTTP 展示边界转换数据，保持服务传输合同独立。 */
public final class AdminBotScopeViewAssembler {
    /** 此类型通过静态成员使用，无需创建实例。 */
    private AdminBotScopeViewAssembler() {}

    /**
     * 将当前数据转换为机器人作用域VO。
     *
     * @param botScope 机器人作用域
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    public static BotScopeVO toBotScopeVO(BotScopeDTO botScope) {
        if (botScope == null)
            return null;
        return new BotScopeVO(botScope.id(), botScope.platform(), botScope.scopeType(), botScope.scopeKey(),
            botScope.botInstanceId(), botScope.instanceId(), botScope.displayName(), botScope.enabled(),
            botScope.memberCount());
    }

    /**
     * 将当前数据转换为机器人作用域VO。
     *
     * @param values 值集合
     * @return 匹配到的机器人作用域VO列表
     */
    public static List<BotScopeVO> toBotScopeVO(List<BotScopeDTO> values) {
        return values.stream().map(AdminBotScopeViewAssembler::toBotScopeVO).toList();
    }

    /**
     * 将当前数据转换为机器人作用域发现VO。
     *
     * @param botScopeDiscovery 机器人作用域发现
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    public static BotScopeDiscoveryVO toBotScopeDiscoveryVO(BotScopeDiscoveryDTO botScopeDiscovery) {
        if (botScopeDiscovery == null)
            return null;
        return new BotScopeDiscoveryVO(botScopeDiscovery.botInstanceId(), botScopeDiscovery.instanceId(),
            botScopeDiscovery.displayName(), botScopeDiscovery.platform(), botScopeDiscovery.runtimeStatus(),
            botScopeDiscovery.supported(), botScopeDiscovery.message(),
            botScopeDiscovery.scopes() == null ? null : botScopeDiscovery.scopes().stream()
                .map(AdminBotScopeViewAssembler::toBotScopeDiscoveryScopeVO).toList());
    }

    /**
     * 将当前数据转换为机器人作用域发现VO。
     *
     * @param values 值集合
     * @return 匹配到的机器人作用域发现VO列表
     */
    public static List<BotScopeDiscoveryVO> toBotScopeDiscoveryVO(List<BotScopeDiscoveryDTO> values) {
        return values.stream().map(AdminBotScopeViewAssembler::toBotScopeDiscoveryVO).toList();
    }

    /**
     * 将当前数据转换为机器人作用域发现成员VO。
     *
     * @param botScopeDiscoveryMember 机器人作用域发现成员
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    public static BotScopeDiscoveryMemberVO
        toBotScopeDiscoveryMemberVO(BotScopeDiscoveryMemberDTO botScopeDiscoveryMember) {
        if (botScopeDiscoveryMember == null)
            return null;
        return new BotScopeDiscoveryMemberVO(botScopeDiscoveryMember.platformUserId(),
            botScopeDiscoveryMember.displayName(), botScopeDiscoveryMember.memberRole());
    }

    /**
     * 将当前数据转换为机器人作用域发现作用域VO。
     *
     * @param botScopeDiscoveryScope 机器人作用域发现作用域
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    public static BotScopeDiscoveryScopeVO
        toBotScopeDiscoveryScopeVO(BotScopeDiscoveryScopeDTO botScopeDiscoveryScope) {
        if (botScopeDiscoveryScope == null)
            return null;
        return new BotScopeDiscoveryScopeVO(botScopeDiscoveryScope.scopeType(), botScopeDiscoveryScope.scopeKey(),
            botScopeDiscoveryScope.displayName(), botScopeDiscoveryScope.memberCount(), botScopeDiscoveryScope.added(),
            botScopeDiscoveryScope.scopeId(),
            botScopeDiscoveryScope.members() == null ? null : botScopeDiscoveryScope.members().stream()
                .map(AdminBotScopeViewAssembler::toBotScopeDiscoveryMemberVO).toList(),
            botScopeDiscoveryScope.membersComplete());
    }

    /**
     * 将当前数据转换为机器人作用域成员VO。
     *
     * @param botScopeMember 机器人作用域成员
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    public static BotScopeMemberVO toBotScopeMemberVO(BotScopeMemberDTO botScopeMember) {
        if (botScopeMember == null)
            return null;
        return new BotScopeMemberVO(botScopeMember.id(), botScopeMember.userId(), botScopeMember.platformUserId(),
            botScopeMember.memberRole(), botScopeMember.enabled());
    }

    /**
     * 将当前数据转换为机器人作用域成员VO。
     *
     * @param values 值集合
     * @return 匹配到的机器人作用域成员VO列表
     */
    public static List<BotScopeMemberVO> toBotScopeMemberVO(List<BotScopeMemberDTO> values) {
        return values.stream().map(AdminBotScopeViewAssembler::toBotScopeMemberVO).toList();
    }

}
