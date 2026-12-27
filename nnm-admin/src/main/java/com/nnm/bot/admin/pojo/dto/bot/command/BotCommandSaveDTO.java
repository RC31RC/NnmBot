package com.nnm.bot.admin.pojo.dto.bot.command;

import jakarta.validation.constraints.Size;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/** 保存命令配置的请求。 */
public record BotCommandSaveDTO(
    /** 命令显示名称。 */
    @Size(max = 100) String name,
    /** 所属功能域编码。 */
    String gameCode,
    /** 命令说明。 */
    String description,
    /** 是否启用。 */
    @NotNull Boolean enabled,
    /** 自定义触发词。 */
    @Valid List<BotCommandTriggerSaveDTO> triggers,
    /** 显式指定的命令名称或自定义触发词，空值表示使用当前命令名称。 */
    @Size(max = 100) String preferredTrigger,
    /** 冷却秒数。 */
    Long cooldownSeconds,
    /** 是否在支持的平台回复中提及命令触发者。 */
    @NotNull Boolean mentionInvoker,
    /** 本命令名称与全部自定义触发词共用此开关。 */
    @NotNull Boolean leadingArgumentsEnabled,
    /** 覆盖权限码。 */
    String permissionOverride,
    /** 群组内最低角色要求：OWNER、ADMIN、MEMBER。 */
    String groupRoleRequired,
    /** 是否要求可用的逻辑群成员记录。 */
    boolean memberRecordRequired) {
}
