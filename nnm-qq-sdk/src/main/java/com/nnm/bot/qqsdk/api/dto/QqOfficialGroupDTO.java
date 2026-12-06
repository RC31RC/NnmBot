package com.nnm.bot.qqsdk.api.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import java.util.List;
import java.math.BigInteger;

/** 群资料、成员、入群审批、黑名单和禁言接口的协议模型。 */
public final class QqOfficialGroupDTO {
    /** 此类型通过静态成员使用，无需创建实例。 */
    private QqOfficialGroupDTO() {}

    /** 公开的群资料。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record InfoDTO(String groupOpenid, String groupName, String groupFingerMemo, String groupClassText,
        List<String> groupTags, Integer groupMemberNum, String unionGroupOpenid) {
    }

    /** 当前机器人的在群状态和消息授权。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record BotStateDTO(String memberOpenid, String joinedAt, Boolean allowProactiveMsg, String recvMsgSetting,
        String memberRole) {
    }

    /** 带游标的群成员页。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record MembersDTO(List<MemberDTO> members, String nextCursor) {
    }

    /** 群成员基础资料。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record MemberDTO(String memberOpenid, String username, String memberRole, Boolean bot, String joinedAt,
        String unionOpenid) {
    }

    /** 批量移除成员的请求。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record MemberIdsDTO(List<String> memberOpenids) {
    }

    /** 平台返回的批量移除结果。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record RemoveResultDTO(String removeMembersResult) {
    }

    /** 待审批的入群请求页。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record JoinRequestsDTO(List<JoinRequestDTO> list, String nextCursor) {
    }

    /** 成员提交的入群申请。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record JoinRequestDTO(String joinRequestId, String riskTips, String unionOpenid, String memberOpenid,
        String username, String applyAt, String applySource, String invitedBy, Boolean bot, VerifyInfoDTO verifyInfo) {
    }

    /** 入群校验方式、验证消息和问题。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record VerifyInfoDTO(String method, String verifyMessage, List<ReviewQuestionDTO> reviewQaList) {
    }

    /** 入群问题及答案。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record ReviewQuestionDTO(String question, String answer) {
    }

    /** 同意或拒绝一条申请。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record ApprovalDTO(String op, String joinRequestId, String rejectReason, Boolean addToMemberBlacklist) {
    }

    /** 创建入群审批策略。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record StrategyCreateDTO(List<String> groupOpenids, List<BigInteger> groupIds, String isEnable,
        String expireAt, String remark) {
    }

    /** 修改策略并按需更新群覆盖范围。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record StrategyUpdateDTO(String isEnable, String expireAt, GroupActionDTO groupAction, String remark) {
    }

    /** 增加或移除策略作用群。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record GroupActionDTO(String op, List<String> groupOpenids, List<BigInteger> groupIds) {
    }

    /** 入群审批策略页。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record StrategiesDTO(List<StrategyDTO> strategies, String nextCursor) {
    }

    /** 平台返回的策略配置。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record StrategyDTO(String strategyId, List<String> groupOpenids, List<BigInteger> groupIds,
        Integer whitelistUserCount, String isEnable, String expireAt, String createdAt, String updatedAt,
        String remark) {
    }

    /** 调整策略的用户白名单。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record StrategyWhitelistDTO(String op, List<String> whitelistUsers) {
    }

    /** 群成员黑名单页。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record BlacklistDTO(List<BlacklistUserDTO> users, String nextCursor) {
    }

    /** 已有的群成员黑名单记录。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record BlacklistUserDTO(String unionOpenid, String memberOpenid, String username, String bannedAt,
        Boolean bot) {
    }

    /** 配置黑名单的增加或移除操作。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record BlacklistUpdateDTO(String op, List<String> memberOpenids) {
    }

    /** 批量操作中未成功的 OpenID。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record BlacklistResultDTO(List<String> failOpenids) {
    }

    /** 全局禁言安排及指定成员禁言状态。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record MuteSettingsDTO(GlobalMuteRuleDTO globalRule, List<MemberMuteDTO> members) {
    }

    /** 按日期或按周重复的禁言规则。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record GlobalMuteRuleDTO(String mode, List<MuteScheduleDTO> scheduleRules,
        List<MuteRecurringDTO> recurringRules) {
    }

    /** 一次性的禁言时间段。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record MuteScheduleDTO(String taskId, String startAt, String endAt, Boolean enabled) {
    }

    /** 按周重复的禁言时间段。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record MuteRecurringDTO(String taskId, List<Integer> weekdays, String startTime, String endTime,
        Boolean enabled) {
    }

    /** 指定成员的禁言截止时间。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record MemberMuteDTO(String memberOpenid, String muteExpireAt, String username, String unionOpenid) {
    }

    /** 批量设置或解除指定成员禁言。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record MuteUpdateDTO(List<SetMemberMuteDTO> members) {
    }

    /** 一个成员的禁言操作。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record SetMemberMuteDTO(String op, String memberOpenid, String muteExpireAt) {
    }
}
