package com.nnm.bot.admin.service.system.impl;

import com.nnm.bot.admin.constant.AdminAuthErrorCode;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.validation.BusinessAssert;
import java.util.Base64;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 校验个人中心上传的图片 Data URL，并规范化为可存储的 Base64 文本。 */
public final class UserProfileMediaValidator {
    public static final int MAX_AVATAR_BYTES = 2 * 1024 * 1024;
    public static final int MAX_CARD_BACKGROUND_BYTES = 4 * 1024 * 1024;
    private static final Pattern DATA_URL =
        Pattern.compile("^data:(image/(?:png|jpeg|webp|gif));base64,([A-Za-z0-9+/]+={0,2})$", Pattern.CASE_INSENSITIVE);

    /** 此类型通过静态成员使用，无需创建实例。 */
    private UserProfileMediaValidator() {}

    /**
     * 校验头像 Data URL。
     *
     * @param value 前端上传的图片 Data URL，可以为空以清除头像。
     * @return 规范化后的 Data URL。
     */
    public static String avatar(String value) {
        return normalize(value, MAX_AVATAR_BYTES);
    }

    /**
     * 校验名片背景 Data URL。
     *
     * @param value 前端上传的图片 Data URL，可以为空以恢复默认背景。
     * @return 规范化后的 Data URL。
     */
    public static String cardBackground(String value) {
        return normalize(value, MAX_CARD_BACKGROUND_BYTES);
    }

    /**
     * 返回规范化。
     *
     * @param value 接受本次校验或规范化的值
     * @param maxBytes 允许的最大字节数
     * @return 规范化文本
     */
    private static String normalize(String value, int maxBytes) {
        if (value == null || value.isBlank())
            return null;
        Matcher matcher = DATA_URL.matcher(value.trim());
        BusinessAssert.isTrue(matcher.matches(), AdminAuthErrorCode.PROFILE_IMAGE_INVALID);
        String mime = matcher.group(1).toLowerCase(Locale.ROOT);
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(matcher.group(2));
        } catch (IllegalArgumentException exception) {
            throw new BusinessException(AdminAuthErrorCode.PROFILE_IMAGE_INVALID, exception);
        }
        BusinessAssert.isTrue(bytes.length <= maxBytes, AdminAuthErrorCode.PROFILE_IMAGE_TOO_LARGE);
        BusinessAssert.isTrue(matchesImageSignature(mime, bytes), AdminAuthErrorCode.PROFILE_IMAGE_INVALID);
        return "data:" + mime + ";base64," + Base64.getEncoder().encodeToString(bytes);
    }

    /**
     * 判断是否匹配图像{@code Signature}。
     *
     * @param mime MIME 类型
     * @param bytes 字节
     * @return 是否匹配图像{@code Signature}
     */
    private static boolean matchesImageSignature(String mime, byte[] bytes) {
        return switch (mime) {
            case "image/png" -> bytes.length >= 8 && bytes[0] == (byte)0x89 && bytes[1] == 0x50 && bytes[2] == 0x4e
                && bytes[3] == 0x47 && bytes[4] == 0x0d && bytes[5] == 0x0a && bytes[6] == 0x1a && bytes[7] == 0x0a;
            case "image/jpeg" -> bytes.length >= 3 && (bytes[0] & 0xff) == 0xff && (bytes[1] & 0xff) == 0xd8
                && (bytes[2] & 0xff) == 0xff;
            case "image/gif" -> bytes.length >= 6 && (bytes[0] == 'G' && bytes[1] == 'I' && bytes[2] == 'F')
                && (bytes[3] == '8' && (bytes[4] == '7' || bytes[4] == '9') && bytes[5] == 'a');
            case "image/webp" -> bytes.length >= 12 && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P';
            default -> false;
        };
    }
}
