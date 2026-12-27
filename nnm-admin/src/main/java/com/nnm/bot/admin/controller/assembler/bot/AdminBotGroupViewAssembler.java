package com.nnm.bot.admin.controller.assembler.bot;

import com.nnm.bot.admin.pojo.dto.bot.group.BotGroupBindingPreviewDTO;
import com.nnm.bot.admin.pojo.dto.bot.group.BotGroupDTO;
import com.nnm.bot.admin.pojo.dto.bot.group.BotGroupMemberDTO;
import com.nnm.bot.admin.pojo.vo.bot.group.BotGroupBindingPreviewVO;
import com.nnm.bot.admin.pojo.vo.bot.group.BotGroupMemberVO;
import com.nnm.bot.admin.pojo.vo.bot.group.BotGroupVO;
import java.util.List;

/** 在 HTTP 展示边界转换数据，保持服务传输合同独立。 */
public final class AdminBotGroupViewAssembler {
    /** 此类型通过静态成员使用，无需创建实例。 */
    private AdminBotGroupViewAssembler() {}

    /**
     * 将当前数据转换为机器人业务群绑定预览VO。
     *
     * @param botGroupBindingPreview 机器人业务群绑定预览
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    public static BotGroupBindingPreviewVO
        toBotGroupBindingPreviewVO(BotGroupBindingPreviewDTO botGroupBindingPreview) {
        if (botGroupBindingPreview == null)
            return null;
        return new BotGroupBindingPreviewVO(botGroupBindingPreview.requiresConfirmation(),
            botGroupBindingPreview.confirmationToken(), botGroupBindingPreview.moves());
    }

    /**
     * 将当前数据转换为机器人业务群VO。
     *
     * @param botGroup 机器人业务群
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    public static BotGroupVO toBotGroupVO(BotGroupDTO botGroup) {
        if (botGroup == null)
            return null;
        return new BotGroupVO(botGroup.id(), botGroup.name(), botGroup.description(), botGroup.templateThemeId(),
            botGroup.oneBotGroupId(), botGroup.qqOfficialGroupOpenid(), botGroup.enabled(), botGroup.memberCount(),
            botGroup.bots() == null ? null
                : botGroup.bots().stream().map(AdminBotGroupViewAssembler::toBotGroupDTOBotBindingVO).toList(),
            botGroup.createdAt(), botGroup.updatedAt());
    }

    /**
     * 将当前数据转换为机器人业务群VO。
     *
     * @param values 值集合
     * @return 匹配到的机器人业务群VO列表
     */
    public static List<BotGroupVO> toBotGroupVO(List<BotGroupDTO> values) {
        return values.stream().map(AdminBotGroupViewAssembler::toBotGroupVO).toList();
    }

    /**
     * 将当前数据转换为机器人业务群DTO机器人绑定VO。
     *
     * @param botBinding 机器人绑定
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    public static BotGroupVO.BotBindingVO toBotGroupDTOBotBindingVO(BotGroupDTO.BotBindingDTO botBinding) {
        if (botBinding == null)
            return null;
        return new BotGroupVO.BotBindingVO(botBinding.id(), botBinding.botInstanceId(), botBinding.instanceId(),
            botBinding.displayName(), botBinding.platform(), botBinding.enabled(), botBinding.canMentionAll(),
            botBinding.replyPriority(), botBinding.runtimeStatus(), botBinding.runtimeStatusChangedAt(),
            botBinding.lastError());
    }

    /**
     * 将当前数据转换为机器人业务群成员VO。
     *
     * @param botGroupMember 机器人业务群成员
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    public static BotGroupMemberVO toBotGroupMemberVO(BotGroupMemberDTO botGroupMember) {
        if (botGroupMember == null)
            return null;
        return new BotGroupMemberVO(botGroupMember.id(), botGroupMember.qqId(), botGroupMember.memberOpenid(),
            botGroupMember.qqBoundAt(), botGroupMember.enabled(), botGroupMember.points(), botGroupMember.totalEarned(),
            botGroupMember.totalSpent());
    }

    /**
     * 将当前数据转换为机器人业务群成员VO。
     *
     * @param values 值集合
     * @return 匹配到的机器人业务群成员VO列表
     */
    public static List<BotGroupMemberVO> toBotGroupMemberVO(List<BotGroupMemberDTO> values) {
        return values.stream().map(AdminBotGroupViewAssembler::toBotGroupMemberVO).toList();
    }

}
