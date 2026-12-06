package com.nnm.bot.common.digest;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** 生成稳定的 UTF-8 字符串摘要，供缓存身份与关联键使用。 */
public final class Sha256 {
    /** 此类型通过静态成员使用，无需创建实例。 */
    private Sha256() {}

    /**
     * 计算小写十六进制 SHA-256 摘要。
     *
     * @param value 非空原文
     * @return UTF-8 原文的 64 位十六进制摘要
     * @throws IllegalStateException JDK 缺少 SHA-256 实现
     */
    public static String hex(String value) {
        return HexFormat.of().formatHex(newDigest().digest(value.getBytes(StandardCharsets.UTF_8)));
    }

    /**
     * 创建独立摘要，供流式计算调用者逐块更新。
     *
     * @return 尚未接收输入的 SHA-256 摘要
     * @throws IllegalStateException JDK 缺少 SHA-256 实现
     */
    public static MessageDigest newDigest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException failure) {
            throw new IllegalStateException("当前 JDK 缺少 SHA-256", failure);
        }
    }
}
