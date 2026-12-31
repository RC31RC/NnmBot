package com.nnm.bot.warframe.runtime.client.worldstate;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.util.TokenBuffer;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nnm.bot.common.http.HttpClient.TextResult;
import com.nnm.bot.warframe.persistent.official.client.github.GithubVersionRawData;
import com.nnm.bot.warframe.persistent.official.config.WarframeOfficialImportProperties;
import com.nnm.bot.warframe.runtime.client.WarframeRuntimeDataClient;
import com.nnm.bot.warframe.runtime.config.jackson.WarframeInputBinding;
import com.nnm.bot.warframe.runtime.config.worldstate.WarframeRotationWikiProperties;
import com.nnm.bot.warframe.runtime.constant.WarframeWeaponVendor;
import com.nnm.bot.warframe.runtime.constant.WikiRefreshStatus;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiRotationRawData;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiSnapshotRawData;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiSnapshotRawData.Identity;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiSnapshotRawData.Observation;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiSnapshotRawData.Report;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiSnapshotRawData.Ware;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiSnapshotRawData.Wares;
import jakarta.annotation.Resource;
import java.io.IOException;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** 按不可变提交拉取玩家上报。一次刷新发布一份快照，查询不触发下载。 */
@Component
@Slf4j
public class WarframeRotationWikiSource {
    static final String NATAHGASA = "natahgasa";
    static final String ACRITHIS = "acrithis";
    static final String DESCENDIA = "descendia";
    static final String TENET = "tenet";
    static final String CODA = "coda";
    private static final String FILE = "/data/latest/rotations.json";
    private static final String RAW = "application/vnd.github.raw+json";
    private static final String JSON = "application/json";
    private volatile Map<String, Observation> reports = Map.of();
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
    /** 轮换专用绑定器，拒绝字符串和小数伪装的数量。 */
    private ObjectMapper rotationMapper;
    /** 当前轮次的校验时钟。 */
    @Resource(name = "warframeClock")
    private Clock clock;

    /** 复用应用的时间模块，仅对该来源启用严格的标量校验。 */
    @Resource
    public void setObjectMapper(ObjectMapper objectMapper) {
        rotationMapper = WarframeInputBinding.strictMapper(objectMapper);
    }

    /** 标签单调递增。下载失败不推进版本，仍可查询同轮有效数据。 */
    public synchronized WikiRefreshStatus refresh() {
        if (!warframeRotationWikiProperties.isEnabled())
            return WikiRefreshStatus.DISABLED;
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
                return WikiRefreshStatus.UNCHANGED;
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
                    return WikiRefreshStatus.UPDATED;
                } catch (JsonProcessingException | RuntimeException failure) {
                    log.warn("轮换数据读取失败，来源={}", endpoint.getHost(), failure);
                }
            }
        } catch (JsonProcessingException | RuntimeException failure) {
            log.warn("轮换数据版本检查失败，保留同轮上报", failure);
        }
        return WikiRefreshStatus.FAILED;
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
        return rotationMapper.readValue(response.body(), type);
    }

    /** 先隔离重复身份，再逐组绑定。只替换校验通过的组，同轮旧值仍可使用，换轮即失效。 */
    private void apply(WikiSnapshotRawData snapshot) {
        if (snapshot.schema() != 1 || snapshot.reports() == null || snapshot.reports().isEmpty())
            throw new IllegalArgumentException("Invalid rotation snapshot");
        Map<String, List<TokenBuffer>> groups = new HashMap<>();
        for (TokenBuffer fields : snapshot.reports()) {
            if (fields == null)
                continue;
            try {
                Identity identity = WikiRotationParser.bind(rotationMapper, fields, Identity.class);
                if (identity != null && identity.kind() != null && WikiRotationParser.supports(identity.kind()))
                    groups.computeIfAbsent(identity.kind(), ignored -> new ArrayList<>()).add(fields);
            } catch (IOException invalidIdentity) {
                log.warn("忽略无法识别来源的轮换分组", invalidIdentity);
            }
        }
        Map<String, Observation> updated = new HashMap<>(reports);
        Instant now = clock.instant();
        boolean accepted = false;
        boolean allExpired = !groups.isEmpty();
        for (Map.Entry<String, List<TokenBuffer>> group : groups.entrySet()) {
            String kind = group.getKey();
            if (group.getValue().size() != 1) {
                log.warn("忽略重复轮换分组，来源={}", kind);
                allExpired = false;
                continue;
            }
            try {
                Report report = WikiRotationParser.bind(rotationMapper, group.getValue().getFirst(), Report.class);
                if (report.expiry() != null && !report.expiry().isAfter(now))
                    continue;
                allExpired = false;
                Observation incoming = WikiRotationParser.parse(report, now, rotationMapper);
                updated.put(kind, supplement(kind, updated.get(kind), incoming));
                accepted = true;
            } catch (IOException | RuntimeException failure) {
                allExpired = false;
                log.warn("忽略无效轮换分组，来源={}", kind, failure);
            }
        }
        if (!accepted && !allExpired)
            throw new IllegalArgumentException("No current rotation reports");
        reports = Map.copyOf(updated);
    }

    /** 同一 GitHub 轮次可分批上报。新观测能修正同一位置，不能因某次缺项清空其它难度或商品。 */
    private static Observation supplement(String kind, Observation previous, Observation incoming) {
        if (previous == null || !previous.expiry().equals(incoming.expiry()))
            return incoming;
        if (previous instanceof Wares before && incoming instanceof Wares after) {
            Map<String, Ware> offers = new LinkedHashMap<>();
            after.offers().forEach(item -> offers.put(item.name(), item));
            before.offers().forEach(item -> offers.putIfAbsent(item.name(), item));
            return new Wares(after.expiry(), offers.values().stream().limit(9).toList());
        }
        if (!(previous instanceof WikiRotationRawData before) || !(incoming instanceof WikiRotationRawData after))
            return incoming;
        if (ACRITHIS.equals(kind)) {
            Map<String, WikiRotationRawData.Reward> offers = new LinkedHashMap<>();
            after.offers().forEach(item -> offers.put(item.name(), item));
            before.offers().forEach(item -> offers.putIfAbsent(item.name(), item));
            return new WikiRotationRawData(after.expiry(), Map.of(), offers.values().stream().limit(5).toList(), null,
                List.of());
        }
        if (!DESCENDIA.equals(kind))
            return incoming;
        Map<Integer, WikiRotationRawData.Floor> floors = new HashMap<>(before.floors());
        after.floors()
            .forEach((number, item) -> floors.merge(number, item,
                (old, fresh) -> new WikiRotationRawData.Floor(fresh.normal() == null ? old.normal() : fresh.normal(),
                    fresh.steelPath() == null ? old.steelPath() : fresh.steelPath())));
        return new WikiRotationRawData(after.expiry(), Map.copyOf(floors), List.of(), null, List.of());
    }

    /** 查询本周实际上架商品，不根据上周内容推断本周商品。 */
    public Optional<Wares> natahgasa() {
        return current(NATAHGASA, Wares.class);
    }

    /** 查询有效期内的言录使上报。 */
    public Optional<WikiRotationRawData> acrithis() {
        return current(ACRITHIS, WikiRotationRawData.class);
    }

    /** 必须与官方沉沦之地到期瞬间一致。 */
    public Optional<WikiRotationRawData> descendia(Instant expiry) {
        return current(DESCENDIA, WikiRotationRawData.class).filter(row -> row.expiry().equals(expiry));
    }

    /** 商人页面必须匹配本次轮换的截止时间和批次。 */
    public Optional<WikiRotationRawData> weapons(WarframeWeaponVendor vendor, Instant expiry, String batch) {
        return current(vendor == WarframeWeaponVendor.CODA ? CODA : TENET, WikiRotationRawData.class)
            .filter(row -> row.expiry().equals(expiry) && Objects.equals(row.batch(), batch));
    }

    /** 即使换轮后尚未刷新也不返回上轮数据。 */
    private <T extends Observation> Optional<T> current(String key, Class<T> type) {
        return Optional.ofNullable(reports.get(key)).filter(row -> row.expiry().isAfter(clock.instant()))
            .map(type::cast);
    }
}
