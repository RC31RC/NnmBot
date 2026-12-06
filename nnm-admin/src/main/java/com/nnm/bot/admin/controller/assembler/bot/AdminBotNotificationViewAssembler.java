package com.nnm.bot.admin.controller.assembler.bot;

import com.nnm.bot.admin.pojo.dto.bot.notification.BotGroupNotificationReportDTO;
import com.nnm.bot.admin.pojo.dto.bot.notification.BotNotificationJobDTO;
import com.nnm.bot.admin.pojo.dto.bot.notification.BotNotificationPreviewDTO;
import com.nnm.bot.admin.pojo.dto.bot.notification.BotNotificationResourceDTO;
import com.nnm.bot.admin.pojo.vo.bot.notification.BotGroupNotificationReportVO;
import com.nnm.bot.admin.pojo.vo.bot.notification.BotNotificationJobVO;
import com.nnm.bot.admin.pojo.vo.bot.notification.BotNotificationPreviewVO;
import com.nnm.bot.admin.pojo.vo.bot.notification.BotNotificationResourceVO;
import java.util.List;

/** 在 HTTP 展示边界转换数据，保持服务传输合同独立。 */
public final class AdminBotNotificationViewAssembler {
    /** 此类型通过静态成员使用，无需创建实例。 */
    private AdminBotNotificationViewAssembler() {}

    /**
     * 将当前数据转换为机器人业务群通知报告VO。
     *
     * @param botGroupNotificationReport 机器人业务群通知报告
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    public static BotGroupNotificationReportVO
        toBotGroupNotificationReportVO(BotGroupNotificationReportDTO botGroupNotificationReport) {
        if (botGroupNotificationReport == null)
            return null;
        return new BotGroupNotificationReportVO(botGroupNotificationReport.succeeded(),
            botGroupNotificationReport.failed(), botGroupNotificationReport.skipped(),
            botGroupNotificationReport.deliveries() == null ? null : botGroupNotificationReport.deliveries().stream()
                .map(AdminBotNotificationViewAssembler::toBotGroupNotificationReportDTODeliveryVO).toList());
    }

    /**
     * 将当前数据转换为机器人业务群通知报告DTO投递VO。
     *
     * @param delivery 投递
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    public static BotGroupNotificationReportVO.DeliveryVO
        toBotGroupNotificationReportDTODeliveryVO(BotGroupNotificationReportDTO.DeliveryDTO delivery) {
        if (delivery == null)
            return null;
        return new BotGroupNotificationReportVO.DeliveryVO(delivery.groupId(), delivery.groupName(),
            delivery.platform(), delivery.conversationId(), delivery.status().name(), delivery.message(),
            delivery.report());
    }

    /**
     * 将当前数据转换为机器人预约通知作业VO。
     *
     * @param botNotificationJob 机器人预约通知作业
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    public static BotNotificationJobVO toBotNotificationJobVO(BotNotificationJobDTO botNotificationJob) {
        if (botNotificationJob == null)
            return null;
        return new BotNotificationJobVO(botNotificationJob.id(), botNotificationJob.status(),
            botNotificationJob.scheduledAt(), botNotificationJob.taskId(), botNotificationJob.groupIds(),
            AdminBotNotificationViewAssembler.toBotGroupNotificationReportVO(botNotificationJob.report()),
            botNotificationJob.error());
    }

    /**
     * 将当前数据转换为机器人预约通知作业VO。
     *
     * @param values 值集合
     * @return 匹配到的机器人预约通知作业VO列表
     */
    public static List<BotNotificationJobVO> toBotNotificationJobVO(List<BotNotificationJobDTO> values) {
        return values.stream().map(AdminBotNotificationViewAssembler::toBotNotificationJobVO).toList();
    }

    /**
     * 将当前数据转换为机器人通知预览VO。
     *
     * @param botNotificationPreview 机器人通知预览
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    public static BotNotificationPreviewVO
        toBotNotificationPreviewVO(BotNotificationPreviewDTO botNotificationPreview) {
        if (botNotificationPreview == null)
            return null;
        return new BotNotificationPreviewVO(botNotificationPreview.groupId(), botNotificationPreview.groupName(),
            botNotificationPreview.platform(), botNotificationPreview.botAccountId(),
            botNotificationPreview.conversationId(), botNotificationPreview.feasible(), botNotificationPreview.reason(),
            botNotificationPreview.messages() == null ? null : botNotificationPreview.messages().stream()
                .map(AdminBotNotificationViewAssembler::toBotNotificationPreviewDTOMessageVO).toList());
    }

    /**
     * 将当前数据转换为机器人通知预览VO。
     *
     * @param values 值集合
     * @return 匹配到的机器人通知预览VO列表
     */
    public static List<BotNotificationPreviewVO> toBotNotificationPreviewVO(List<BotNotificationPreviewDTO> values) {
        return values.stream().map(AdminBotNotificationViewAssembler::toBotNotificationPreviewVO).toList();
    }

    /**
     * 将当前数据转换为机器人通知预览DTO消息VO。
     *
     * @param message 消息
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    public static BotNotificationPreviewVO.MessageVO
        toBotNotificationPreviewDTOMessageVO(BotNotificationPreviewDTO.MessageDTO message) {
        if (message == null)
            return null;
        return new BotNotificationPreviewVO.MessageVO(message.logicalMessage(), message.part(), message.blocks(),
            message.text(), message.markdown(), message.actions() == null ? null : message.actions().stream()
                .map(AdminBotNotificationViewAssembler::toBotNotificationPreviewDTOActionVO).toList());
    }

    /**
     * 将当前数据转换为机器人通知预览DTO交互VO。
     *
     * @param action 由当前流程调用的业务回调
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    public static BotNotificationPreviewVO.ActionVO
        toBotNotificationPreviewDTOActionVO(BotNotificationPreviewDTO.ActionDTO action) {
        if (action == null)
            return null;
        return new BotNotificationPreviewVO.ActionVO(action.label(), action.value(), action.presentation());
    }

    /**
     * 将当前数据转换为机器人通知资源VO。
     *
     * @param botNotificationResource 机器人通知资源
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    public static BotNotificationResourceVO
        toBotNotificationResourceVO(BotNotificationResourceDTO botNotificationResource) {
        if (botNotificationResource == null)
            return null;
        return new BotNotificationResourceVO(botNotificationResource.id(), botNotificationResource.contentType(),
            botNotificationResource.size(), botNotificationResource.width(), botNotificationResource.height(),
            botNotificationResource.expiresAt());
    }

}
