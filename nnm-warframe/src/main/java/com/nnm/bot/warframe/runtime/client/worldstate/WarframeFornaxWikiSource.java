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
import com.nnm.bot.warframe.runtime.pojo.query.worldstate.WarframeFornaxRoundQuery;
import com.nnm.bot.warframe.runtime.rawdata.bounty.FornaxWorldStatePageRawData;
import com.nnm.bot.warframe.runtime.rawdata.bounty.FornaxWorldStatePageRawData.Group;
import com.nnm.bot.warframe.runtime.rawdata.bounty.FornaxWorldStatePageRawData.Job;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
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
    private static final int JOBS_PER_SITE = 4;
    private static final int CLOCK_TOLERANCE_SECONDS = 30;

    /** 共享 HTTP 客户端提供超时与响应大小约束。 */
    @Resource
    private HttpClient httpClient;
    /** 赏金补充接口的 HTTP 声明。 */
    @Resource
    private WarframeFornaxWikiHttpExchange warframeFornaxWikiHttpExchange;
    /** 熔城补充开关和来源地址。 */
    @Resource
    private WarframeBountyCycleProperties warframeBountyCycleProperties;
    /** 用于读取页面结构和保留类型校验的 Jackson 配置。 */
    @Resource
    private ObjectMapper objectMapper;
    private ObjectReader inputReader;
    private Round currentRound;

    /** 建立独立绑定器，防止错误的页面字段类型被隐式转换。 */
    @PostConstruct
    void initialize() {
        // initialData 是页面帧的子对象，绑定完成后仍需继续读取该帧。
        inputReader = WarframeInputBinding.strictMapper(objectMapper).readerFor(FornaxWorldStatePageRawData.class)
            .without(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    }

    /** 仅在官方轮次和已采纳据点均未变化时复用任务，失败时交给下次世界状态刷新重试。 */
    public synchronized List<Group> find(WarframeFornaxRoundQuery warframeFornaxRoundQuery, Instant now) {
        Instant activation = warframeFornaxRoundQuery.activation();
        Instant expiry = warframeFornaxRoundQuery.expiry();
        if (!warframeBountyCycleProperties.isEnabled() || !warframeBountyCycleProperties.isFornaxWikiEnabled()
            || warframeFornaxRoundQuery.siteTags().isEmpty() || activation == null || expiry == null
            || activation.isAfter(now) || !expiry.isAfter(now)) {
            return List.of();
        }
        if (currentRound != null && !currentRound.query().equals(warframeFornaxRoundQuery))
            currentRound = null;
        if (currentRound != null && currentRound.complete())
            return currentRound.groups();
        List<Group> previous = currentRound == null ? List.of() : currentRound.groups();
        URI source = warframeBountyCycleProperties.getFornaxWikiUrl();
        try {
            HttpResult response = httpClient.executeGetOnce(source.toString(), this::fetchUtf8);
            if (!response.isSuccess()) {
                log.warn("熔城补充任务请求失败，等待下次轮询 HTTP状态={}", response.statusCode());
                return previous;
            }
            List<Group> groups = readRound(response.body(), warframeFornaxRoundQuery, now);
            if (groups.isEmpty())
                return previous;
            // 路线完整但仍缺条件时允许展示，下一次主轮询继续补齐。
            boolean complete = groups.stream().flatMap(group -> group.jobs().stream())
                .allMatch(job -> StrUtil.isNotBlank(job.challenge()) && !"$undefined".equals(job.challenge()));
            currentRound = new Round(warframeFornaxRoundQuery, groups, complete);
            return groups;
        } catch (IOException | RuntimeException failure) {
            log.warn("熔城补充任务读取失败，等待下次轮询", failure);
            return previous;
        }
    }

    /** 页面响应没有声明字符集，按 RSC 的 UTF-8 字节解码中文任务名。 */
    private ResponseEntity<String> fetchUtf8() {
        ResponseEntity<byte[]> response = warframeFornaxWikiHttpExchange.fetch("1");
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

    /** 从页面的数据帧中绑定快照并核对国际服、语言、毫秒轮次及全部指定据点。 */
    List<Group> readRound(String body, WarframeFornaxRoundQuery warframeFornaxRoundQuery, Instant now)
        throws IOException {
        Instant activation = warframeFornaxRoundQuery.activation();
        Instant expiry = warframeFornaxRoundQuery.expiry();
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
        Map<String, Group> groups = new LinkedHashMap<>();
        for (Group group : snapshot.bounties().groups()) {
            if (group == null || group.tag() == null || !warframeFornaxRoundQuery.siteTags().contains(group.tag())) {
                continue;
            }
            if (StrUtil.isBlank(group.name()) || group.jobs() == null || group.jobs().size() != JOBS_PER_SITE
                || !group.jobs().stream().allMatch(WarframeFornaxWikiSource::validJob)
                || groups.putIfAbsent(group.tag(),
                    new Group(group.tag(), group.name(), List.copyOf(group.jobs()))) != null) {
                return List.of();
            }
        }
        // 同页还包含其他集团的任务，只保留指定的据点，并沿用页面顺序。
        return groups.keySet().equals(warframeFornaxRoundQuery.siteTags()) ? List.copyOf(groups.values()) : List.of();
    }

    /** 条件允许缺失，路线和任务类型须完整。 */
    private static boolean validJob(Job job) {
        return job != null && !StrUtil.hasBlank(job.node(), job.mission());
    }

    /** 单个有效轮次的本地快照，不跨官方轮换保留数据。 */
    private record Round(WarframeFornaxRoundQuery query, List<Group> groups, boolean complete) {
    }
}
