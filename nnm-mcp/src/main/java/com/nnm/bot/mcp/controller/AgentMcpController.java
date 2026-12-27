package com.nnm.bot.mcp.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.nnm.bot.mcp.config.AgentProperties;
import com.nnm.bot.mcp.pojo.dto.AgentSessionDTO;
import com.nnm.bot.mcp.service.AgentService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 本机无状态 MCP Streamable HTTP 的 JSON 响应模式，不开放浏览器跨域或服务器推送。 */
@RestController
@RequestMapping("/mcp")
public class AgentMcpController {
    private static final int MAX_BYTES = 16384;
    private static final String PROTOCOL = "2025-06-18";
    /** 当前请求必须属于一个仍在执行的委托。 */
    @Resource
    private AgentService agentService;
    /** JSON-RPC 保留原始字符串或整数请求编号。 */
    @Resource
    private ObjectMapper objectMapper;

    /** 共享凭据只用于认证 AstrBot 服务。 */
    @Resource
    private AgentProperties agentProperties;

    /** 拒绝浏览器直连，避免把服务凭据交给前端。 */
    private static String bearer(HttpServletRequest request) {
        String authorization = request.getHeader("Authorization");
        if (!List.of("127.0.0.1", "::1", "0:0:0:0:0:0:0:1").contains(request.getRemoteAddr())
            || request.getHeader("Origin") != null || authorization == null || !authorization.startsWith("Bearer "))
            return "";
        return authorization.substring(7);
    }

    /** 仅受信任的插件能转交本条群事件及发送者角色。命令权限、群成员绑定和费用由服务端决定。 */
    @PostMapping("/session")
    public ResponseEntity<String> open(HttpServletRequest request, @Valid @RequestBody AgentSessionDTO agentSessionDTO)
        throws IOException {
        String secret = agentProperties.getSecret();
        if (secret.isBlank() || !MessageDigest.isEqual(secret.getBytes(StandardCharsets.UTF_8),
            bearer(request).getBytes(StandardCharsets.UTF_8)))
            return ResponseEntity.status(403).build();
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON)
            .body(objectMapper.writeValueAsString(agentService.openSession(agentSessionDTO)));
    }

    /** 仅销毁调用方当前持有的令牌。 */
    @PostMapping("/close")
    public ResponseEntity<Void> close(HttpServletRequest request) {
        String token = bearer(request);
        if (token.isBlank())
            return ResponseEntity.status(403).build();
        agentService.closeSession(token);
        return ResponseEntity.noContent().build();
    }

    /** 先校验令牌再读取有限长度正文，协议异常不泄露调用上下文。 */
    @PostMapping(value = "/nnm", consumes = MediaType.APPLICATION_JSON_VALUE,
        produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> post(HttpServletRequest request) throws IOException {
        String token = bearer(request);
        if (token.isBlank())
            return ResponseEntity.status(403).build();
        if (!agentService.active(token))
            return ResponseEntity.status(401).build();
        byte[] body = request.getInputStream().readNBytes(MAX_BYTES + 1);
        if (body.length > MAX_BYTES)
            return ResponseEntity.status(413).build();
        JsonNode rpc;
        try {
            rpc = objectMapper.readTree(body);
        } catch (IOException malformed) {
            return ResponseEntity.badRequest().build();
        }
        if (rpc == null || !rpc.isObject() || !"2.0".equals(rpc.path("jsonrpc").asText()))
            return ResponseEntity.badRequest().build();
        String method = rpc.path("method").asText();
        if (method.startsWith("notifications/") && !rpc.has("id"))
            return ResponseEntity.accepted().build();
        JsonNode id = rpc.path("id");
        if (!(id.isIntegralNumber() || id.isTextual()) || id.asText().length() > 128 || id.asText().isBlank())
            return ResponseEntity.badRequest().build();
        ObjectNode response = objectMapper.createObjectNode().put("jsonrpc", "2.0");
        response.set("id", id);
        JsonNode params = rpc.path("params");
        try {
            switch (method) {
                case "initialize" -> response.putPOJO("result", Map.of("protocolVersion", PROTOCOL, "serverInfo",
                    Map.of("name", "nnm-mcp", "version", "1.0"), "capabilities", Map.of("tools", Map.of())));
                case "ping" -> response.putObject("result");
                case "tools/list" -> response.putPOJO("result", Map.of("tools", agentService.listTools(token)));
                case "tools/call" -> {
                    JsonNode arguments =
                        params.has("arguments") ? params.get("arguments") : objectMapper.createObjectNode();
                    if (!arguments.isObject() || !params.path("name").isTextual())
                        throw new IllegalArgumentException("参数格式错误");
                    JsonNode result =
                        agentService.invoke(token, id.toString(), params.get("name").textValue(), arguments);
                    ObjectNode output = response.putObject("result");
                    output.put("isError", "REJECTED".equals(result.path("status").asText()));
                    output.set("structuredContent", result);
                    output.putArray("content").addObject().put("type", "text").put("text", result.toString());
                }
                default -> response.putObject("error").put("code", -32601).put("message", "Method not found");
            }
        } catch (IllegalArgumentException invalid) {
            response.putObject("error").put("code", -32602).put("message", "Invalid or expired tool request");
        }
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON)
            .body(objectMapper.writeValueAsString(response));
    }
}
