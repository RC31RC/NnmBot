package com.nnm.bot.admin.security;

import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.admin.config.properties.BotCredentialProperties;
import com.nnm.bot.admin.constant.bot.BotManagementErrorCode;
import com.nnm.bot.common.error.SystemException;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;

/** 对持久化的机器人连接凭据执行带认证的加密。 */
@Component
public class BotCredentialCipher {

    private static final String PREFIX = "enc:v1:";
    private static final int IV_LENGTH = 12;
    private static final int TAG_LENGTH_BITS = 128;

    @Resource
    private BotCredentialProperties botCredentialProperties;
    private SecretKeySpec key;
    private final SecureRandom secureRandom = new SecureRandom();

    /** 初始化机器人凭据加密器的运行状态与依赖资源。 */
    @PostConstruct
    void initialize() {
        this.key = new SecretKeySpec(sha256(this.botCredentialProperties.getEncryptionKey()), "AES");
    }

    /**
     * 加密要持久化的机器人连接凭据。
     *
     * @param plaintext {@code plaintext}
     * @return {@code encrypt}文本
     */
    public String encrypt(String plaintext) {
        if (CharSequenceUtil.isBlank(plaintext)) {
            return null;
        }
        try {
            byte[] iv = new byte[IV_LENGTH];
            secureRandom.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            byte[] encrypted = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            byte[] payload = ByteBuffer.allocate(iv.length + encrypted.length).put(iv).put(encrypted).array();
            return PREFIX + Base64.getEncoder().encodeToString(payload);
        } catch (GeneralSecurityException exception) {
            throw new SystemException(BotManagementErrorCode.CREDENTIAL_ENCRYPT_FAILED, exception);
        }
    }

    /**
     * 将持久化密文解密为建立连接所需的凭据。
     *
     * @param ciphertext {@code ciphertext}
     * @return {@code decrypt}文本
     */
    public String decrypt(String ciphertext) {
        if (CharSequenceUtil.isBlank(ciphertext)) {
            return null;
        }
        if (!ciphertext.startsWith(PREFIX)) {
            throw new SystemException(BotManagementErrorCode.CREDENTIAL_FORMAT_INVALID);
        }
        try {
            byte[] payload = Base64.getDecoder().decode(ciphertext.substring(PREFIX.length()));
            if (payload.length <= IV_LENGTH) {
                throw new GeneralSecurityException("encrypted payload is too short");
            }
            ByteBuffer buffer = ByteBuffer.wrap(payload);
            byte[] iv = new byte[IV_LENGTH];
            buffer.get(iv);
            byte[] encrypted = new byte[buffer.remaining()];
            buffer.get(encrypted);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException | GeneralSecurityException exception) {
            throw new SystemException(BotManagementErrorCode.CREDENTIAL_DECRYPT_FAILED, exception);
        }
    }

    /**
     * 返回SHA-256。
     *
     * @param value 本次操作接收的值
     * @return SHA-256
     */
    private static byte[] sha256(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }
}
