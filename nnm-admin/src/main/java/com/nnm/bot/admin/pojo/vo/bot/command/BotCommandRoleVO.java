package com.nnm.bot.admin.pojo.vo.bot.command;

/** 命令与机器人能力角色的关联展示对象。 */
public record BotCommandRoleVO(
    /** 能力角色主键。 */
    long roleId,
    /** 能力角色名称。 */
    String roleName,
    /** 角色是否启用。 */
    boolean enabled,
    /** 当前命令是否已分配给该角色。 */
    boolean assigned) {
}
