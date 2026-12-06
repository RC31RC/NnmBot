package com.nnm.bot.core.qqofficial.message.context;

import cn.hutool.core.text.CharSequenceUtil;
import cn.hutool.core.util.ObjUtil;

import com.nnm.bot.core.messaging.constant.BotMessageConstants.BotIncomingAttachmentType;
import com.nnm.bot.core.messaging.model.BotIncomingAttachment;
import com.nnm.bot.qqsdk.gateway.dto.QqOfficialGatewayEventDTO;
import com.nnm.bot.qqsdk.gateway.dto.QqOfficialGatewayEventDTO.AttachmentDTO;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 将 QQ 官方消息附件字段映射为平台无关附件。 */
public final class QqOfficialMessageAttachmentMapper {

    /** 此类型通过静态成员使用，无需创建实例。 */
    private QqOfficialMessageAttachmentMapper() {}

    /**
     * 使用给定数据构造QQ 官方消息附件映射器。
     *
     * @param event 事件
     * @return 匹配到的机器人入站附件列表
     */
    public static List<BotIncomingAttachment> from(QqOfficialGatewayEventDTO event) {
        if (ObjUtil.isNull(event)) {
            return List.of();
        }
        return from(event.attachments());
    }

    /**
     * 使用给定数据构造QQ 官方消息附件映射器。
     *
     * @param nodes {@code nodes}
     * @return 匹配到的机器人入站附件列表
     */
    public static List<BotIncomingAttachment> from(List<AttachmentDTO> nodes) {
        if (nodes == null)
            return List.of();
        List<BotIncomingAttachment> attachments = new ArrayList<>();
        for (AttachmentDTO node : nodes) {
            if (node == null)
                continue;
            String contentType = firstText(node.contentType(), node.mimeType(), node.mime());
            String fileName = firstText(node.filename(), node.fileName(), node.name());
            String url = firstText(node.url(), node.downloadUrl());
            String fileId = firstText(node.id(), node.fileId());
            String type = firstText(node.type(), node.contentType());
            BotIncomingAttachmentType attachmentType =
                isImage(type, contentType, fileName) ? BotIncomingAttachmentType.IMAGE : BotIncomingAttachmentType.FILE;
            attachments.add(new BotIncomingAttachment(attachmentType, fileName, contentType, url, fileId,
                positiveLong(node.size(), node.fileSize()), positiveInt(node.width()), positiveInt(node.height()),
                Map.of("platformType", ObjUtil.defaultIfNull(type, "unknown"))));
        }
        return List.copyOf(attachments);
    }

    /**
     * 根据附件类型和可识别的文件信息判断是否可作为图片处理。
     *
     * @param type 类型
     * @param contentType 内容类型
     * @param fileName 文件名
     * @return 检查通过时返回 true
     */
    private static boolean isImage(String type, String contentType, String fileName) {
        return (type != null && type.toLowerCase().contains("image"))
            || (contentType != null && contentType.toLowerCase().startsWith("image/"))
            || (fileName != null && contentTypeFromName(fileName) != null);
    }

    /**
     * 计算或读取正面长整数。
     *
     * @param fields {@code fields}
     * @return 正面长整数
     */
    private static Long positiveLong(String... fields) {
        for (String field : fields) {
            if (field == null)
                continue;
            try {
                long value = Long.parseLong(field);
                if (value > 0)
                    return value;
            } catch (NumberFormatException ignored) {
                // 附件大小无效时继续映射其它可用字段。
            }
        }
        return null;
    }

    /**
     * 计算或读取正面{@code Int}。
     *
     * @param field 字段
     * @return 正面{@code Int}
     */
    private static Integer positiveInt(String field) {
        Long value = positiveLong(field);
        return value != null && value <= Integer.MAX_VALUE ? value.intValue() : null;
    }

    /**
     * 返回内容类型来源名称。
     *
     * @param fileName 文件名
     * @return 内容类型来源名称文本
     */
    private static String contentTypeFromName(String fileName) {
        String lower = fileName.toLowerCase();
        if (lower.endsWith(".png"))
            return "image/png";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg"))
            return "image/jpeg";
        if (lower.endsWith(".webp"))
            return "image/webp";
        if (lower.endsWith(".gif"))
            return "image/gif";
        return null;
    }

    /**
     * 返回第一项文本。
     *
     * @param values 值集合
     * @return 第一项文本文本
     */
    private static String firstText(String... values) {
        for (String value : values) {
            if (value != null && !CharSequenceUtil.isBlank(value))
                return value;
        }
        return null;
    }
}
