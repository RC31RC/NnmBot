package com.nnm.bot.qqsdk.gateway.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import java.util.List;

/** 官方 Gateway 的群、频道、好友和交互事件载荷。 */
public final class QqOfficialEventPayloadDTO {
    /** 此类型通过静态成员使用，无需创建实例。 */
    private QqOfficialEventPayloadDTO() {}

    /** 机器人入群、退群和被动消息权限变化。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record GroupLifecycleDTO(Long timestamp, String groupOpenid, String opMemberOpenid,
        String unionGroupOpenid) {
    }

    /** 好友生命周期与单聊主动消息权限事件。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record FriendDTO(Long timestamp, String openid, Integer scene, String sceneParam, FriendAuthorDTO author,
        String shortCode) {
    }

    /** 好友在同一应用下的统一标识。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record FriendAuthorDTO(String unionOpenid) {
    }

    /** 群入群审批事件。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record GroupJoinRequestDTO(String groupOpenid, String joinRequestId, String riskTips, String unionOpenid,
        String memberOpenid, String username, String applyAt, String applySource, String invitedBy, Boolean bot,
        VerifyInfoDTO verifyInfo, AutoApprovedDTO autoApproved) {
    }

    /** 申请校验方式及答案。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record VerifyInfoDTO(String method, String verifyMessage, List<ReviewQuestionDTO> reviewQaList) {
    }

    /** 入群校验问题。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record ReviewQuestionDTO(String question, String answer) {
    }

    /** 命中的自动审批策略。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record AutoApprovedDTO(String strategyId) {
    }

    /** 频道创建、变更和删除。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record GuildLifecycleDTO(String id, String name, String icon, String ownerId, Integer memberCount,
        Integer maxMembers, String description, String joinedAt, String opUserId) {
    }

    /** 子频道创建、变更和删除。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record ChannelLifecycleDTO(String id, String guildId, String name, Integer type, Integer subType,
        String ownerId, String opUserId) {
    }

    /** 订阅状态变更。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record SubscriptionDTO(String groupOpenid, String openid, List<SubscriptionResultDTO> result) {
    }

    /** 一次模板订阅的状态及 Unix 秒时间。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record SubscriptionResultDTO(Long templateId, String customTemplateId, Integer op, String subscribeId,
        Long subscribeTs, Long updateTs) {
    }

    /** 按钮或其他互动事件。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record InteractionDTO(String id, Integer type, String scene, Integer chatType, String timestamp,
        String guildId, String channelId, String userOpenid, String groupOpenid, String groupMemberOpenid,
        InteractionDataDTO data, Integer version, String applicationId) {
    }

    /** 互动事件子类型及其对象。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record InteractionDataDTO(Integer type, InteractionResolvedDTO resolved) {
    }

    /** 平台解析出的按钮、反馈、授权和会话数据。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record InteractionResolvedDTO(String buttonData, String buttonId, String userId, String featureId,
        String messageId, String feedbackOpt, Integer checked, String action, MessageSceneDTO messageScene,
        AuthorizeDataDTO authorizeData) {
    }

    /** 互动归属消息的场景字段。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record MessageSceneDTO(List<String> ext) {
    }

    /** 互动授权的范围与场景。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record AuthorizeDataDTO(String optScene, String scope) {
    }
}
