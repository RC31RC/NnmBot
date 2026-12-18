package com.nnm.bot.core.jmcomic.client;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;
import okhttp3.HttpUrl;
import okhttp3.Request;

/** 移动端请求签名与响应封包，查询、下载地址和匿名探活共用。 */
final class JmComicMobileProtocol {
    static final int MAX_METADATA_BYTES = 2 * 1024 * 1024;
    // JM 阅读器按章节编号分代，整包内图片不适用这组规则。
    private static final long FIRST_STRIP_CHAPTER = 220980;
    private static final long VARIABLE_STRIP_CHAPTER = 268850;
    private static final long SHORT_STRIP_CHAPTER = 421926;
    private static final String TOKEN_SALT = "18comicAPP";
    private static final String DATA_SALT = "185Hcomic3PAPP7R";
    private static final String USER_AGENT =
        "Mozilla/5.0 (Linux; Android 9; V1938CT Build/PQ3A.190705.11211812; wv) AppleWebKit/537.36"
            + " (KHTML, like Gecko) Version/4.0 Chrome/91.0.4472.114 Mobile Safari/537.36";

    /** 此类型通过静态成员使用，无需创建实例。 */
    private JmComicMobileProtocol() {}

    /**
     * 返回时间戳。
     *
     * @return 时间戳文本
     */
    static String timestamp() {
        return Long.toString(Instant.now().getEpochSecond());
    }

    /**
     * request构建器。
     *
     * @param url URL
     * @param timestamp 时间戳
     * @param version 版本
     * @return 构建器
     */
    static Request.Builder request(HttpUrl url, String timestamp, String version) {
        return new Request.Builder().url(url).header("token", md5Hex(timestamp + TOKEN_SALT))
            .header("tokenparam", timestamp + ',' + version).header("user-agent", USER_AGENT);
    }

    /**
     * 解码元数据。
     *
     * @param jsonObjectMapper JSON JSON 映射器
     * @param value 本次操作接收的值
     * @param timestamp 时间戳
     * @return JSON节点
     * @throws IOException 发生读取、写入或传输错误
     */
    static JsonNode decodeMetadata(ObjectMapper jsonObjectMapper, String value, String timestamp) throws IOException {
        return decode(jsonObjectMapper, value, timestamp + DATA_SALT);
    }

    /**
     * 返回解码。
     *
     * @param objectMapper JSON
     * @param value 本次操作接收的值
     * @param seed {@code seed}
     * @return JSON节点
     * @throws IOException 发生读取、写入或传输错误
     */
    static JsonNode decode(ObjectMapper objectMapper, String value, String seed) throws IOException {
        if (StrUtil.isBlank(value)) {
            throw new IOException("JM response payload missing");
        }
        try {
            byte[] key = md5Hex(seed).getBytes(StandardCharsets.US_ASCII);
            Cipher cipher = Cipher.getInstance("AES/ECB/PKCS5Padding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"));
            JsonNode jsonNode = objectMapper.readTree(cipher.doFinal(Base64.getDecoder().decode(value.strip())));
            if (jsonNode == null || (!jsonNode.isObject() && !jsonNode.isArray())) {
                throw new IOException("JM response payload has an unexpected shape");
            }
            return jsonNode;
        } catch (GeneralSecurityException | IllegalArgumentException failure) {
            throw new IOException("JM response payload could not be decoded", failure);
        }
    }

    /** 按 jmcomic-core 的阅读器规则计算分片数。散列末位取字符编码，不能转成十六进制数值。 */
    static int pageSegments(long chapterId, String filename) {
        int extension = filename.lastIndexOf('.');
        if (chapterId < FIRST_STRIP_CHAPTER || filename.substring(extension).equalsIgnoreCase(".gif")) {
            return 0;
        }
        if (chapterId < VARIABLE_STRIP_CHAPTER) {
            return 10;
        }
        String hash = md5Hex(chapterId + filename.substring(0, extension));
        int modulus = chapterId < SHORT_STRIP_CHAPTER ? 10 : 8;
        return 2 * (1 + hash.charAt(hash.length() - 1) % modulus);
    }

    /**
     * 返回{@code md5Hex}。
     *
     * @param value 本次操作接收的值
     * @return {@code md5Hex}文本
     */
    private static String md5Hex(String value) {
        try {
            return HexFormat.of()
                .formatHex(MessageDigest.getInstance("MD5").digest(value.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException failure) {
            throw new IllegalStateException("JDK 缺少 JM 协议所需的 MD5", failure);
        }
    }
}
