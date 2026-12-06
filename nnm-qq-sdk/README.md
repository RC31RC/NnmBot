# QQ 官方机器人 Java SDK

`com.nnm:nnm-qq-sdk` 支持 Java 21，并以 Spring Web 的 `HttpExchange` 和 Spring 虚拟线程执行器作为应用接入方式。SDK 只定义 QQ 协议、HTTP 客户端、Gateway 入站执行器和素材上传能力，不依赖 `nnm-core`。JDK HTTP 传输仍可用于自定义接入和协议测试。

## HTTP 接口

`QqOfficialApiEndpoint` 收录官方接口索引的 48 个 HTTP 方法和路径，还保留 NnmBot 使用的频道消息及 Markdown 图片素材端点。使用 `QqOfficialEndpointClient.call` 传入端点、路径参数、查询参数、请求对象与响应类型。请求及响应 DTO 按消息、群管理、频道、菜单和面板组织。无返回体的接口使用 `Void.class`。

NnmBot 通过 `QqOfficialHttpExchange` 创建声明式代理，再由 `QqOfficialSpringTransport` 统一处理令牌、响应错误、限长、GET 重试和二进制签名流式上传，避免把大文件聚合到内存。

Spring Boot 应用使用 `QqOfficialGatewayProperties` 绑定 `nnm.bot.channels.qq.gateway`，其中 `inbound.concurrency` 和 `inbound.queue-capacity` 控制 SDK 入站虚拟线程执行器。

```java
ObjectMapper mapper = new ObjectMapper();
try (HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()) {
    QqOfficialRequestPolicy policy = new QqOfficialRequestPolicy(Duration.ofSeconds(15), 2 * 1024 * 1024, 3,
        Duration.ofMillis(500), Duration.ofSeconds(5));
    QqOfficialConnection config = new QqOfficialConnection(appId, secret, tokenUrl, apiBaseUrl, null);
    QqOfficialTransport transport = new JdkQqOfficialTransport(client, mapper, policy);
    QqOfficialTokenClient tokens = new QqOfficialTokenClient(transport, config);
    QqOfficialHttpClient http = new QqOfficialHttpClient(transport, tokens, config);
    QqOfficialEndpointClient api = new QqOfficialEndpointClient(http);
    QqOfficialUserDTO.CurrentUserDTO bot = api.call(QqOfficialApiEndpoint.CURRENT_USER_GET, Map.of(), Map.of(), null,
        QqOfficialUserDTO.CurrentUserDTO.class);
}
```

独立 JDK 传输对 GET 的网络失败、429 和 5xx 执行有界重试，并识别 `Retry-After`。写请求只提交一次。收到 401 时清除对应令牌，下一次调用重新取得令牌。群成员分页等接口仍受开放平台内邀、权限和场景限制。

## Gateway、Webhook 与上传

- `QqOfficialGatewaySession` 提供握手、Identify、心跳、Resume、重连、分片和事件回调。调用方提供有界建连执行器、入站事件执行器及定时器，可以用 `QqOfficialGatewayTimers.using` 适配 Java 调度器。协议回调只提交入站任务，事件监听器运行于 `QqOfficialGatewayExecutor`，满载直接拒绝。
- `QqOfficialGatewayEventType` 和 `QqOfficialGatewayCodec.decode` 提供官方索引的 22 个事件及其 Intent 和 DTO。监听器接收完整事件帧。按钮点击通过 `d.id` 确认，按钮触发的群聊回复通过帧外层 `id` 填入 `event_id`。事件载荷可由调用方按所需类型解码。 [互动事件响应](https://bot.q.qq.com/wiki/develop/api-v2/autogen/api/interactions_interaction_id.put.html) · [群聊消息发送](https://bot.q.qq.com/wiki/develop/api-v2/autogen/api/v2_groups_group_openid_messages.post.html)
- `QqOfficialWebhookSignature` 用于 op 13 地址验证，以及原始正文与时间戳的 Ed25519 校验。接入方提供自己的 HTTP 路由和事件幂等处理。
- `QqOfficialMediaUploader` 处理本地文件摘要、预上传、签名 PUT、逐片确认和合并。确认请求回填预上传响应中的分片编号。将 `QqOfficialMediaPartExecutor` 注册为 Spring Bean，即可在多个账号间共享有界分片工作池，由容器初始化和关闭。`QqOfficialMarkdownImages` 管理 Markdown 图片的申请、确认和删除。发送结果未知时的素材保留由接入方决定。
- NnmBot 通过 `QqOfficialSpringTransport` 复用应用的 `ClientHttpRequestFactory`，JSON 请求和签名分片上传都由 SDK 传输层处理。普通命令、群激活、成员写库、回复额度与资源清理由 NnmBot 的适配层处理。

QQ 协议来源见 [官方接口和事件索引](https://bot.q.qq.com/wiki/develop/api-v2/autogen/)、[API 调用指南](https://bot.q.qq.com/wiki/develop/api-v2/dev-prepare/api-call-guide.html)、[WebSocket 接入](https://bot.q.qq.com/wiki/develop/api-v2/dev-prepare/event-emit/websocket.html) 和 [Webhook 签名](https://bot.q.qq.com/wiki/develop/api-v2/dev-prepare/interface-framework/sign.html)。

QQ 群命令按钮使用互动回调。QQ 官方的指令按钮 `enter` 自动发送仅适用于单聊。群按钮事件和 ACK 的协议以[互动事件](https://bot.q.qq.com/wiki/develop/api-v2/autogen/event/interaction_create.html)及[发送群消息](https://bot.q.qq.com/wiki/develop/api-v2/autogen/api/v2_groups_group_openid_messages.post.html#schema-keyboard)为准。
