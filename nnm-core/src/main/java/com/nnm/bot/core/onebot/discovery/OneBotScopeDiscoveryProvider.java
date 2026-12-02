package com.nnm.bot.core.onebot.discovery;

import cn.hutool.core.util.StrUtil;

import com.mikuac.shiro.core.Bot;
import com.mikuac.shiro.core.BotContainer;
import com.mikuac.shiro.dto.action.common.ActionList;
import com.mikuac.shiro.dto.action.response.GroupInfoResp;
import com.mikuac.shiro.dto.action.response.GroupMemberInfoResp;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.core.channel.model.BotDiscoveredMember;
import com.nnm.bot.core.channel.model.BotDiscoveredScope;
import com.nnm.bot.core.channel.model.BotChannelInstanceRecord;
import com.nnm.bot.core.channel.model.BotScopeDiscoveryResult;
import com.nnm.bot.core.channel.model.BotMemberQueryResult;
import com.nnm.bot.core.channel.port.BotGroupMemberQueryProvider;
import com.nnm.bot.core.onebot.constant.OneBotErrorCode;
import com.nnm.bot.core.onebot.constant.OneBotProtocolConstants.ResponseStatus;
import com.nnm.bot.core.channel.port.BotLocalScopeDiscoveryProvider;
import com.nnm.bot.core.channel.constant.BotPlatform;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.ObjectProvider;
import com.nnm.bot.core.channel.runtime.ClusterScopeDiscovery;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * OneBot 群组发现。仅查询在线 Bot，不会自动创建作用域或系统用户。
 */
@Component
@Slf4j
public class OneBotScopeDiscoveryProvider implements BotLocalScopeDiscoveryProvider, BotGroupMemberQueryProvider {

    @Resource
    private BotContainer botContainer;
    @Resource
    private ObjectProvider<ClusterScopeDiscovery> clusterProvider;

    @Override
    public BotPlatform platform() {
        return BotPlatform.ONEBOT;
    }

    @Override
    public BotScopeDiscoveryResult discover(BotChannelInstanceRecord instance) {
        ClusterScopeDiscovery cluster = clusterProvider.getObject();
        return cluster.discover(instance);
    }

    public BotScopeDiscoveryResult discoverLocal(String botAccountId) {
        long accountId;
        try {
            accountId = Long.parseLong(botAccountId);
        } catch (NumberFormatException exception) {
            throw new BusinessException(OneBotErrorCode.DISCOVERY_ACCOUNT_INVALID, exception);
        }
        Bot bot = botContainer.robots.get(accountId);
        if (bot == null)
            return BotScopeDiscoveryResult.unsupported("机器人当前未连接");

        ActionList<GroupInfoResp> response;
        try {
            response = bot.getGroupList();
        } catch (RuntimeException exception) {
            throw new BusinessException(OneBotErrorCode.DISCOVERY_FAILED, exception);
        }
        if (response == null || response.getData() == null)
            return BotScopeDiscoveryResult.unsupported("OneBot 未返回群组列表");

        List<BotDiscoveredScope> scopes = response.getData().stream().filter(Objects::nonNull)
            .filter(group -> group.getGroupId() != null).map(group -> {
                BotMemberQueryResult members = loadMembers(bot, group.getGroupId(), false);
                return new BotDiscoveredScope("GROUP", String.valueOf(group.getGroupId()),
                    firstText(group.getGroupName(), group.getGroupMemo()), group.getMemberCount(), members.members(),
                    members.complete());
            }).toList();
        return new BotScopeDiscoveryResult(true, null, scopes);
    }

    @Override
    public BotMemberQueryResult query(BotChannelInstanceRecord instance, String scopeKey) {
        long accountId;
        long groupId;
        try {
            accountId = Long.parseLong(instance.botAccountId());
            groupId = Long.parseLong(scopeKey);
        } catch (NumberFormatException exception) {
            log.warn("OneBot 群成员查询标识无效，groupId={}", scopeKey, exception);
            return new BotMemberQueryResult(List.of(), false);
        }
        Bot bot = botContainer.robots.get(accountId);
        return bot == null ? new BotMemberQueryResult(List.of(), false) : loadMembers(bot, groupId, true);
    }

    private BotMemberQueryResult loadMembers(Bot bot, long groupId, boolean fresh) {
        ActionList<GroupMemberInfoResp> response;
        try {
            response = bot.getGroupMemberList(groupId, fresh);
        } catch (RuntimeException exception) {
            // SDK 查询失败时保住已得到的群列表，成员同步不得使用这一份空结果做删除。
            log.warn("OneBot 群成员查询失败，跳过本次成员清理: groupId={}", groupId, exception);
            return new BotMemberQueryResult(List.of(), false);
        }
        if (response == null || response.getData() == null
            || response.getRetCode() != null && response.getRetCode() != 0
            || StrUtil.isNotBlank(response.getStatus()) && !ResponseStatus.fromCode(response.getStatus()).isSuccess()) {
            return new BotMemberQueryResult(List.of(), false);
        }

        List<BotDiscoveredMember> members = response.getData().stream().filter(Objects::nonNull)
            .filter(member -> member.getUserId() != null && member.getUserId() > 0)
            .filter(member -> member.getGroupId() == null || member.getGroupId() == groupId)
            .map(member -> new BotDiscoveredMember(String.valueOf(member.getUserId()),
                firstText(member.getCard(), member.getNickname()), normalizeRole(member.getRole())))
            .toList();
        // 空名单或缺失成功回执时无法确认整个群已离开，保留已有成员。
        boolean complete = Integer.valueOf(0).equals(response.getRetCode())
            && ResponseStatus.fromCode(response.getStatus()).isSuccess() && !members.isEmpty()
            && members.size() == response.getData().size()
            && members.stream().map(BotDiscoveredMember::platformUserId).distinct().count() == members.size();
        return new BotMemberQueryResult(members, complete);
    }

    private String normalizeRole(String role) {
        return switch (StrUtil.emptyIfNull(role).toLowerCase(Locale.ROOT)) {
            case "owner" -> "OWNER";
            case "admin" -> "ADMIN";
            default -> "MEMBER";
        };
    }

    private String firstText(String first, String second) {
        return StrUtil.blankToDefault(first, StrUtil.blankToDefault(second, null));
    }
}
