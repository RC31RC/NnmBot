package com.nnm.bot.core.plugin.api;

import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandErrorCode;
import com.nnm.bot.common.error.SystemException;
import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.core.plugin.constant.CommandPresentationConstants;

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
     * 检查必需的是否满足条件。
     *
     * @return 检查通过时返回 true
     */
    boolean required();

    /** @return 无原生按钮时展示的操作标签和可执行内容 */
    default String text() {
        return label() + "：" + value();
    }

    record Link(String label, String value, boolean required) implements ReplyAction {
        /**
         * 初始化链接持有的状态与依赖。
         *
         * @param label 标签
         * @param value 本次操作接收的值
         * @param required 必需的
         */
        public Link {
            label = checked(label, 80);
            value = checked(value, 2048);
            URI uri = URI.create(value);
            if (!("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
                || uri.getHost() == null || uri.getRawUserInfo() != null) {
                throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID,
                    "Action URL must be absolute HTTP(S) without credentials");
            }
        }
    }

    record Command(String label, String value, boolean required) implements ReplyAction {
        /**
         * 初始化命令持有的状态与依赖。
         *
         * @param label 标签
         * @param value 本次操作接收的值
         * @param required 必需的
         */
        public Command {
            label = checked(label, 80);
            value = checked(value, CommandPresentationConstants.MAX_RELATED_ACTION_TEXT_LENGTH);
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
