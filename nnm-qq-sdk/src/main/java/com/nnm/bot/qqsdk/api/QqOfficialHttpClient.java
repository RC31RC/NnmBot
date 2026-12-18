package com.nnm.bot.qqsdk.api;

import com.nnm.bot.qqsdk.api.dto.QqOfficialApiResponseDTO.GatewayDTO;
import com.nnm.bot.qqsdk.config.QqOfficialConnection;
import com.nnm.bot.qqsdk.constant.QqOfficialApiEndpoint;
import com.nnm.bot.qqsdk.constant.QqOfficialHttpMethod;
import java.net.URI;
import java.util.Map;
import java.util.function.Supplier;

/** QQ 官方 API 客户端，负责 QQBot 授权及失效令牌的清理。 */
public final class QqOfficialHttpClient {
    private final QqOfficialTransport qqOfficialTransport;
    private final QqOfficialTokenClient qqOfficialTokenClient;
    private final QqOfficialConnection connection;
    private final String apiBase;

    /**
     * 初始化QQ 官方HTTP客户端持有的状态与依赖。
     *
     * @param qqOfficialTransport 传输
     * @param qqOfficialTokenClient {@code qqOfficialTokenClient}
     * @param connection 连接
     */
    public QqOfficialHttpClient(QqOfficialTransport qqOfficialTransport, QqOfficialTokenClient qqOfficialTokenClient,
        QqOfficialConnection connection) {
        this.qqOfficialTransport = qqOfficialTransport;
        this.qqOfficialTokenClient = qqOfficialTokenClient;
        this.connection = connection;
        this.apiBase = connection.apiBaseUrl().replaceAll("/+$", "");
    }

    /** 使用配置的 Gateway 地址，未配置时通过官方接口获取。 */
    public String gatewayUrl() {
        if (connection.gatewayUrl() != null && !connection.gatewayUrl().isBlank()) {
            return connection.gatewayUrl();
        }
        GatewayDTO gateway = new QqOfficialEndpointClient(this).call(QqOfficialApiEndpoint.GATEWAY_GET, Map.of(),
            Map.of(), null, GatewayDTO.class);
        return gateway == null ? null : gateway.url();
    }

    /**
     * 提前取得授权，实际提交前允许调用方再次确认应用连接所有权。
     *
     * @param method 请求方法
     * @param path 已编码的官方相对路径
     * @param body JSON 实体
     * @param responseType 接收的实体类型
     * @return 一次请求。收到 401 时仅使该请求所用的令牌失效
     */
    public <T> Supplier<T> prepare(QqOfficialHttpMethod method, String path, Object body, Class<T> responseType) {
        if (!path.startsWith("/") || path.startsWith("//") || path.indexOf('#') >= 0) {
            throw new IllegalArgumentException("QQ API 路径必须是官方相对路径");
        }
        URI uri = URI.create(apiBase + path);
        String token = qqOfficialTokenClient.getAccessToken();
        return () -> {
            try {
                return qqOfficialTransport.request(method, uri, Map.of("Authorization", "QQBot " + token), body,
                    responseType);
            } catch (QqOfficialHttpException exception) {
                if (exception.status() == 401) {
                    qqOfficialTokenClient.invalidate(token);
                }
                throw exception;
            }
        };
    }
}
