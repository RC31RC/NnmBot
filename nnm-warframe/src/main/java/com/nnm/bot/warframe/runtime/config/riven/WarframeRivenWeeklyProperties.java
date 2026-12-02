package com.nnm.bot.warframe.runtime.config.riven;

import cn.hutool.core.collection.CollUtil;
import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import java.net.URI;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 官方 PC 周紫卡统计的来源地址、刷新频率与解析预算。 */
@Getter
@Setter
@ConfigurationProperties(prefix = "warframe.pull.riven-weekly")
public class WarframeRivenWeeklyProperties {
    private Map<String, Source> sources = defaultSources();
    private Duration refreshInterval = Duration.ofHours(4);
    private Duration retryInterval = Duration.ofMinutes(10);
    private boolean enabled = true;
    private int maxRecords = 20_000;

    /**
     * 校验当前配置或输入是否满足业务约束。
     */
    @PostConstruct
    public void validate() {
        if (sources == null || !sources.keySet().equals(Set.of("pc")) || invalid(refreshInterval)
            || invalid(retryInterval) || maxRecords < 1 || maxRecords > 100_000) {
            throw new IllegalArgumentException("Invalid warframe.pull.riven-weekly configuration");
        }
        sources.forEach((platform, source) -> {
            if (source == null || CollUtil.isEmpty(source.urls)) {
                throw new IllegalArgumentException("Invalid official weekly Riven source: " + platform);
            }
            for (URI url : source.urls) {
                if (url == null || !List.of("https", "http").contains(url.getScheme()) || url.getHost() == null
                    || url.getUserInfo() != null || url.getFragment() != null) {
                    throw new IllegalArgumentException("Weekly Riven source requires an absolute HTTP URL");
                }
            }
        });
    }

    /**
     * 合并 Binder 创建的地址配置，允许只覆盖已登记来源的 URL。
     *
     * @param sources 来源。
     */
    public void setSources(Map<String, Source> sources) {
        if (sources == null) {
            this.sources = null;
            return;
        }
        Map<String, Source> merged = defaultSources();
        sources.forEach((platform, source) -> {
            Source defaults = merged.get(platform);
            if (source != null && defaults != null && source.urls == null) {
                source.urls = defaults.urls;
            }
            merged.put(platform, source);
        });
        this.sources = merged;
    }

    /**
     * 创建 PC 周紫卡接口的默认来源配置。
     *
     * @return 以本方法约定的业务键组织的数据映射。
     */
    private static Map<String, Source> defaultSources() {
        Map<String, Source> sources = new LinkedHashMap<>();
        Source source = new Source();
        source.urls = List.of(URI.create("https://www-static.warframe.com/repos/weeklyRivensPC.json"));
        sources.put("pc", source);
        return sources;
    }

    /**
     * 构造包含明确输入位置的解析失败异常。
     *
     * @param value 待处理的字段值。
     * @return 满足构造包含明确输入位置的解析失败异常时为真，否则为假。
     */
    private boolean invalid(Duration value) {
        return value == null || value.isNegative() || value.isZero();
    }

    /** 已登记的官方 PC 接口及按顺序尝试的地址。 */
    @Getter
    @Setter
    public static class Source {
        private List<URI> urls;

        /**
         * 返回官方 PC 周统计的来源编码，供快照和响应标记数据来源。
         *
         * @return 稳定的官方来源编码
         */
        public String getSourceCode() {
            return "WF_RUNTIME_RIVEN_WEEKLY_OFFICIAL_PC";
        }
    }
}
