package com.nnm.bot.core.messaging.constant;

/** 同一业务域的稳定枚举；持久化值与 API 枚举字符串保持不变。 */
public final class BotMessageConstants {
    /** 此类型通过静态成员使用，无需创建实例。 */
    private BotMessageConstants() {}

    public enum BotIncomingAttachmentType {
        IMAGE, FILE
    }

    /** 平台普通消息 ID 与 QQ 引用索引不能互换使用。 */
    public enum ReferenceKind {
        MESSAGE_ID, REFERENCE_INDEX
    }

    /** 入站群消息上由渠道报告的发送者角色。 */
    public enum SenderGroupRole {
        OWNER, ADMIN, MEMBER;

        /**
         * 归一化平台消息里的群角色。
         *
         * @param value 渠道事件的角色值
         * @return 已知角色，缺失或未识别时为空
         */
        public static SenderGroupRole fromProtocol(String value) {
            return switch (value) {
                case "owner" -> OWNER;
                case "admin" -> ADMIN;
                case "member" -> MEMBER;
                case null, default -> null;
            };
        }
    }

    public enum PartKind {
        TEXT, IMAGE, MARKDOWN, FILE, KEYBOARD
    }
}
