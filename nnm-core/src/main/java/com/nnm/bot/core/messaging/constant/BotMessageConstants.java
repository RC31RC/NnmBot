package com.nnm.bot.core.messaging.constant;

/** 同一业务域的稳定枚举；持久化值与 API 枚举字符串保持不变。 */
public final class BotMessageConstants {
    /** 交互按钮标题与可回发的命令长度，主动通知和命令回复使用同一上限。 */
    public static final int MAX_BUTTON_LABEL_LENGTH = 80;
    public static final int MAX_COMMAND_ACTION_LENGTH = 512;
    /** 一个原生键盘允许的逻辑行数和每行列数上限。 */
    public static final int MAX_KEYBOARD_ROWS = 5;
    public static final int MAX_KEYBOARD_COLUMNS = 5;
    public static final int MAX_KEYBOARD_BUTTONS = MAX_KEYBOARD_ROWS * MAX_KEYBOARD_COLUMNS;

    /** 此类型通过静态成员使用，无需创建实例。 */
    private BotMessageConstants() {}

    /** 必要命令必须能送达，可选命令可转为文字。菜单已有卡片说明，无键盘时无需重复路径。 */
    public enum CommandDisplay {
        REQUIRED, OPTIONAL, MENU, MENU_WITH_TRIGGER;

        /** 菜单的可执行示例保留在正文，内部浏览路径仅供原生操作使用。 */
        public boolean coveredByContent() {
            return this == MENU || this == MENU_WITH_TRIGGER;
        }
    }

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
