package com.nnm.bot.qqsdk.config;

/**
 * QQ 官方机器人运行期连接参数。
 *
 * @param appId QQ 官方机器人应用 ID
 * @param clientSecret QQ 官方机器人应用密钥
 * @param tokenUrl 获取访问令牌的地址
 * @param apiBaseUrl QQ 官方机器人 API 基础地址
 * @param gatewayUrl QQ 官方机器人网关地址
 */
public record QqOfficialConnection(String appId, String clientSecret, String tokenUrl, String apiBaseUrl,
    String gatewayUrl) {
    /**
     * 生成省略认证凭据的连接诊断文本。
     *
     * @return 对象的诊断文本
     */
    @Override
    public String toString() {
        return "QqOfficialConnection[appId=" + appId + "]";
    }
}
