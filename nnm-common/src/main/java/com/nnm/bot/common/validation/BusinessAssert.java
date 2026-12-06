package com.nnm.bot.common.validation;

import cn.hutool.core.util.ObjUtil;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.common.error.ErrorCode;
import com.nnm.bot.common.error.BusinessException;

import java.util.Collection;
import java.util.Objects;

/**
 * 业务前置条件校验工具，统一业务异常的构造方式。
 */
public final class BusinessAssert {

    /** 此类型通过静态成员使用，无需创建实例。 */
    private BusinessAssert() {}

    /**
     * 判断启用是否成立。
     *
     * @param expression 表达式
     * @param errorCode 错误码
     */
    public static void isTrue(boolean expression, ErrorCode errorCode) {
        isTrue(expression, errorCode, errorCode.getMessage());
    }

    /**
     * 判断启用是否成立。
     *
     * @param expression 表达式
     * @param errorCode 错误码
     * @param message 消息
     */
    public static void isTrue(boolean expression, ErrorCode errorCode, String message) {
        if (!expression) {
            throw new BusinessException(errorCode, message);
        }
    }

    /**
     * 判断停用是否成立。
     *
     * @param expression 表达式
     * @param errorCode 错误码
     */
    public static void isFalse(boolean expression, ErrorCode errorCode) {
        isFalse(expression, errorCode, errorCode.getMessage());
    }

    /**
     * 判断停用是否成立。
     *
     * @param expression 表达式
     * @param errorCode 错误码
     * @param message 消息
     */
    public static void isFalse(boolean expression, ErrorCode errorCode, String message) {
        if (expression) {
            throw new BusinessException(errorCode, message);
        }
    }

    /**
     * 返回不空值。
     *
     * @param value 本次操作接收的值
     * @param errorCode 错误码
     * @return T
     */
    public static <T> T notNull(T value, ErrorCode errorCode) {
        return notNull(value, errorCode, errorCode.getMessage());
    }

    /**
     * 返回不空值。
     *
     * @param value 本次操作接收的值
     * @param errorCode 错误码
     * @param message 消息
     * @return T
     */
    public static <T> T notNull(T value, ErrorCode errorCode, String message) {
        if (ObjUtil.isNull(value)) {
            throw new BusinessException(errorCode, message);
        }
        return value;
    }

    /**
     * 返回不空白。
     *
     * @param value 本次操作接收的值
     * @param errorCode 错误码
     * @return 不空白文本
     */
    public static String notBlank(String value, ErrorCode errorCode) {
        return notBlank(value, errorCode, errorCode.getMessage());
    }

    /**
     * 返回不空白。
     *
     * @param value 本次操作接收的值
     * @param errorCode 错误码
     * @param message 消息
     * @return 不空白文本
     */
    public static String notBlank(String value, ErrorCode errorCode, String message) {
        if (CharSequenceUtil.isBlank(value)) {
            throw new BusinessException(errorCode, message);
        }
        return value;
    }

    /**
     * 返回非空。
     *
     * @param value 本次操作接收的值
     * @param errorCode 错误码
     * @return T
     */
    public static <T extends Collection<?>> T notEmpty(T value, ErrorCode errorCode) {
        return notEmpty(value, errorCode, errorCode.getMessage());
    }

    /**
     * 返回非空。
     *
     * @param value 本次操作接收的值
     * @param errorCode 错误码
     * @param message 消息
     * @return T
     */
    public static <T extends Collection<?>> T notEmpty(T value, ErrorCode errorCode, String message) {
        if (CollUtil.isEmpty(value)) {
            throw new BusinessException(errorCode, message);
        }
        return value;
    }

    /**
     * 判断两个对象是否具有相同的业务身份或值。
     *
     * @param actual {@code actual}
     * @param expected 预期
     * @param errorCode 错误码
     */
    public static void equals(Object actual, Object expected, ErrorCode errorCode) {
        equals(actual, expected, errorCode, errorCode.getMessage());
    }

    /**
     * 判断两个对象是否具有相同的业务身份或值。
     *
     * @param actual {@code actual}
     * @param expected 预期
     * @param errorCode 错误码
     * @param message 消息
     */
    public static void equals(Object actual, Object expected, ErrorCode errorCode, String message) {
        isTrue(Objects.equals(actual, expected), errorCode, message);
    }

    /**
     * 处理不{@code Equals}相关状态。
     *
     * @param actual {@code actual}
     * @param expected 预期
     * @param errorCode 错误码
     * @param message 消息
     */
    public static void notEquals(Object actual, Object expected, ErrorCode errorCode, String message) {
        isFalse(Objects.equals(actual, expected), errorCode, message);
    }
}
