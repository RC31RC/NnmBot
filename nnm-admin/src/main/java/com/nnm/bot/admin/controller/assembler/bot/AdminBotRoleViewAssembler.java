package com.nnm.bot.admin.controller.assembler.bot;

import com.nnm.bot.admin.pojo.dto.bot.role.BotRobotRoleDTO;
import com.nnm.bot.admin.pojo.vo.bot.role.BotRobotRoleVO;
import java.util.List;

/** 在 HTTP 展示边界转换数据，保持服务传输合同独立。 */
public final class AdminBotRoleViewAssembler {
    /** 此类型通过静态成员使用，无需创建实例。 */
    private AdminBotRoleViewAssembler() {}

    /**
     * 将当前数据转换为机器人能力角色VO。
     *
     * @param botRobotRole 机器人能力角色
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    public static BotRobotRoleVO toBotRobotRoleVO(BotRobotRoleDTO botRobotRole) {
        if (botRobotRole == null)
            return null;
        return new BotRobotRoleVO(botRobotRole.id(), botRobotRole.name(), botRobotRole.description(),
            botRobotRole.enabled(),
            botRobotRole.instances() == null ? null
                : botRobotRole.instances().stream().map(AdminBotRoleViewAssembler::toBotRobotRoleDTOListItemBindingVO)
                    .toList(),
            botRobotRole.commands() == null ? null : botRobotRole.commands().stream()
                .map(AdminBotRoleViewAssembler::toBotRobotRoleDTOCommandBindingVO).toList(),
            botRobotRole.createdAt(), botRobotRole.updatedAt());
    }

    /**
     * 将当前数据转换为机器人能力角色VO。
     *
     * @param values 值集合
     * @return 匹配到的机器人能力角色VO列表
     */
    public static List<BotRobotRoleVO> toBotRobotRoleVO(List<BotRobotRoleDTO> values) {
        return values.stream().map(AdminBotRoleViewAssembler::toBotRobotRoleVO).toList();
    }

    /**
     * 将当前数据转换为机器人能力角色DTO列表条目绑定VO。
     *
     * @param listItemBinding 列表条目绑定
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    public static BotRobotRoleVO.ListItemBindingVO
        toBotRobotRoleDTOListItemBindingVO(BotRobotRoleDTO.ListItemBindingDTO listItemBinding) {
        if (listItemBinding == null)
            return null;
        return new BotRobotRoleVO.ListItemBindingVO(listItemBinding.botInstanceId(), listItemBinding.instanceId(),
            listItemBinding.displayName());
    }

    /**
     * 将当前数据转换为机器人能力角色DTO命令绑定VO。
     *
     * @param commandBinding 命令绑定
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    public static BotRobotRoleVO.CommandBindingVO
        toBotRobotRoleDTOCommandBindingVO(BotRobotRoleDTO.CommandBindingDTO commandBinding) {
        if (commandBinding == null)
            return null;
        return new BotRobotRoleVO.CommandBindingVO(commandBinding.code(), commandBinding.name(),
            commandBinding.gameCode());
    }
}
