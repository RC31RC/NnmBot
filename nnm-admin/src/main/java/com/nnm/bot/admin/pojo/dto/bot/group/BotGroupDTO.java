package com.nnm.bot.admin.pojo.dto.bot.group;

import com.nnm.bot.core.channel.constant.BotChannelStatus;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

/** 逻辑群组及其机器人绑定展示对象。 */
public record BotGroupDTO(
    /** 群组主键。 */
    Long id,
    /** 群组名称。 */
    String name,
    /** 群组说明。 */
    String description,
    /** 群聊命令图片选用的主题。 */
    long templateThemeId,
    /** 真实 QQ 群号，供 OneBot 识别。 */
    String oneBotGroupId,
    /** 同一真实群在指定 QQ 官方机器人下的群 OpenID。 */
    String qqOfficialGroupOpenid,
    /** 是否启用。 */
    boolean enabled,
    /** 群组成员数量。 */
    long memberCount,
    /** 绑定的机器人列表。 */
    List<BotBindingDTO> bots,
    /** 创建时间。 */
    LocalDateTime createdAt,
    /** 最后更新时间。 */
    LocalDateTime updatedAt) {

    /** 逻辑群组中的机器人绑定。 */
    public record BotBindingDTO(
        /** 绑定记录主键。 */
        Long id,
        /** 机器人实例主键。 */
        Long botInstanceId,
        /** 机器人实例编码。 */
        String instanceId,
        /** 机器人实例名称。 */
        String displayName,
        /** 平台编码。 */
        String platform,
        /** 是否启用绑定。 */
        boolean enabled,
        /** 实例及绑定已启用，且渠道支持原生全体提醒。实际群权限由平台判断。 */
        boolean canMentionAll,
        /** 回复优先级，数值越小越优先。 */
        int replyPriority,
        /** 机器人实例当前运行状态。 */
        BotChannelStatus runtimeStatus,
        /** 运行状态最后变更时间。 */
        Instant runtimeStatusChangedAt,
        /** 最近一次运行错误。 */
        String lastError) {
    }
}
