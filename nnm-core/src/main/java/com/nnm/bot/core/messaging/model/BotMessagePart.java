package com.nnm.bot.core.messaging.model;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.core.messaging.constant.BotMessageConstants;

import java.util.Objects;
import java.util.List;

/** 已编译的消息段；传输层不依赖插件业务视图，也不决定展示降级。 */
public sealed interface BotMessagePart {

    /** 正文及发送时需要保留原字符的标记。 */
    record Text(String content, boolean copyable, List<BotMemberMention> mentions) implements BotMessagePart {
        /**
         * 初始化文本持有的状态与依赖。
         *
         * @param content 内容
         * @param mentions 正文中按位置排列的群成员提及
         * @param copyable 需要保留可复制的字面内容时为真，具体消息格式由渠道决定
         */
        public Text {
            mentions = List.copyOf(mentions);
            Objects.requireNonNull(content, "content");
        }

        /** 构造可按渠道普通正文处理的文本。 */
        public Text(String content) {
            this(content, false, List.of());
        }
    }

    record Image(BotFile resource) implements BotMessagePart {
        /**
         * 初始化图像持有的状态与依赖。
         *
         * @param resource 资源
         */
        public Image {
            Objects.requireNonNull(resource, "resource");
        }
    }

    record File(BotFile resource) implements BotMessagePart {
        /**
         * 初始化文件持有的状态与依赖。
         *
         * @param resource 资源
         */
        public File {
            Objects.requireNonNull(resource, "resource");
        }
    }

    record Keyboard(List<Button> buttons) implements BotMessagePart {
        /**
         * 初始化键盘持有的状态与依赖。
         *
         * @param buttons 按钮
         */
        public Keyboard {
            buttons = List.copyOf(buttons);
            if (buttons.isEmpty() || buttons.size() > BotMessageConstants.MAX_KEYBOARD_BUTTONS)
                throw new IllegalArgumentException("Invalid keyboard size");
            int previousRow = -1;
            int columns = 0;
            for (Button button : buttons) {
                if (button.row() < previousRow || button.row() > previousRow + 1)
                    throw new IllegalArgumentException("Keyboard rows must be contiguous and ordered");
                if (button.row() != previousRow) {
                    previousRow = button.row();
                    columns = 0;
                }
                if (++columns > BotMessageConstants.MAX_KEYBOARD_COLUMNS)
                    throw new IllegalArgumentException("Too many buttons on a keyboard row");
            }
        }
    }

    record Button(String label, String value, boolean link, int row) {
        /**
         * 初始化按钮持有的状态与依赖。
         *
         * @param label 标签
         * @param value 本次操作接收的值
         * @param link 链接
         * @param row 数据行
         */
        public Button {
            Objects.requireNonNull(label, "label");
            Objects.requireNonNull(value, "value");
            if (CharSequenceUtil.isBlank(label) || label.length() > BotMessageConstants.MAX_BUTTON_LABEL_LENGTH
                || CharSequenceUtil.isBlank(value)
                || value.length() > (link ? 2048 : BotMessageConstants.MAX_COMMAND_ACTION_LENGTH) || row < 0
                || row >= BotMessageConstants.MAX_KEYBOARD_ROWS || label.chars().anyMatch(Character::isISOControl)
                || value.chars().anyMatch(Character::isISOControl)) {
                throw new IllegalArgumentException("Invalid keyboard button");
            }
        }
    }

    record Markdown(BotMarkdownMessage message, String plainText) implements BotMessagePart {
        /**
         * 初始化Markdown持有的状态与依赖。
         *
         * @param message 消息
         * @param plainText 纯文本文本
         */
        public Markdown {
            Objects.requireNonNull(message, "message");
            if (plainText == null)
                plainText = message.plainTextContent();
        }
    }
}
