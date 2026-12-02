package com.nnm.bot.warframe.runtime.config.riven;

import jakarta.annotation.PostConstruct;
import java.net.URI;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** WFSim 已发布榜单的来源、比较场景与单次响应容量。 */
@Getter
@Setter
@ConfigurationProperties("warframe.pull.riven-dps")
public class WarframeRivenDpsProperties {
    /** 是否读取第三方配装榜单，默认启用。 */
    private boolean enabled = true;
    /** Streamable HTTP 的服务根地址，由代理固定请求 /mcp。 */
    private URI baseUrl = URI.create("https://mcp.wfsim.app");
    /** 对比场景默认使用 WFSim 标准单体。 */
    private String ruler = "standard_single_target";
    /** 同场景内的对比模式为基础形态。 */
    private String mode = "base";
    /** 单次读取上限，默认 2 MiB。 */
    private int maxResponseBytes = 2 * 1024 * 1024;

    /** 校验来源地址、对比场景和响应容量。 */
    @PostConstruct
    public void validate() {
        if (baseUrl == null || baseUrl.getHost() == null || baseUrl.getUserInfo() != null || baseUrl.getQuery() != null
            || baseUrl.getFragment() != null
            || !("https".equalsIgnoreCase(baseUrl.getScheme()) || "http".equalsIgnoreCase(baseUrl.getScheme()))
            || ruler == null || !ruler.matches("[a-z0-9_]+") || mode == null || !mode.matches("[a-z0-9_]+")
            || maxResponseBytes < 1024 || maxResponseBytes > 4 * 1024 * 1024) {
            throw new IllegalArgumentException("Invalid warframe.pull.riven-dps configuration");
        }
    }
}
