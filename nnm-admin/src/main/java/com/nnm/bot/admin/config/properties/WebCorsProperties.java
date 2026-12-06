package com.nnm.bot.admin.config.properties;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.text.CharSequenceUtil;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * 管理端跨域配置。
 *
 * <p>
 * 来源必须显式配置，避免使用 {@code *} 放大管理接口的暴露范围。
 * </p>
 */
@ConfigurationProperties(prefix = "nnm.web.cors")
public class WebCorsProperties {

    private List<String> allowedOrigins = new ArrayList<>(List.of("http://localhost:3006", "http://127.0.0.1:3006"));

    private List<String> allowedOriginPatterns = new ArrayList<>();

    private List<String> allowedMethods = new ArrayList<>(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));

    private List<String> allowedHeaders = new ArrayList<>(List.of("*"));

    private boolean allowCredentials;

    private long maxAge = 3600;

    /**
     * 读取允许的源地址。
     *
     * @return 匹配到的字符串列表
     */
    public List<String> getAllowedOrigins() {
        return allowedOrigins;
    }

    /**
     * 设置允许的源地址。
     *
     * @param allowedOrigins 允许的源地址
     */
    public void setAllowedOrigins(List<String> allowedOrigins) {
        this.allowedOrigins = normalize(allowedOrigins);
    }

    /**
     * 读取允许的源地址模式。
     *
     * @return 匹配到的字符串列表
     */
    public List<String> getAllowedOriginPatterns() {
        return allowedOriginPatterns;
    }

    /**
     * 设置允许的源地址模式。
     *
     * @param allowedOriginPatterns 允许的源地址模式
     */
    public void setAllowedOriginPatterns(List<String> allowedOriginPatterns) {
        this.allowedOriginPatterns = normalize(allowedOriginPatterns);
    }

    /**
     * 读取允许的 HTTP 方法。
     *
     * @return 匹配到的字符串列表
     */
    public List<String> getAllowedMethods() {
        return allowedMethods;
    }

    /**
     * 设置允许的 HTTP 方法。
     *
     * @param allowedMethods 允许的 HTTP 方法
     */
    public void setAllowedMethods(List<String> allowedMethods) {
        this.allowedMethods = normalize(allowedMethods);
    }

    /**
     * 读取允许传入的 HTTP 标头。
     *
     * @return 匹配到的字符串列表
     */
    public List<String> getAllowedHeaders() {
        return allowedHeaders;
    }

    /**
     * 设置允许传入的 HTTP 标头。
     *
     * @param allowedHeaders 允许传入的 HTTP 标头
     */
    public void setAllowedHeaders(List<String> allowedHeaders) {
        this.allowedHeaders = normalize(allowedHeaders);
    }

    /**
     * 判断允许携带凭据是否成立。
     *
     * @return 允许携带凭据是否成立
     */
    public boolean isAllowCredentials() {
        return allowCredentials;
    }

    /**
     * 更新允许携带凭据。
     *
     * @param allowCredentials 是否凭据
     */
    public void setAllowCredentials(boolean allowCredentials) {
        this.allowCredentials = allowCredentials;
    }

    /**
     * 读取最长有效期。
     *
     * @return 最长有效期
     */
    public long getMaxAge() {
        return maxAge;
    }

    /**
     * 更新最长有效期。
     *
     * @param maxAge 最长有效期
     */
    public void setMaxAge(long maxAge) {
        this.maxAge = maxAge;
    }

    /**
     * 返回符合当前条件的规范化集合。
     *
     * @param values 值集合
     * @return 匹配到的字符串列表
     */
    private List<String> normalize(List<String> values) {
        if (CollUtil.isEmpty(values)) {
            return new ArrayList<>();
        }
        return values.stream().filter(CharSequenceUtil::isNotBlank).map(CharSequenceUtil::trim).toList();
    }
}
