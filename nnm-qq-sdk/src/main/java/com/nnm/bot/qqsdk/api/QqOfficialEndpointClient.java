package com.nnm.bot.qqsdk.api;

import com.nnm.bot.qqsdk.constant.QqOfficialApiEndpoint;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Objects;
import java.util.StringJoiner;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/** 以官方目录中的方法和路径发起调用，统一编码路径参数和查询参数。 */
public final class QqOfficialEndpointClient {
    private static final Pattern PATH_PARAMETER = Pattern.compile("\\{([^{}]+)}");
    private final QqOfficialHttpClient qqOfficialHttpClient;

    /**
     * 初始化QQ 官方端点客户端持有的状态与依赖。
     *
     * @param qqOfficialHttpClient HTTP
     */
    public QqOfficialEndpointClient(QqOfficialHttpClient qqOfficialHttpClient) {
        this.qqOfficialHttpClient = Objects.requireNonNull(qqOfficialHttpClient);
    }

    /**
     * 调用官方端点，允许指定使用 SDK DTO、JsonNode 或调用方 DTO。
     *
     * @param endpoint 官方端点
     * @param parameters 路径占位符及其值
     * @param query 查询参数，可为空
     * @param body JSON 请求体，可为空
     * @param responseType 响应类型，无响应体时用 Void
     * @return 解码后的响应
     */
    public <T> T call(QqOfficialApiEndpoint endpoint, Map<String, ?> parameters, Map<String, ?> query, Object body,
        Class<T> responseType) {
        return prepare(endpoint, parameters, query, body, responseType).get();
    }

    /** 编码官方路径并提前准备授权，返回实际调用函数。 */
    public <T> Supplier<T> prepare(QqOfficialApiEndpoint endpoint, Map<String, ?> parameters, Map<String, ?> query,
        Object body, Class<T> responseType) {
        String path = PATH_PARAMETER.matcher(endpoint.pathTemplate()).replaceAll(match -> {
            String name = match.group(1);
            Object value = parameters.get(name);
            if (value == null || value.toString().isBlank() || ".".equals(value) || "..".equals(value)) {
                throw new IllegalArgumentException("缺少或无效的 QQ 路径参数 " + name);
            }
            return encode(value.toString());
        });
        if (query != null && !query.isEmpty()) {
            StringJoiner pairs = new StringJoiner("&");
            query.forEach((name, value) -> {
                if (value != null) {
                    pairs.add(encode(name) + "=" + encode(value.toString()));
                }
            });
            if (pairs.length() > 0) {
                path += "?" + pairs;
            }
        }
        return qqOfficialHttpClient.prepare(endpoint.method(), path, body, responseType);
    }

    /**
     * 返回编码。
     *
     * @param value 本次操作接收的值
     * @return 编码文本
     */
    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
