package com.nnm.bot.core.onebot.message.context;

import cn.hutool.core.text.CharSequenceUtil;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;

import com.mikuac.shiro.model.ArrayMsg;
import com.nnm.bot.core.messaging.constant.BotMessageConstants.BotIncomingAttachmentType;
import com.nnm.bot.core.messaging.model.BotIncomingAttachment;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 将 OneBot 消息段中的文件字段转换为平台无关附件。 */
public final class OneBotMessageAttachmentMapper {

    /** 此类型通过静态成员使用，无需创建实例。 */
    private OneBotMessageAttachmentMapper() {}

    /**
     * 使用给定数据构造OneBot消息附件映射器。
     *
     * @param messageSegments 消息{@code Segments}
     * @return 匹配到的机器人入站附件列表
     */
    public static List<BotIncomingAttachment> from(List<ArrayMsg> messageSegments) {
        if (CollUtil.isEmpty(messageSegments)) {
            return List.of();
        }
        List<BotIncomingAttachment> attachments = new ArrayList<>();
        for (ArrayMsg segment : messageSegments) {
            String type = segment.getRawType();
            if (CharSequenceUtil.equalsIgnoreCase("image", type)) {
                attachments.add(toAttachment(segment, BotIncomingAttachmentType.IMAGE));
            } else if (CharSequenceUtil.equalsIgnoreCase("file", type)) {
                attachments.add(toAttachment(segment, BotIncomingAttachmentType.FILE));
            }
        }
        return List.copyOf(attachments);
    }

    /**
     * 将当前数据转换为附件。
     *
     * @param segment 路径段
     * @param type 类型
     * @return 机器人入站附件
     */
    private static BotIncomingAttachment toAttachment(ArrayMsg segment, BotIncomingAttachmentType type) {
        String url = firstText(segment, "url", "file");
        if (url != null && !url.startsWith("https://") && !url.startsWith("http://"))
            url = null;
        String fileId = firstText(segment, "file_id", "file_unique", "file");
        String fileName = firstText(segment, "name", "file");
        String contentType = firstText(segment, "content_type", "mime", "mime_type");
        if (CharSequenceUtil.isBlank(contentType) && type == BotIncomingAttachmentType.IMAGE) {
            contentType = contentTypeFromName(fileName);
        }
        String platformType = type == BotIncomingAttachmentType.IMAGE ? "image" : "file";
        Map<String, String> metadata =
            Map.of("platformType", platformType, "rawType", ObjUtil.defaultIfNull(segment.getRawType(), "unknown"));
        return new BotIncomingAttachment(type, fileName, contentType, url, fileId,
            positiveLong(segment.getLongData("size")), positiveInt(segment.getLongData("width")),
            positiveInt(segment.getLongData("height")), metadata);
    }

    /**
     * 返回第一项文本。
     *
     * @param segment 路径段
     * @param keys 键集合
     * @return 第一项文本文本
     */
    private static String firstText(ArrayMsg segment, String... keys) {
        for (String key : keys) {
            String value = segment.getStringData(key);
            if (CharSequenceUtil.isNotBlank(value)) {
                return value;
            }
        }
        return null;
    }

    /**
     * 返回内容类型来源名称。
     *
     * @param fileName 文件名
     * @return 内容类型来源名称文本
     */
    private static String contentTypeFromName(String fileName) {
        if (CharSequenceUtil.isBlank(fileName)) {
            return null;
        }
        String lower = fileName.toLowerCase(Locale.ROOT);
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
     * 计算或读取正面长整数。
     *
     * @param value 本次操作接收的值
     * @return 正面长整数
     */
    private static Long positiveLong(long value) {
        if (value <= 0) {
            return null;
        }
        return value;
    }

    /**
     * 计算或读取正面{@code Int}。
     *
     * @param value 本次操作接收的值
     * @return 正面{@code Int}
     */
    private static Integer positiveInt(long value) {
        if (value <= 0 || value > Integer.MAX_VALUE) {
            return null;
        }
        return (int)value;
    }
}
