package com.nnm.bot.admin.service.bot.channel.impl;

import cn.hutool.core.text.CharSequenceUtil;
import cn.hutool.core.util.ObjUtil;
import com.nnm.bot.admin.constant.bot.BotManagementErrorCode;
import com.nnm.bot.admin.pojo.dto.bot.channel.BotChannelInstanceDTO;
import com.nnm.bot.admin.pojo.dto.bot.channel.OneBotAccountProbeDTO;
import com.nnm.bot.admin.pojo.dto.bot.channel.OneBotInstanceSaveDTO;
import com.nnm.bot.admin.pojo.dto.bot.channel.QqOfficialInstanceSaveDTO;
import com.nnm.bot.admin.pojo.entity.bot.channel.BotChannelInstance;
import com.nnm.bot.admin.pojo.entity.bot.channel.OneBotChannelConfig;
import com.nnm.bot.admin.pojo.entity.bot.channel.QqOfficialChannelConfig;
import com.nnm.bot.admin.pojo.query.bot.channel.OneBotAccountProbeQuery;
import com.nnm.bot.admin.repository.bot.channel.BotChannelInstanceRepository;
import com.nnm.bot.admin.repository.bot.role.BotRobotRoleInstanceRepository;
import com.nnm.bot.admin.security.BotCredentialCipher;
import com.nnm.bot.admin.service.bot.channel.BotChannelManagementService;
import com.nnm.bot.admin.service.bot.channel.BotChannelStatusService;
import com.nnm.bot.admin.service.system.OperationAuditService;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.channel.model.BotChannelSnapshot;
import com.nnm.bot.core.channel.runtime.BotChannelRuntimeManager;
import com.nnm.bot.core.channel.topology.BotTopologyInvalidator;
import com.nnm.bot.core.group.service.BotGroupBindingService;
import com.nnm.bot.core.group.service.BotGroupService;
import com.nnm.bot.core.onebot.connection.OneBotAccountProbe;
import com.nnm.bot.core.onebot.connection.OneBotAccountProbeException;
import jakarta.annotation.Resource;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 持久化渠道配置并协调运行时实例、拓扑和操作审计。 */
@Service
public class BotChannelManagementServiceImpl implements BotChannelManagementService {

    @Resource
    private BotChannelInstanceRepository botChannelInstanceRepository;
    /** 检查待删除实例是否仍提供群服务。 */
    @Resource
    private BotGroupBindingService botGroupBindingService;
    /** 检查实例是否仍绑定能力角色，避免删除后留下不可见的能力映射。 */
    @Resource
    private BotRobotRoleInstanceRepository botRobotRoleInstanceRepository;
    /** 群 OpenID 与 QQ 应用身份一起管理。 */
    @Resource
    private BotGroupService botGroupService;
    @Resource
    private BotChannelRuntimeManager botChannelRuntimeManager;
    @Resource
    private BotTopologyInvalidator botTopologyInvalidator;
    @Resource
    private OneBotAccountProbe oneBotAccountProbe;
    @Resource
    private BotCredentialCipher botCredentialCipher;
    @Resource
    private BotChannelStatusService botChannelStatusService;
    @Resource
    private OperationAuditService operationAuditService;

    /**
     * 返回符合当前条件的实例集合。
     *
     * @return 匹配到的机器人渠道实例DTO列表
     */
    @Override
    public List<BotChannelInstanceDTO> instances() {
        Map<String, BotChannelSnapshot> snapshots = botChannelStatusService.snapshots().stream()
            .collect(Collectors.toMap(BotChannelSnapshot::instanceId, snapshot -> snapshot));
        return botChannelInstanceRepository.findAllByOrderByPlatformAscInstanceIdAsc().stream()
            .map(instance -> toItem(instance, snapshots.get(instance.getInstanceId()))).toList();
    }

    /**
     * 创建OneBot。
     *
     * @param oneBotInstanceSave OneBot实例保存
     * @return 创建OneBot
     */
    @Override
    @Transactional
    public long createOneBot(OneBotInstanceSaveDTO oneBotInstanceSave) {
        botTopologyInvalidator.invalidateAfterCommit();
        requireUnique(null, oneBotInstanceSave.instanceId(), BotPlatform.ONEBOT, oneBotInstanceSave.botAccountId());
        BotChannelInstance instance = new BotChannelInstance();
        instance.setPlatform(BotPlatform.ONEBOT);
        applyCommon(instance, oneBotInstanceSave.instanceId(), oneBotInstanceSave.displayName(),
            oneBotInstanceSave.botAccountId(), oneBotInstanceSave.enabled());
        applyOneBot(instance, oneBotInstanceSave, true);
        botChannelInstanceRepository.save(instance);
        operationAuditService.record("BOT_INSTANCE_CREATE", "BOT_INSTANCE", instance.getId(),
            "创建 OneBot 实例 " + instance.getInstanceId());
        return instance.getId();
    }

    /**
     * 更新OneBot。
     *
     * @param id 目标机器人渠道管理的标识
     * @param oneBotInstanceSaveDTO 业务输入中的OneBot实例保存
     */
    @Override
    @Transactional
    public void updateOneBot(long id, OneBotInstanceSaveDTO oneBotInstanceSaveDTO) {
        botTopologyInvalidator.invalidateAfterCommit();
        BotChannelInstance instance = instance(id, BotPlatform.ONEBOT);
        String previousInstanceId = instance.getInstanceId();
        requireUnique(id, oneBotInstanceSaveDTO.instanceId(), BotPlatform.ONEBOT, oneBotInstanceSaveDTO.botAccountId());
        applyCommon(instance, oneBotInstanceSaveDTO.instanceId(), oneBotInstanceSaveDTO.displayName(),
            oneBotInstanceSaveDTO.botAccountId(), oneBotInstanceSaveDTO.enabled());
        applyOneBot(instance, oneBotInstanceSaveDTO, false);
        botChannelInstanceRepository.save(instance);
        botChannelRuntimeManager.remove(previousInstanceId);
        operationAuditService.record("BOT_INSTANCE_UPDATE", "BOT_INSTANCE", id,
            "修改 OneBot 实例 " + instance.getInstanceId());
    }

    /**
     * 创建QQ 官方。
     *
     * @param qqOfficialInstanceSave QQ 官方实例保存
     * @return 创建QQ 官方
     */
    @Override
    @Transactional
    public long createQqOfficial(QqOfficialInstanceSaveDTO qqOfficialInstanceSave) {
        botTopologyInvalidator.invalidateAfterCommit();
        BusinessAssert.notBlank(qqOfficialInstanceSave.clientSecret(), BotManagementErrorCode.QQ_SECRET_REQUIRED);
        requireUnique(null, qqOfficialInstanceSave.instanceId(), BotPlatform.QQ_OFFICIAL,
            qqOfficialInstanceSave.appId());
        BotChannelInstance instance = new BotChannelInstance();
        instance.setPlatform(BotPlatform.QQ_OFFICIAL);
        applyCommon(instance, qqOfficialInstanceSave.instanceId(), qqOfficialInstanceSave.displayName(),
            qqOfficialInstanceSave.appId(), qqOfficialInstanceSave.enabled());
        applyQqOfficial(instance, qqOfficialInstanceSave, true);
        botChannelInstanceRepository.save(instance);
        operationAuditService.record("BOT_INSTANCE_CREATE", "BOT_INSTANCE", instance.getId(),
            "创建 QQ 官方机器人实例 " + instance.getInstanceId());
        return instance.getId();
    }

    /**
     * 修改指定 QQ 官方机器人实例的接入配置。
     *
     * @param id 目标机器人渠道管理的标识
     * @param qqOfficialInstanceSaveDTO 业务输入中的QQ 官方实例保存
     */
    @Override
    @Transactional
    public void updateQqOfficial(long id, QqOfficialInstanceSaveDTO qqOfficialInstanceSaveDTO) {
        botTopologyInvalidator.invalidateAfterCommit();
        BotChannelInstance instance = lockedInstance(id);
        BusinessAssert.isTrue(instance.getPlatform() == BotPlatform.QQ_OFFICIAL,
            BotManagementErrorCode.INSTANCE_PLATFORM_MISMATCH);
        if (!instance.getBotAccountId().equals(CharSequenceUtil.trim(qqOfficialInstanceSaveDTO.appId()))) {
            requireNoGroupOpenid(id);
        }
        String previousInstanceId = instance.getInstanceId();
        requireUnique(id, qqOfficialInstanceSaveDTO.instanceId(), BotPlatform.QQ_OFFICIAL,
            qqOfficialInstanceSaveDTO.appId());
        applyCommon(instance, qqOfficialInstanceSaveDTO.instanceId(), qqOfficialInstanceSaveDTO.displayName(),
            qqOfficialInstanceSaveDTO.appId(), qqOfficialInstanceSaveDTO.enabled());
        applyQqOfficial(instance, qqOfficialInstanceSaveDTO, false);
        botChannelInstanceRepository.save(instance);
        botChannelRuntimeManager.remove(previousInstanceId);
        operationAuditService.record("BOT_INSTANCE_UPDATE", "BOT_INSTANCE", id,
            "修改 QQ 官方机器人实例 " + instance.getInstanceId());
    }

    /**
     * 删除机器人渠道管理。
     *
     * @param id 目标机器人渠道管理的标识
     */
    @Override
    @Transactional
    public void delete(long id) {
        botTopologyInvalidator.invalidateAfterCommit();
        BotChannelInstance instance = lockedInstance(id);
        BusinessAssert.isFalse(botRobotRoleInstanceRepository.existsByBotInstanceId(id),
            BotManagementErrorCode.INSTANCE_ROLE_BINDING_IN_USE);
        BusinessAssert.isFalse(botGroupBindingService.usesInstance(id),
            BotManagementErrorCode.INSTANCE_GROUP_BINDING_IN_USE);
        if (instance.getPlatform() == BotPlatform.QQ_OFFICIAL) {
            requireNoGroupOpenid(id);
        }
        botChannelRuntimeManager.remove(instance.getInstanceId());
        botChannelInstanceRepository.delete(instance);
        operationAuditService.record("BOT_INSTANCE_DELETE", "BOT_INSTANCE", id, "删除机器人实例 " + instance.getInstanceId());
    }

    /**
     * 返回{@code locked}实例。
     *
     * @param id 目标机器人渠道管理的标识
     * @return 机器人渠道实例
     */
    private BotChannelInstance lockedInstance(long id) {
        return botChannelInstanceRepository.findLockedById(id)
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.INSTANCE_NOT_FOUND));
    }

    /**
     * 校验必需的{@code No}组OpenID。
     *
     * @param instanceId 实例标识
     */
    private void requireNoGroupOpenid(long instanceId) {
        BusinessAssert.isFalse(botGroupService.usesOfficialInstance(instanceId),
            BotManagementErrorCode.INSTANCE_GROUP_OPENID_IN_USE);
    }

    /**
     * 启动机器人渠道管理。
     *
     * @param id 目标机器人渠道管理的标识
     */
    @Override
    public void start(long id) {
        BotChannelInstance instance = botChannelInstanceRepository.findById(id)
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.INSTANCE_NOT_FOUND));
        BusinessAssert.isTrue(instance.isEnabled(), BotManagementErrorCode.INSTANCE_DISABLED);
        try {
            botChannelRuntimeManager.start(instance.getInstanceId());
        } catch (BusinessException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            throw new BusinessException(BotManagementErrorCode.INSTANCE_START_FAILED, exception);
        }
        operationAuditService.record("BOT_INSTANCE_START", "BOT_INSTANCE", id, "启动机器人实例 " + instance.getInstanceId());
    }

    /**
     * 停止机器人渠道管理。
     *
     * @param id 目标机器人渠道管理的标识
     */
    @Override
    public void stop(long id) {
        BotChannelInstance instance = botChannelInstanceRepository.findById(id)
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.INSTANCE_NOT_FOUND));
        botChannelRuntimeManager.stop(instance.getInstanceId());
        operationAuditService.record("BOT_INSTANCE_STOP", "BOT_INSTANCE", id, "停止机器人实例 " + instance.getInstanceId());
    }

    /**
     * 探测OneBot。
     *
     * @param oneBotAccountProbeQuery OneBot账号探测查询
     * @return OneBot账号探测
     */
    @Override
    public OneBotAccountProbeDTO probeOneBot(OneBotAccountProbeQuery oneBotAccountProbeQuery) {
        String url = trimToNull(oneBotAccountProbeQuery.connectionUrl());
        String token = trimToNull(oneBotAccountProbeQuery.accessToken());
        if (ObjUtil.isNotNull(oneBotAccountProbeQuery.instanceId())) {
            BotChannelInstance instance = instance(oneBotAccountProbeQuery.instanceId(), BotPlatform.ONEBOT);
            OneBotChannelConfig oneBotChannelConfig = instance.getOneBotConfig();
            if (ObjUtil.isNull(url)) {
                url = oneBotChannelConfig.getConnectionUrl();
            }
            if (ObjUtil.isNull(token)) {
                token = botCredentialCipher.decrypt(oneBotChannelConfig.getAccessToken());
            }
        }
        BusinessAssert.notBlank(url, BotManagementErrorCode.ONEBOT_URL_REQUIRED);
        try {
            return new OneBotAccountProbeDTO(oneBotAccountProbe.probe(url, token));
        } catch (OneBotAccountProbeException exception) {
            throw new BusinessException(BotManagementErrorCode.ACCOUNT_PROBE_FAILED, exception);
        }
    }

    /**
     * 将当前数据转换为条目。
     *
     * @param instance 实例
     * @param botChannelSnapshot 机器人渠道快照
     * @return 机器人渠道实例
     */
    private BotChannelInstanceDTO toItem(BotChannelInstance instance, BotChannelSnapshot botChannelSnapshot) {
        OneBotChannelConfig oneBot = instance.getOneBotConfig();
        QqOfficialChannelConfig official = instance.getQqOfficialConfig();
        return new BotChannelInstanceDTO(instance.getId(), instance.getPlatform(), instance.getInstanceId(),
            instance.getDisplayName(), instance.getBotAccountId(), instance.isEnabled(),
            ObjUtil.isNull(oneBot) ? null : oneBot.getConnectionUrl(),
            ObjUtil.isNotNull(oneBot) && hasText(oneBot.getAccessToken()),
            ObjUtil.isNull(oneBot) ? null : oneBot.getReconnectIntervalSeconds(),
            ObjUtil.isNull(official) ? null : official.getAppId(),
            ObjUtil.isNotNull(official) && hasText(official.getClientSecret()),
            ObjUtil.isNull(official) ? null : official.getTokenUrl(),
            ObjUtil.isNull(official) ? null : official.getApiBaseUrl(),
            ObjUtil.isNull(official) ? null : official.getGatewayUrl(),
            ObjUtil.isNull(official) ? null : official.getIntents(),
            ObjUtil.isNull(official) ? null : official.getGatewayConnectTimeoutSeconds(),
            ObjUtil.isNull(official) ? null : official.getReconnectDelaySeconds(),
            ObjUtil.isNull(botChannelSnapshot) ? (instance.isEnabled() ? "STOPPED" : "DISABLED")
                : botChannelSnapshot.status().name(),
            ObjUtil.isNull(botChannelSnapshot) ? null : botChannelSnapshot.statusChangedAt(),
            ObjUtil.isNull(botChannelSnapshot) ? null : botChannelSnapshot.lastError(), instance.getCreatedAt(),
            instance.getUpdatedAt());
    }

    /**
     * 应用OneBot。
     *
     * @param instance 实例
     * @param oneBotInstanceSaveDTO 业务输入中的OneBot实例保存
     * @param create 创建
     */
    private void applyOneBot(BotChannelInstance instance, OneBotInstanceSaveDTO oneBotInstanceSaveDTO, boolean create) {
        OneBotChannelConfig config = instance.getOneBotConfig();
        if (ObjUtil.isNull(config)) {
            config = new OneBotChannelConfig();
            instance.setOneBotConfig(config);
        }
        config.setConnectionUrl(CharSequenceUtil.trim(oneBotInstanceSaveDTO.connectionUrl()));
        if (create || hasText(oneBotInstanceSaveDTO.accessToken())) {
            config.setAccessToken(botCredentialCipher.encrypt(trimToNull(oneBotInstanceSaveDTO.accessToken())));
        }
        config.setReconnectIntervalSeconds(oneBotInstanceSaveDTO.reconnectIntervalSeconds());
    }

    /**
     * 应用QQ 官方。
     *
     * @param instance 实例
     * @param qqOfficialInstanceSaveDTO 业务输入中的QQ 官方实例保存
     * @param create 创建
     */
    private void applyQqOfficial(BotChannelInstance instance, QqOfficialInstanceSaveDTO qqOfficialInstanceSaveDTO,
        boolean create) {
        QqOfficialChannelConfig qqOfficialChannelConfig = instance.getQqOfficialConfig();
        if (ObjUtil.isNull(qqOfficialChannelConfig)) {
            qqOfficialChannelConfig = new QqOfficialChannelConfig();
            instance.setQqOfficialConfig(qqOfficialChannelConfig);
        }
        qqOfficialChannelConfig.setAppId(CharSequenceUtil.trim(qqOfficialInstanceSaveDTO.appId()));
        if (create || hasText(qqOfficialInstanceSaveDTO.clientSecret())) {
            qqOfficialChannelConfig
                .setClientSecret(botCredentialCipher.encrypt(trimToNull(qqOfficialInstanceSaveDTO.clientSecret())));
        }
        qqOfficialChannelConfig.setTokenUrl(CharSequenceUtil.trim(qqOfficialInstanceSaveDTO.tokenUrl()));
        qqOfficialChannelConfig.setApiBaseUrl(CharSequenceUtil.trim(qqOfficialInstanceSaveDTO.apiBaseUrl()));
        qqOfficialChannelConfig.setGatewayUrl(trimToNull(qqOfficialInstanceSaveDTO.gatewayUrl()));
        qqOfficialChannelConfig.setIntents(qqOfficialInstanceSaveDTO.intents());
        qqOfficialChannelConfig
            .setGatewayConnectTimeoutSeconds(qqOfficialInstanceSaveDTO.gatewayConnectTimeoutSeconds());
        qqOfficialChannelConfig.setReconnectDelaySeconds(qqOfficialInstanceSaveDTO.reconnectDelaySeconds());
    }

    /**
     * 应用公共。
     *
     * @param instance 实例
     * @param instanceId 实例标识
     * @param displayName 展示名
     * @param botAccountId 机器人账号标识
     * @param enabled 启用
     */
    private void applyCommon(BotChannelInstance instance, String instanceId, String displayName, String botAccountId,
        boolean enabled) {
        instance.setInstanceId(CharSequenceUtil.trim(instanceId));
        instance.setDisplayName(CharSequenceUtil.trim(displayName));
        instance.setBotAccountId(CharSequenceUtil.trim(botAccountId));
        instance.setEnabled(enabled);
    }

    /**
     * 校验必需的{@code Unique}。
     *
     * @param currentId 当前标识
     * @param instanceId 实例标识
     * @param platform 平台
     * @param botAccountId 机器人账号标识
     */
    private void requireUnique(Long currentId, String instanceId, BotPlatform platform, String botAccountId) {
        botChannelInstanceRepository.findByInstanceIdIgnoreCase(CharSequenceUtil.trim(instanceId))
            .filter(existing -> !existing.getId().equals(currentId)).ifPresent(existing -> {
                throw new BusinessException(BotManagementErrorCode.INSTANCE_ID_CONFLICT);
            });
        botChannelInstanceRepository.findByPlatformAndBotAccountId(platform, CharSequenceUtil.trim(botAccountId))
            .filter(existing -> !existing.getId().equals(currentId)).ifPresent(existing -> {
                throw new BusinessException(BotManagementErrorCode.ACCOUNT_CONFLICT);
            });
    }

    /**
     * 返回实例。
     *
     * @param id 目标机器人渠道管理的标识
     * @param expectedPlatform 预期平台
     * @return 机器人渠道实例
     */
    private BotChannelInstance instance(long id, BotPlatform expectedPlatform) {
        BotChannelInstance instance = botChannelInstanceRepository.findById(id)
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.INSTANCE_NOT_FOUND));
        BusinessAssert.isTrue(instance.getPlatform() == expectedPlatform,
            BotManagementErrorCode.INSTANCE_PLATFORM_MISMATCH);
        return instance;
    }

    /**
     * 去除边界空白到空值。
     *
     * @param value 本次操作接收的值
     * @return 将空白值修剪并归一为空值文本
     */
    private static String trimToNull(String value) {
        return CharSequenceUtil.isBlank(value) ? null : CharSequenceUtil.trim(value);
    }

    /**
     * 判断是否存在文本。
     *
     * @param value 本次操作接收的值
     * @return 是否存在文本
     */
    private static boolean hasText(String value) {
        return CharSequenceUtil.isNotBlank(value);
    }
}
