package com.nnm.bot.warframe.runtime.client.worldstate;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import com.nnm.bot.common.http.HttpClient;
import com.nnm.bot.common.http.HttpClient.HttpResult;
import com.nnm.bot.warframe.runtime.client.worldstate.exchange.WarframeFornaxWikiHttpExchange;
import com.nnm.bot.warframe.runtime.config.jackson.WarframeInputBinding;
import com.nnm.bot.warframe.runtime.config.worldstate.WarframeBountyCycleProperties;
import com.nnm.bot.warframe.runtime.rawdata.bounty.FornaxWorldStatePageRawData;
import com.nnm.bot.warframe.runtime.rawdata.bounty.FornaxWorldStatePageRawData.Group;
import com.nnm.bot.warframe.runtime.rawdata.bounty.FornaxWorldStatePageRawData.Job;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

/** 临时熔城数据适配器。页面只提供任务明细，官方数据决定生效轮次。 */
@Slf4j
@Component
public class WarframeFornaxWikiSource {
    private static final String INITIAL_DATA = "initialData";
    private static final List<String> SITES = List.of("TauFornaxDocks", "TauFornaxJunkyard", "TauFornaxCasino");
    private static final int JOBS_PER_SITE = 4;
    private static final int CLOCK_TOLERANCE_SECONDS = 30;

    /** 共享 HTTP 客户端提供超时与响应大小约束。 */
    @Resource
    private HttpClient httpClient;
    /** 赏金补充接口的 HTTP 声明。 */
    @Resource
    private WarframeFornaxWikiHttpExchange httpExchange;
    /** 熔城补充开关和来源地址。 */
    @Resource
    private WarframeBountyCycleProperties warframeBountyCycleProperties;
    /** 用于读取页面结构和保留类型校验的 Jackson 配置。 */
    @Resource
    private ObjectMapper jsonObjectMapper;
    private ObjectReader inputReader;
    private volatile Round currentRound;

    /** 建立独立绑定器，防止错误的页面字段类型被隐式转换。 */
    @PostConstruct
    void initialize() {
        // initialData 是页面帧的子对象，绑定完成后仍需继续读取该帧。
        inputReader = WarframeInputBinding.strictMapper(jsonObjectMapper).readerFor(FornaxWorldStatePageRawData.class)
            .without(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    }

    /** 只在当前官方轮次内读取任务。缓存同一轮的已校验结果，失败时交给下次世界状态刷新重试。 */
    public List<Group> find(Instant activation, Instant expiry, Instant now) {
        if (!warframeBountyCycleProperties.isEnabled() || !warframeBountyCycleProperties.isFornaxWikiEnabled()
            || activation == null || expiry == null || activation.isAfter(now) || !expiry.isAfter(now)) {
            return List.of();
        }
        Round cached = currentRound;
        if (cached != null && cached.activation().equals(activation) && cached.expiry().equals(expiry)) {
            return cached.groups();
        }
        URI source = warframeBountyCycleProperties.getFornaxWikiUrl();
        try {
            HttpResult response = httpClient.executeGetOnce(source.toString(), this::fetchUtf8);
            if (!response.isSuccess()) {
                log.warn("熔城补充任务请求失败，保留官方轮换 HTTP状态={}", response.statusCode());
                return List.of();
            }
            List<Group> groups = readRound(response.body(), activation, expiry, now);
            if (!groups.isEmpty()) {
                currentRound = new Round(activation, expiry, groups);
            }
            return groups;
        } catch (IOException | RuntimeException failure) {
            log.warn("熔城补充任务读取失败，保留官方轮换", failure);
            return List.of();
        }
    }

    /** 页面响应没有声明字符集，按 RSC 的 UTF-8 字节解码中文任务名。 */
    private ResponseEntity<String> fetchUtf8() {
        ResponseEntity<byte[]> response = httpExchange.fetch("1");
        byte[] bytes = response.getBody();
        return new ResponseEntity<>(bytes == null ? "" : new String(bytes, StandardCharsets.UTF_8),
            response.getHeaders(), response.getStatusCode());
    }

    /** 仅读取熔城赏金帧，出现多份快照时不猜测归属。 */
    private FornaxWorldStatePageRawData readPage(String body) throws IOException {
        FornaxWorldStatePageRawData snapshot = null;
        for (String frame : body.split("\n")) {
            int separator = frame.indexOf(':');
            if (separator < 1 || !frame.contains("\"initialData\":") || !frame.contains("\"bounties\":")) {
                continue;
            }
            try (JsonParser parser = inputReader.createParser(frame.substring(separator + 1))) {
                while (parser.nextToken() != null) {
                    if (parser.currentToken() != JsonToken.FIELD_NAME || !INITIAL_DATA.equals(parser.currentName())
                        || parser.nextToken() != JsonToken.START_OBJECT) {
                        continue;
                    }
                    if (snapshot != null)
                        return null;
                    snapshot = inputReader.readValue(parser);
                }
            }
        }
        return snapshot;
    }

    /** 从页面的数据帧中绑定快照并核对国际服、语言、毫秒轮次和三个据点。 */
    List<Group> readRound(String body, Instant activation, Instant expiry, Instant now) throws IOException {
        if (StrUtil.isBlank(body)) {
            return List.of();
        }
        FornaxWorldStatePageRawData snapshot = readPage(body);
        if (snapshot == null || !"intl".equals(snapshot.server()) || !"zh".equals(snapshot.lang())
            || snapshot.timestamp() == null || snapshot.timestamp() < activation.toEpochMilli()
            || snapshot.timestamp() >= expiry.toEpochMilli()
            || snapshot.timestamp() > now.plusSeconds(CLOCK_TOLERANCE_SECONDS).toEpochMilli()
            || snapshot.bounties() == null || snapshot.bounties().expiry() == null
            || snapshot.bounties().expiry() != expiry.toEpochMilli() || snapshot.bounties().groups() == null) {
            return List.of();
        }
        Map<String, Group> groups = new HashMap<>();
        for (Group group : snapshot.bounties().groups()) {
            if (group == null || group.tag() == null || !SITES.contains(group.tag())) {
                continue;
            }
            if (StrUtil.isBlank(group.name()) || group.jobs() == null || group.jobs().size() != JOBS_PER_SITE
                || !group.jobs().stream().allMatch(WarframeFornaxWikiSource::validJob)
                || groups.putIfAbsent(group.tag(), new Group(group.tag(), group.name(), List.copyOf(group.jobs()))) != null) {
                return List.of();
            }
        }
        return groups.size() == SITES.size() ? SITES.stream().map(groups::get).toList() : List.of();
    }

    /** 确认单条赏金具有可展示的任务和附加条件。 */
    private static boolean validJob(Job job) {
        return job != null && !StrUtil.hasBlank(job.node(), job.mission(), job.challenge());
    }

    /** 单个有效轮次的本地快照，不跨官方轮换保留数据。 */
    private record Round(Instant activation, Instant expiry, List<Group> groups) {
    }
}
