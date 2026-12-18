package com.nnm.bot.admin.service.bot.channel.impl;

import cn.hutool.core.util.ObjUtil;
import com.nnm.bot.admin.pojo.entity.bot.channel.BotChannelInstance;
import com.nnm.bot.admin.pojo.entity.bot.channel.OneBotChannelConfig;
import com.nnm.bot.admin.pojo.entity.bot.channel.QqOfficialChannelConfig;
import com.nnm.bot.admin.repository.bot.channel.BotChannelInstanceRepository;
import com.nnm.bot.admin.security.BotCredentialCipher;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.channel.model.BotChannelInstanceRecord;
import com.nnm.bot.core.channel.model.BotChannelKey;
import com.nnm.bot.core.channel.port.BotChannelInstanceIdentityResolver;
import com.nnm.bot.core.channel.port.BotChannelInstanceProvider;
import com.nnm.bot.core.channel.topology.BotTopologyStore;
import jakarta.annotation.Resource;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import org.springframework.stereotype.Service;

/** 从 bot_channel_instance 表向核心连接器提供配置。 */
@Service
public class DatabaseBotChannelInstanceProvider
    implements BotChannelInstanceProvider, BotChannelInstanceIdentityResolver {

    @Resource
    private BotTopologyStore botTopologyStore;

    @Resource
    private BotChannelInstanceRepository botChannelInstanceRepository;
    @Resource
    private BotCredentialCipher botCredentialCipher;

    /**
     * 按实例标识加载正常启动所需的机器人连接配置。
     *
     * @param instanceId 实例标识
     * @return 匹配到的结果，找不到时为空
     */
    @Override
    public Optional<BotChannelInstanceRecord> findForStart(String instanceId) {
        return botChannelInstanceRepository.findByInstanceIdIgnoreCase(instanceId)
            .map(instance -> toRecord(instance, botCredentialCipher));
    }

    /**
     * 读取当前范围内的所有机器人渠道实例记录。
     *
     * @return 匹配到的机器人渠道实例记录列表
     */
    @Override
    public List<BotChannelInstanceRecord> findAll() {
        return botTopologyStore.snapshot().instances().values().stream()
            .sorted(Comparator.comparing(BotChannelInstanceRecord::instanceId)).toList();
    }

    /**
     * 根据渠道与平台账号识别对应的机器人实例标识。
     *
     * @param platform 平台
     * @param botAccountId 机器人账号标识
     * @return 找到的值，缺少对应数据时为空
     */
    @Override
    public OptionalLong resolveId(BotPlatform platform, String botAccountId) {
        Long id = botTopologyStore.snapshot().instanceIds().get(new BotChannelKey(platform, botAccountId));
        return id == null ? OptionalLong.empty() : OptionalLong.of(id);
    }

    /**
     * 把数据库中的机器人渠道配置转换为启动时需要的连接记录。
     *
     * @param instance 实例
     * @param botCredentialCipher 机器人凭据加密器
     * @return 机器人渠道实例记录
     */
    static BotChannelInstanceRecord toRecord(BotChannelInstance instance, BotCredentialCipher botCredentialCipher) {
        OneBotChannelConfig oneBot = instance.getOneBotConfig();
        QqOfficialChannelConfig official = instance.getQqOfficialConfig();
        return new BotChannelInstanceRecord(instance.getPlatform(), instance.getInstanceId(),
            instance.getBotAccountId(), instance.isEnabled(), ObjUtil.isNull(oneBot) ? null : oneBot.getConnectionUrl(),
            ObjUtil.isNull(oneBot) ? null : botCredentialCipher.decrypt(oneBot.getAccessToken()),
            ObjUtil.isNull(official) ? null : official.getAppId(),
            ObjUtil.isNull(official) ? null : botCredentialCipher.decrypt(official.getClientSecret()),
            ObjUtil.isNull(official) ? null : official.getTokenUrl(),
            ObjUtil.isNull(official) ? null : official.getApiBaseUrl(),
            ObjUtil.isNull(official) ? null : official.getGatewayUrl(),
            durationFromSeconds(ObjUtil.isNull(oneBot) ? null : oneBot.getReconnectIntervalSeconds()),
            ObjUtil.isNull(official) ? 0L : official.getIntents(),
            durationFromSeconds(ObjUtil.isNull(official) ? null : official.getGatewayConnectTimeoutSeconds()),
            durationFromSeconds(ObjUtil.isNull(official) ? null : official.getReconnectDelaySeconds()));
    }

    /**
     * 将数据库保存的秒数转换为时长，缺少配置时保留空值。
     *
     * @param durationSeconds 时长秒数
     * @return 时长
     */
    private static Duration durationFromSeconds(Long durationSeconds) {
        return ObjUtil.isNull(durationSeconds) ? null : Duration.ofSeconds(durationSeconds);
    }
}
