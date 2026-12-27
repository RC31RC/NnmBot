package com.nnm.bot.admin.pojo.dto.bot.command;

import com.nnm.bot.core.plugin.constant.MatchType;

import java.time.LocalDateTime;
import java.util.List;

/** 管理端展示的命令配置。 */
public record BotCommandDTO(
    /** 命令数据库主键。 */
    Long id,
    /** 代码中存在但尚未写入命令配置表。 */
    boolean isNew,
    /** 稳定命令编码。 */
    String code,
    /** 命令显示名称。 */
    String name,
    /** 所属功能域编码。 */
    String gameCode,
    /** 命令说明。 */
    String description,
    /** 当前插件的命令匹配边界。 */
    MatchType matchType,
    /** 是否启用。 */
    boolean enabled,
    /** 命令触发词。 */
    List<BotCommandTriggerDTO> triggers,
    /** 显式指定的命令名称或自定义触发词，空值表示使用当前命令名称。 */
    String preferredTrigger,
    /** 冷却秒数。 */
    long cooldownSeconds,
    /** 是否在支持的平台回复中提及命令触发者。 */
    boolean mentionInvoker,
    /** 管理员是否为本命令开启前置参数。 */
    boolean leadingArgumentsEnabled,
    /** 覆盖权限码。 */
    String permissionOverride,
    /** 命令配置的系统角色，空列表表示无系统角色限制。 */
    List<SystemRoleDTO> systemRoles,
    /** 群组内最低角色要求。 */
    String groupRoleRequired,
    /** 是否要求可用的逻辑群成员记录。 */
    boolean memberRecordRequired,
    /** 插件声明的图片回复场景。 */
    List<TemplateSceneDTO> templateScenes,
    /** 创建时间。 */
    LocalDateTime createdAt,
    /** 最后更新时间。 */
    LocalDateTime updatedAt) {
    /** 场景使用稳定编码匹配模板，名称用于管理端展示。 */
    public record TemplateSceneDTO(String code, String label) {
    }

    /** 已分配的系统角色。名称为空时表示该角色已删除。 */
    public record SystemRoleDTO(Long id, String name, boolean enabled) {
    }
}
