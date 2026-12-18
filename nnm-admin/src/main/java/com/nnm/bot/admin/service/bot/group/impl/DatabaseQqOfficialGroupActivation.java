package com.nnm.bot.admin.service.bot.group.impl;

import cn.hutool.core.util.StrUtil;
import com.nnm.bot.admin.constant.bot.BotManagementErrorCode;
import com.nnm.bot.admin.pojo.entity.bot.channel.BotChannelInstance;
import com.nnm.bot.admin.repository.bot.channel.BotChannelInstanceRepository;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.channel.topology.BotTopologyInvalidator;
import com.nnm.bot.core.group.domain.BotGroup;
import com.nnm.bot.core.group.domain.BotGroupBot;
import com.nnm.bot.core.group.service.BotGroupBindingService;
import com.nnm.bot.core.group.service.BotGroupService;
import com.nnm.bot.core.qqofficial.message.inbound.QqOfficialGroupActivation;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 将 QQ 官方消息中已知的 OpenID 写入后台预先创建并授权的逻辑群组。 */
@Service
public class DatabaseQqOfficialGroupActivation implements QqOfficialGroupActivation {

    @Resource
    private BotGroupService botGroupService;
    @Resource
    private BotGroupBindingService botGroupBindingService;
    @Resource
    private BotChannelInstanceRepository botChannelInstanceRepository;
    @Resource
    private BotTopologyInvalidator botTopologyInvalidator;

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
        botGroupService.lockTopology();
        BotGroup group = botGroupService.findByOneBotGroupId(groupNumber).filter(BotGroup::isEnabled).orElse(null);
        BotChannelInstance instance =
            botChannelInstanceRepository.findByPlatformAndBotAccountId(BotPlatform.QQ_OFFICIAL, appId)
                .flatMap(candidate -> botChannelInstanceRepository.findLockedById(candidate.getId()))
                .filter(candidate -> candidate.isEnabled() && appId.equals(candidate.getBotAccountId())).orElse(null);
        if (group == null || instance == null || botGroupBindingService
            .findInstanceBinding(group.getId(), instance.getId()).filter(BotGroupBot::isEnabled).isEmpty()) {
            return BotManagementErrorCode.GROUP_ACTIVATION_UNASSIGNED.getMessage();
        }
        if (groupOpenid.equals(group.conversationKey(BotPlatform.QQ_OFFICIAL, instance.getId()))) {
            return "当前群组已激活";
        }
        if (StrUtil.isNotBlank(group.getQqOfficialGroupOpenid()) || botGroupService
            .findOfficialGroup(instance.getId(), groupOpenid).isPresent()) {
            return BotManagementErrorCode.GROUP_SCOPE_ALREADY_BOUND.getMessage();
        }
        group.setQqOfficialBotInstanceId(instance.getId());
        group.setQqOfficialGroupOpenid(groupOpenid);
        botTopologyInvalidator.invalidateAfterCommit();
        return "群组激活成功";
    }
}
