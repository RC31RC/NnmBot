package com.nnm.bot.admin.service.bot.group;

import com.nnm.bot.admin.pojo.dto.bot.group.BotGroupBotSaveDTO;
import com.nnm.bot.admin.pojo.dto.bot.group.BotGroupBindingPreviewDTO;
import com.nnm.bot.admin.pojo.dto.bot.group.BotGroupBotUpdateDTO;
import com.nnm.bot.admin.pojo.dto.bot.group.BotGroupCreateDTO;
import com.nnm.bot.admin.pojo.dto.bot.group.BotGroupDTO;
import com.nnm.bot.admin.pojo.dto.bot.group.BotGroupMemberDTO;
import com.nnm.bot.admin.pojo.dto.bot.group.BotGroupMemberPointsUpdateDTO;
import com.nnm.bot.admin.pojo.dto.bot.group.BotGroupMemberUpdateDTO;
import com.nnm.bot.admin.pojo.dto.bot.group.BotGroupUpdateDTO;
import com.nnm.bot.core.channel.port.BotGroupMemberEventHandler;

import java.util.List;

/** 管理机器人群组、绑定关系和成员资料。 */
public interface BotGroupManagementService extends BotGroupMemberEventHandler {

    /**
     * 查询已登记群组。
     *
     * @return 群组列表
     */
    List<BotGroupDTO> list();

    /**
     * 创建群组。
     *
     * @param botGroupCreateDTO 群组资料
     * @return 新群组主键
     */
    long create(BotGroupCreateDTO botGroupCreateDTO);

    /**
     * 预览群组修改对机器人绑定的影响。
     *
     * @param id 群组主键
     * @param botGroupUpdateDTO 拟更新内容
     * @return 修改影响摘要
     */
    BotGroupBindingPreviewDTO previewGroupUpdate(long id, BotGroupUpdateDTO botGroupUpdateDTO);

    /**
     * 更新群组资料。
     *
     * @param id 群组主键
     * @param botGroupUpdateDTO 更新内容
     */
    void update(long id, BotGroupUpdateDTO botGroupUpdateDTO);

    /**
     * 删除群组及其关联资料。
     *
     * @param id 群组主键
     */
    void delete(long id);

    /**
     * 预览向群组添加机器人绑定的影响。
     *
     * @param groupId 群组主键
     * @param botGroupBotSaveDTO 拟添加的机器人绑定
     * @return 绑定影响摘要
     */
    BotGroupBindingPreviewDTO previewBinding(long groupId, BotGroupBotSaveDTO botGroupBotSaveDTO);

    /**
     * 预览更新机器人绑定的影响。
     *
     * @param groupId 群组主键
     * @param bindingId 绑定主键
     * @param botGroupBotUpdateDTO 拟更新内容
     * @return 绑定影响摘要
     */
    BotGroupBindingPreviewDTO previewBindingUpdate(long groupId, long bindingId,
        BotGroupBotUpdateDTO botGroupBotUpdateDTO);

    /**
     * 为群组添加机器人实例绑定。
     *
     * @param groupId 群组主键
     * @param botGroupBotSaveDTO 绑定内容
     */
    void bindBot(long groupId, BotGroupBotSaveDTO botGroupBotSaveDTO);

    /**
     * 移除群组的机器人实例绑定。
     *
     * @param groupId 群组主键
     * @param bindingId 绑定主键
     */
    void unbindBot(long groupId, long bindingId);

    /**
     * 更新群组机器人实例绑定。
     *
     * @param groupId 群组主键
     * @param bindingId 绑定主键
     * @param botGroupBotUpdateDTO 更新内容
     */
    void updateBot(long groupId, long bindingId, BotGroupBotUpdateDTO botGroupBotUpdateDTO);

    /**
     * 查询群组成员。
     *
     * @param groupId 群组主键
     * @return 成员列表
     */
    List<BotGroupMemberDTO> members(long groupId);

    /**
     * 更新群组成员资料和状态。
     *
     * @param groupId 群组主键
     * @param memberId 成员主键
     * @param botGroupMemberUpdateDTO 更新内容
     */
    void updateMember(long groupId, long memberId, BotGroupMemberUpdateDTO botGroupMemberUpdateDTO);

    /** 删除指定群组中的成员和其关联资料。 */
    void deleteMember(long groupId, long memberId);

    /**
     * 更新群组成员积分。
     *
     * @param groupId 群组主键
     * @param memberId 成员主键
     * @param botGroupMemberPointsUpdateDTO 积分调整内容
     */
    void updateMemberPoints(long groupId, long memberId, BotGroupMemberPointsUpdateDTO botGroupMemberPointsUpdateDTO);

}
