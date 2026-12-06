package com.nnm.bot.qqsdk.webhook;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.EdECPrivateKeySpec;
import java.security.spec.NamedParameterSpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Objects;

/** QQ Webhook 地址校验及回调签名检查，与 HTTP 框架无关。 */
public final class QqOfficialWebhookSignature {
    public static final String SIGNATURE_HEADER = "X-Signature-Ed25519";
    public static final String TIMESTAMP_HEADER = "X-Signature-Timestamp";
    public static final int VALIDATION_OPCODE = 13;

    private static final int SEED_BYTES = 32;
    private static final int SIGNATURE_BYTES = 64;
    private static final String ALGORITHM = "Ed25519";
    private final PrivateKey key;
    private final Clock clock;
    private final Duration allowedClockSkew;

    /**
     * 使用平台 Bot Secret 派生签名密钥，并校验收到的回调时间。
     *
     * @param secret 平台提供的 Bot Secret
     * @param clock 服务器时钟
     * @param allowedClockSkew 回调时间允许偏离的最大时长
     */
    public QqOfficialWebhookSignature(String secret, Clock clock, Duration allowedClockSkew) {
        if (secret == null || secret.isBlank() || allowedClockSkew == null || allowedClockSkew.isNegative()
            || allowedClockSkew.isZero()) {
            throw new IllegalArgumentException("QQ Webhook 密钥或回调时限无效");
        }
        this.clock = Objects.requireNonNull(clock);
        this.allowedClockSkew = allowedClockSkew;
        byte[] secretBytes = secret.getBytes(StandardCharsets.UTF_8);
        byte[] seed = new byte[SEED_BYTES];
        for (int index = 0; index < seed.length; index++) {
            seed[index] = secretBytes[index % secretBytes.length];
        }
        try {
            key = KeyFactory.getInstance(ALGORITHM)
                .generatePrivate(new EdECPrivateKeySpec(NamedParameterSpec.ED25519, seed));
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("无法初始化 QQ Webhook Ed25519 密钥", failure);
        }
    }

    /**
     * 计算 op 13 的地址验证回执。
     *
     * @param challenge 平台请求中 d 字段
     * @return 平台要求的原令牌和签名
     */
    public ValidationDTO answer(ChallengeDTO challenge) {
        if (challenge == null || challenge.plainToken() == null || challenge.eventTs() == null) {
            throw new IllegalArgumentException("QQ Webhook 地址验证请求缺少字段");
        }
        return new ValidationDTO(challenge.plainToken(), HexFormat.of()
            .formatHex(sign(challenge.eventTs(), challenge.plainToken().getBytes(StandardCharsets.UTF_8))));
    }

    /**
     * 检查事件回调的时间和签名。必须传入收到的原始 HTTP 正文字节。
     *
     * @param timestamp 回调时间戳请求头，Unix 秒
     * @param hexSignature 十六进制 Ed25519 签名请求头
     * @param body 收到的原始正文
     * @return 签名与时间都有效
     */
    public boolean verify(String timestamp, String hexSignature, byte[] body) {
        if (timestamp == null || !timestamp.matches("[0-9]{1,12}") || hexSignature == null
            || hexSignature.length() != SIGNATURE_BYTES * 2 || body == null) {
            return false;
        }
        Instant received = Instant.ofEpochSecond(Long.parseLong(timestamp));
        if (Duration.between(received, clock.instant()).abs().compareTo(allowedClockSkew) > 0)
            return false;
        byte[] signature;
        try {
            signature = HexFormat.of().parseHex(hexSignature);
        } catch (IllegalArgumentException invalidHex) {
            return false;
        }
        // Ed25519 的签名是确定性的，持有 Bot Secret 时可重算并做定时无关比较。
        return MessageDigest.isEqual(signature, sign(timestamp, body));
    }

    /**
     * 根据 QQ 回调签名协议对指定内容生成签名。
     *
     * @param timestamp 时间戳
     * @param data 数据
     * @return {@code sign}
     */
    private byte[] sign(String timestamp, byte[] data) {
        try {
            Signature signer = Signature.getInstance(ALGORITHM);
            signer.initSign(key);
            signer.update(timestamp.getBytes(StandardCharsets.UTF_8));
            signer.update(data);
            return signer.sign();
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("QQ Webhook 签名计算失败", failure);
        }
    }

    /** 回调 URL 的平台认证载荷。 */
    public record ChallengeDTO(@JsonProperty("plain_token") String plainToken,
        @JsonProperty("event_ts") String eventTs) {
    }

    /** 回调 URL 的平台认证回执。 */
    public record ValidationDTO(@JsonProperty("plain_token") String plainToken, String signature) {
    }
}
