package com.nnm.bot.qqsdk.api;

import com.nnm.bot.qqsdk.constant.QqOfficialHttpMethod;
import java.net.URI;

import com.nnm.bot.qqsdk.constant.QqOfficialErrorCode;
import com.nnm.bot.qqsdk.config.QqOfficialConnection;
import com.nnm.bot.qqsdk.api.dto.QqOfficialTokenDTO;
import com.nnm.bot.qqsdk.api.dto.QqOfficialTokenRequestDTO;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;

/** 串行刷新并缓存 QQ 官方应用访问令牌。 */
public class QqOfficialTokenClient {
    private final ReentrantLock tokenLock = new ReentrantLock();

    private static final long DEFAULT_EXPIRES_IN_SECONDS = 7200;
    private static final long REFRESH_AHEAD_SECONDS = 300;

    private final QqOfficialTransport qqOfficialTransport;
    private final QqOfficialConnection connection;
    private String accessToken;
    private Instant refreshAt = Instant.MIN;

    /**
     * 初始化QQ 官方令牌客户端持有的状态与依赖。
     *
     * @param qqOfficialTransport HTTP客户端
     * @param connection 连接
     */
    public QqOfficialTokenClient(QqOfficialTransport qqOfficialTransport, QqOfficialConnection connection) {
        this.qqOfficialTransport = qqOfficialTransport;
        this.connection = connection;
    }

    /**
     * 返回有效令牌；进入提前刷新窗口后同步请求新令牌。
     *
     * @return 当前访问令牌
     */
    public String getAccessToken() {
        tokenLock.lock();
        try {
            if (accessToken != null && Instant.now().isBefore(refreshAt)) {
                return accessToken;
            }

            QqOfficialTokenDTO qqOfficialToken = qqOfficialTransport.request(QqOfficialHttpMethod.POST,
                URI.create(connection.tokenUrl()), Map.of(),
                new QqOfficialTokenRequestDTO(connection.appId(), connection.clientSecret()), QqOfficialTokenDTO.class);
            String token = qqOfficialToken == null ? null : qqOfficialToken.accessToken();
            if (token == null || token.isBlank()) {
                throw new QqOfficialException(QqOfficialErrorCode.TOKEN_MISSING);
            }
            long expiresIn =
                qqOfficialToken.expiresIn() == null ? DEFAULT_EXPIRES_IN_SECONDS : qqOfficialToken.expiresIn();
            accessToken = token;
            long ahead = Math.min(REFRESH_AHEAD_SECONDS, Math.max(0, expiresIn / 4));
            refreshAt = Instant.now().plusSeconds(Math.max(0, expiresIn - ahead));
            return token;
        } finally {
            tokenLock.unlock();
        }
    }

    /** 仅作废此次收到拒绝的令牌，保留其他请求已刷新的新令牌。 */
    void invalidate(String token) {
        tokenLock.lock();
        try {
            if (token.equals(accessToken)) {
                clear();
            }
        } finally {
            tokenLock.unlock();
        }
    }

    /** 清除令牌缓存，使下一次调用重新认证。 */
    public void clear() {
        tokenLock.lock();
        try {
            accessToken = null;
            refreshAt = Instant.MIN;
        } finally {
            tokenLock.unlock();
        }
    }

}
