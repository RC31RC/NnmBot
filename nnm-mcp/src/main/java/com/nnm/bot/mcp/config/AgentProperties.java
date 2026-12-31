package com.nnm.bot.mcp.config;

import jakarta.annotation.PostConstruct;
import java.time.Duration;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** 本机 MCP 授权配置。共享密钥为空时拒绝签发会话。 */
@Getter
@Setter
@Component
@ConfigurationProperties("nnm.agent")
public class AgentProperties {
    /** 两端约定的随机密钥，至少 32 字符。 */
    private String secret = "";
    /** 各工具组的开放范围。关闭某组会同时影响目录、调用和待确认操作。 */
    private final Tools tools = new Tools();

    /** 具体工具仍需登记在 AgentTool 中，管理能力额外校验后台权限。 */
    @Getter
    @Setter
    public static class Tools {
        /** 世界状态及轮换查询。 */
        private boolean worldState = true;
        /** 玩家市场、行情和交易查询。 */
        private boolean market = true;
        /** Wiki 页面、遗物、配装、翻译和紫卡分析。 */
        private boolean wiki = true;
        /** 已采纳的物品身份、属性、配方及掉落资料，独立于 Wiki 链接。 */
        private boolean catalog = true;
        /** 本人订阅及取消。 */
        private boolean subscription = true;
        /** 已授权维护者刷新、补录。 */
        private boolean maintenance = true;
    }

    /** 浏览器一次性委托票据的有效时间。 */
    private Duration ticketTtl = Duration.ofSeconds(30);
    /** 原始群消息去重窗口，跨连接重放共享。 */
    private Duration receiptTtl = Duration.ofMinutes(15);
    /** 包括所有工具调用的一轮总超时。 */
    private Duration timeout = Duration.ofSeconds(60);
    /** 每轮允许的不同工具调用总数。 */
    private int maxCalls = 6;
    /** 自动查询可花费的累计积分上限。 */
    private long maxPoints = 20;
    /** 身份委托及确认记录各自的容量上限。 */
    private int capacity = 512;
    /** 群成员授权后台的有效时间。 */
    private Duration delegationTtl = Duration.ofMinutes(15);
    /** 订阅提案的有效时间。轮换补录由普通命令统一管理。 */
    private Duration confirmationTtl = Duration.ofMinutes(2);

    /** 防止无意间将回调令牌送到远端，拒绝无界配置。 */
    @PostConstruct
    void validate() {
        if (!secret.isBlank() && secret.length() < 32 || ticketTtl.toSeconds() < 1 || receiptTtl.compareTo(timeout) < 0
            || maxCalls < 1 || maxCalls > 16 || maxPoints < 0 || capacity < 1 || timeout.toSeconds() < 1
            || timeout.toSeconds() > 180 || delegationTtl.toSeconds() < 1 || confirmationTtl.toSeconds() < 1)
            throw new IllegalStateException("请检查 nnm.agent 的密钥、时限和资源预算");
    }
}
