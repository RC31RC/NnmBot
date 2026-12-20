package com.nnm.bot.admin.controller.assembler.bot;

import com.nnm.bot.admin.pojo.dto.bot.command.BotCommandCostDTO;
import com.nnm.bot.admin.pojo.dto.bot.command.BotCommandDTO;
import com.nnm.bot.admin.pojo.dto.bot.command.BotCommandRoleDTO;
import com.nnm.bot.admin.pojo.dto.bot.command.BotCommandTriggerDTO;
import com.nnm.bot.admin.pojo.dto.bot.command.BotTemplateDTO;
import com.nnm.bot.admin.pojo.vo.bot.command.BotCommandCostVO;
import com.nnm.bot.admin.pojo.vo.bot.command.BotCommandRoleVO;
import com.nnm.bot.admin.pojo.vo.bot.command.BotCommandTriggerVO;
import com.nnm.bot.admin.pojo.vo.bot.command.BotCommandVO;
import com.nnm.bot.admin.pojo.vo.bot.command.BotTemplateVO;
import java.util.List;

/** 在 HTTP 展示边界转换数据，保持服务传输合同独立。 */
public final class AdminBotCommandViewAssembler {
    /** 此类型通过静态成员使用，无需创建实例。 */
    private AdminBotCommandViewAssembler() {}

    /**
     * 将当前数据转换为机器人命令消耗积分VO。
     *
     * @param botCommandCostDTO 待转换的机器人命令消耗积分数据
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    public static BotCommandCostVO toBotCommandCostVO(BotCommandCostDTO botCommandCostDTO) {
        if (botCommandCostDTO == null)
            return null;
        return new BotCommandCostVO(botCommandCostDTO.commandCode(), botCommandCostDTO.costPoints(),
            botCommandCostDTO.enabled(), botCommandCostDTO.rewardPoints(), botCommandCostDTO.rewardEnabled());
    }

    /**
     * 将当前数据转换为机器人命令VO。
     *
     * @param botCommandDTO 待转换的机器人命令数据
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    public static BotCommandVO toBotCommandVO(BotCommandDTO botCommandDTO) {
        if (botCommandDTO == null)
            return null;
        return new BotCommandVO(botCommandDTO.id(), botCommandDTO.isNew(), botCommandDTO.code(), botCommandDTO.name(),
            botCommandDTO.gameCode(), botCommandDTO.description(), botCommandDTO.matchType(), botCommandDTO.enabled(),
            botCommandDTO.triggers() == null ? null
                : botCommandDTO.triggers().stream().map(AdminBotCommandViewAssembler::toBotCommandTriggerVO).toList(),
            botCommandDTO.cooldownSeconds(), botCommandDTO.mentionInvoker(), botCommandDTO.supportsLeadingArguments(),
            botCommandDTO.leadingArgumentsEnabled(), botCommandDTO.permissionOverride(),
            botCommandDTO.systemRoles().stream()
                .map(role -> new BotCommandVO.SystemRoleVO(role.id(), role.name(), role.enabled())).toList(),
            botCommandDTO.groupRoleRequired(), botCommandDTO.memberRecordRequired(),
            botCommandDTO.templateScenes().stream()
                .map(scene -> new BotCommandVO.TemplateSceneVO(scene.code(), scene.label())).toList(),
            botCommandDTO.createdAt(), botCommandDTO.updatedAt());
    }

    /**
     * 将当前数据转换为机器人命令VO。
     *
     * @param values 值集合
     * @return 匹配到的机器人命令VO列表
     */
    public static List<BotCommandVO> toBotCommandVO(List<BotCommandDTO> values) {
        return values.stream().map(AdminBotCommandViewAssembler::toBotCommandVO).toList();
    }

    /**
     * 将当前数据转换为机器人命令角色VO。
     *
     * @param botCommandRoleDTO 待转换的机器人命令角色数据
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    public static BotCommandRoleVO toBotCommandRoleVO(BotCommandRoleDTO botCommandRoleDTO) {
        if (botCommandRoleDTO == null)
            return null;
        return new BotCommandRoleVO(botCommandRoleDTO.roleId(), botCommandRoleDTO.roleName(),
            botCommandRoleDTO.enabled(), botCommandRoleDTO.assigned());
    }

    /**
     * 将当前数据转换为机器人命令角色VO。
     *
     * @param values 值集合
     * @return 匹配到的机器人命令角色VO列表
     */
    public static List<BotCommandRoleVO> toBotCommandRoleVO(List<BotCommandRoleDTO> values) {
        return values.stream().map(AdminBotCommandViewAssembler::toBotCommandRoleVO).toList();
    }

    /**
     * 将当前数据转换为机器人命令{@code Trigger}VO。
     *
     * @param botCommandTriggerDTO 待转换的机器人命令{@code Trigger}数据
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    public static BotCommandTriggerVO toBotCommandTriggerVO(BotCommandTriggerDTO botCommandTriggerDTO) {
        if (botCommandTriggerDTO == null)
            return null;
        return new BotCommandTriggerVO(botCommandTriggerDTO.name(), botCommandTriggerDTO.boundaryPolicy());
    }

    /**
     * 将当前数据转换为机器人模板VO。
     *
     * @param botTemplateDTO 待转换的机器人模板数据
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    public static BotTemplateVO toBotTemplateVO(BotTemplateDTO botTemplateDTO) {
        if (botTemplateDTO == null)
            return null;
        return new BotTemplateVO(botTemplateDTO.id(), botTemplateDTO.themeId(), botTemplateDTO.templateCode(),
            botTemplateDTO.name(), botTemplateDTO.commandId(), botTemplateDTO.scene(), botTemplateDTO.htmlContent(),
            botTemplateDTO.enabled(), botTemplateDTO.createdAt(), botTemplateDTO.updatedAt());
    }

    /**
     * 将当前数据转换为机器人模板VO。
     *
     * @param values 值集合
     * @return 匹配到的机器人模板VO列表
     */
    public static List<BotTemplateVO> toBotTemplateVO(List<BotTemplateDTO> values) {
        return values.stream().map(AdminBotCommandViewAssembler::toBotTemplateVO).toList();
    }

}
