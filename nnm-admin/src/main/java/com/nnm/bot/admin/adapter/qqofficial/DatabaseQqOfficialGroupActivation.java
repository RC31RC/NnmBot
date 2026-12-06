package com.nnm.bot.admin.adapter.qqofficial;

import cn.hutool.core.util.StrUtil;
import com.nnm.bot.admin.constant.bot.BotManagementErrorCode;
import com.nnm.bot.admin.pojo.entity.bot.channel.BotChannelInstance;
import com.nnm.bot.admin.repository.bot.channel.BotChannelInstanceRepository;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.channel.topology.BotTopologyInvalidator;
import com.nnm.bot.core.group.domain.BotGroup;
import com.nnm.bot.core.group.domain.BotGroupBot;
import com.nnm.bot.core.group.repository.BotGroupBotRepository;
import com.nnm.bot.core.group.repository.BotGroupRepository;
import com.nnm.bot.core.qqofficial.message.inbound.QqOfficialGroupActivation;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 将 QQ 官方消息中已知的 OpenID 写入后台预先创建并授权的逻辑群组。 */
@Service
public class DatabaseQqOfficialGroupActivation implements QqOfficialGroupActivation {

    @Resource
    private BotGroupRepository groups;
    @Resource
    private BotGroupBotRepository bindings;
    @Resource
    private BotChannelInstanceRepository instances;
    @Resource
    private BotTopologyInvalidator topology;

    /**
     * 处理 QQ 官方机器人收到群消息时的群身份激活。
     *
     * @param appId AppID
     * @param groupNumber 群号
     * @param groupOpenid 组OpenID
     * @return {@code activate}文本
     */
    @Override
    @Transactional
    public String activate(String appId, String groupNumber, String groupOpenid) {
        if (StrUtil.isBlank(groupOpenid) || groupOpenid.length() > 160) {
            return BotManagementErrorCode.GROUP_OPENID_INVALID.getMessage();
        }
        // 与后台绑定、解绑和群号修改使用同一写锁，避免重复激活或写回已解绑的 OpenID。
        groups.lockTopology();
        BotGroup group = groups.findByOneBotGroupId(groupNumber).filter(BotGroup::isEnabled).orElse(null);
        BotChannelInstance instance = instances.findByPlatformAndBotAccountId(BotPlatform.QQ_OFFICIAL, appId)
            .flatMap(candidate -> instances.findLockedById(candidate.getId()))
            .filter(candidate -> candidate.isEnabled() && appId.equals(candidate.getBotAccountId())).orElse(null);
        if (group == null || instance == null || bindings
            .findByGroup_IdAndBotInstanceId(group.getId(), instance.getId()).filter(BotGroupBot::isEnabled).isEmpty()) {
            return BotManagementErrorCode.GROUP_ACTIVATION_UNASSIGNED.getMessage();
        }
        if (groupOpenid.equals(group.conversationKey(BotPlatform.QQ_OFFICIAL, instance.getId()))) {
            return "当前群组已激活";
        }
        if (StrUtil.isNotBlank(group.getQqOfficialGroupOpenid()) || groups
            .findByQqOfficialBotInstanceIdAndQqOfficialGroupOpenid(instance.getId(), groupOpenid).isPresent()) {
            return BotManagementErrorCode.GROUP_SCOPE_ALREADY_BOUND.getMessage();
        }
        group.setQqOfficialBotInstanceId(instance.getId());
        group.setQqOfficialGroupOpenid(groupOpenid);
        topology.invalidateAfterCommit();
        return "群组激活成功";
    }
}
