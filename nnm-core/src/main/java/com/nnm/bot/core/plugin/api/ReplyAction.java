package com.nnm.bot.core.plugin.api;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.core.messaging.constant.BotMessageConstants.CommandDisplay;
import com.nnm.bot.core.messaging.constant.BotMessageConstants;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandErrorCode;
import java.net.URI;
import java.util.Objects;

/** 动作只描述导航或填入文本，不携带平台 JSON，也不直接执行业务。 */
public sealed interface ReplyAction {
    /**
     * 提供展示标签。
     *
     * @return 展示标签
     */
    String label();

    /**
     * 提供当前值。
     *
     * @return 当前值
     */
    String value();

    /**
     * 判断渠道降级时是否仍须保留该操作。
     *
     * @return 检查通过时返回 true
     */
    boolean required();

    /** @return 无原生按钮时展示的操作标签和可执行内容 */
    default String text() {
        return label() + "：" + value();
    }

    /** 可直接交给渠道的公开 HTTP 链接，不参与命令匹配。 */
    record Link(String label, String value, boolean required) implements ReplyAction {
        /**
         * 初始化链接持有的状态与依赖。
         *
         * @param label 标签
         * @param value 本次操作接收的值
         * @param required 必需的
         */
        public Link {
            label = checked(label, BotMessageConstants.MAX_BUTTON_LABEL_LENGTH);
            value = checked(value, 2048);
            URI uri = URI.create(value);
            if (!("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
                || uri.getHost() == null || uri.getRawUserInfo() != null) {
                throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID,
                    "Action URL must be absolute HTTP(S) without credentials");
            }
        }
    }

    /** 已解析触发词的命令，菜单和普通命令共用同一校验与投递流程。 */
    record Command(String label, String value, CommandDisplay display) implements ReplyAction {
        /** 完整保留真实命令，不能为了适配标签长度截断参数。 */
        public Command {
            label = checked(label, BotMessageConstants.MAX_BUTTON_LABEL_LENGTH);
            value = checked(value, BotMessageConstants.MAX_COMMAND_ACTION_LENGTH);
            Objects.requireNonNull(display, "display");
        }

        /** 管理端声明为必要的通知操作不能被省略。 */
        @Override
        public boolean required() {
            return display == CommandDisplay.REQUIRED;
        }
    }

    /**
     * 返回{@code checked}。
     *
     * @param value 接受本次校验或规范化的值
     * @param maxLength 最大长度
     * @return {@code checked}文本
     */
    private static String checked(String value, int maxLength) {
        String text = Objects.requireNonNull(value, "action text").strip();
        if (CharSequenceUtil.isEmpty(text) || text.length() > maxLength
            || text.chars().anyMatch(Character::isISOControl)) {
            throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "Invalid action text");
        }
        return text;
    }
}
