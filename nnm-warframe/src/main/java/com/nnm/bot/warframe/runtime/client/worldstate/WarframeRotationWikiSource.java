package com.nnm.bot.warframe.runtime.client.worldstate;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nnm.bot.common.http.HttpClient.TextResult;
import com.nnm.bot.warframe.persistent.official.client.github.GithubVersionRawData;
import com.nnm.bot.warframe.persistent.official.config.WarframeOfficialImportProperties;
import com.nnm.bot.warframe.runtime.client.WarframeRuntimeDataClient;
import com.nnm.bot.warframe.runtime.config.worldstate.WarframeRotationWikiProperties;
import com.nnm.bot.warframe.runtime.constant.WarframeWeaponVendor;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiRotationRawData;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiSnapshotRawData;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiSnapshotRawData.Report;
import jakarta.annotation.Resource;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** 按不可变提交拉取玩家上报。一次刷新发布一份快照，查询不触发下载。 */
@Component
@Slf4j
public class WarframeRotationWikiSource {
    static final String ACRITHIS = "acrithis";
    static final String DESCENDIA = "descendia";
    static final String TENET = "tenet";
    static final String CODA = "coda";
    private static final String FILE = "/data/latest/rotations.json";
    private static final String RAW = "application/vnd.github.raw+json";
    private static final String JSON = "application/json";
    private volatile Map<String, WikiRotationRawData> reports = Map.of();
    private String lastTag = "";

    /** 共用声明式 HTTP 客户端的连接、限流与响应体上限。 */
    @Resource
    private WarframeRuntimeDataClient warframeRuntimeDataClient;
    /** 仅共享发布基础设施，独立仓库不参与静态导入。 */
    @Resource
    private WarframeOfficialImportProperties warframeOfficialImportProperties;
    /** 动态轮换仓库与开关。 */
    @Resource
    private WarframeRotationWikiProperties warframeRotationWikiProperties;
    /** 绑定版本和各页结构。 */
    @Resource
    private ObjectMapper objectMapper;
    /** 当前轮次的校验时钟。 */
    @Resource(name = "warframeClock")
    private Clock clock;

    /** 标签单调递增。下载失败不推进版本，仍可查询同轮有效数据。 */
    public synchronized void refresh() {
        if (!warframeRotationWikiProperties.isEnabled())
            return;
        String repository = warframeRotationWikiProperties.getRepository();
        String api = warframeOfficialImportProperties.getApiBaseUrl() + "/repos/" + repository;
        try {
            GithubVersionRawData[] tags =
                read(URI.create(api + "/tags?per_page=1"), githubHeaders(JSON), GithubVersionRawData[].class);
            if (tags.length != 1 || tags[0].getName() == null || !tags[0].getName().matches("rotation-[0-9]{14}")
                || tags[0].getCommit() == null || tags[0].getCommit().getSha() == null
                || !tags[0].getCommit().getSha().matches("[0-9a-f]{40}"))
                throw new IllegalArgumentException("Invalid rotation version");
            if (tags[0].getName().compareTo(lastTag) <= 0)
                return;
            String sha = tags[0].getCommit().getSha();
            List<URI> mirrors = new ArrayList<>();
            for (URI cdn : warframeOfficialImportProperties.getCdnBaseUrls())
                mirrors.add(URI.create(cdn + "/gh/" + repository + "@" + sha + FILE));
            URI contents = URI.create(api + "/contents" + FILE + "?ref=" + sha);
            mirrors.add(contents);
            for (URI endpoint : mirrors) {
                try {
                    WikiSnapshotRawData snapshot =
                        read(endpoint, endpoint.equals(contents) ? githubHeaders(RAW) : Map.of("Accept", JSON),
                            WikiSnapshotRawData.class);
                    apply(snapshot);
                    lastTag = tags[0].getName();
                    log.info("轮换数据已刷新，版本={}，来源={}", lastTag, endpoint.getHost());
                    return;
                } catch (JsonProcessingException | RuntimeException failure) {
                    log.warn("轮换数据读取失败，来源={}", endpoint.getHost(), failure);
                }
            }
        } catch (JsonProcessingException | RuntimeException failure) {
            log.warn("轮换数据版本检查失败，保留同轮上报", failure);
        }
    }

    /** 仅 GitHub API 请求可携带令牌。 */
    private Map<String, String> githubHeaders(String accept) {
        String token = warframeOfficialImportProperties.getGithubToken();
        return token.isBlank() ? Map.of("Accept", accept)
            : Map.of("Accept", accept, "Authorization", "Bearer " + token);
    }

    /** 只接受成功的 JSON 正文，错误页交由下一个同版本镜像处理。 */
    private <T> T read(URI endpoint, Map<String, String> headers, Class<T> type) throws JsonProcessingException {
        TextResult response = warframeRuntimeDataClient.getText(endpoint, headers);
        if (!response.isSuccess() || response.body() == null
            || response.bytes() > warframeOfficialImportProperties.getMaxVersionResponseBytes())
            throw new IllegalArgumentException("Invalid rotation response");
        return objectMapper.readValue(response.body(), type);
    }

    /** 单页失败不覆盖旧值，过期项仍由查询时钟过滤。重复身份的快照视为协议错误。 */
    private void apply(WikiSnapshotRawData snapshot) {
        if (snapshot.schema() != 1 || snapshot.reports() == null || snapshot.reports().isEmpty()
            || snapshot.reports().size() > 4)
            throw new IllegalArgumentException("Invalid rotation snapshot");
        Map<String, WikiRotationRawData> updated = new HashMap<>(reports);
        Set<String> seen = new HashSet<>();
        Instant now = clock.instant();
        boolean accepted = false;
        boolean allExpired = true;
        for (Report report : snapshot.reports()) {
            if (report == null || report.kind() == null)
                throw new IllegalArgumentException("Missing rotation identity");
            String kind = report.kind();
            if (!seen.add(kind))
                throw new IllegalArgumentException("Duplicate rotation report");
            try {
                if (report.expiry() != null && !report.expiry().isAfter(now))
                    continue;
                allExpired = false;
                updated.put(kind, WikiRotationParser.parse(report, now));
                accepted = true;
            } catch (RuntimeException failure) {
                log.warn("忽略无效轮换记录，序号={}", seen.size(), failure);
            }
        }
        if (!accepted && !allExpired)
            throw new IllegalArgumentException("No current rotation reports");
        reports = Map.copyOf(updated);
    }

    /** 查询有效期内的言录使上报。 */
    public Optional<WikiRotationRawData> acrithis() {
        return current(ACRITHIS);
    }

    /** 必须与官方沉沦之地到期瞬间一致。 */
    public Optional<WikiRotationRawData> descendia(Instant expiry) {
        return current(DESCENDIA).filter(row -> row.expiry().equals(expiry));
    }

    /** 商人页面必须匹配本次轮换的截止时间和批次。 */
    public Optional<WikiRotationRawData> weapons(WarframeWeaponVendor vendor, Instant expiry, String batch) {
        return current(vendor == WarframeWeaponVendor.CODA ? CODA : TENET)
            .filter(row -> row.expiry().equals(expiry) && Objects.equals(row.batch(), batch));
    }

    /** 即使换轮后尚未刷新也不返回上轮数据。 */
    private Optional<WikiRotationRawData> current(String key) {
        return Optional.ofNullable(reports.get(key)).filter(row -> row.expiry().isAfter(clock.instant()));
    }
}
