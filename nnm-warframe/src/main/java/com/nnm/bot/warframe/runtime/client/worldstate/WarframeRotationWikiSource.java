package com.nnm.bot.warframe.runtime.client.worldstate;

import com.nnm.bot.common.http.HttpClient;
import com.nnm.bot.common.http.HttpClient.HttpResult;
import com.nnm.bot.warframe.runtime.client.worldstate.exchange.WarframeEnglishWikiHttpExchange;
import com.nnm.bot.warframe.runtime.config.worldstate.WarframeRotationWikiProperties;
import com.nnm.bot.warframe.runtime.constant.WarframeWeaponVendor;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiRotationRawData;
import jakarta.annotation.Resource;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Clock;
import java.util.HashMap;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** 后台刷新可重建的玩家上报。每个来源只保留一轮，查询不发起网络访问。 */
@Component
@Slf4j
public class WarframeRotationWikiSource {
    private static final String ACRITHIS = AcrithisOfferingsParser.PAGE;
    private static final String DESCENDIA = "Descendia";
    private static final String TENET = "Ergo_Glast";
    private static final String CODA = "Eleanor_Nightingale";
    private static final List<String> PAGES = List.of(DESCENDIA, ACRITHIS, TENET, CODA);
    private static final String CF_MITIGATED = "cf-mitigated";
    private static final String CHALLENGE = "challenge";
    private final Map<String, Instant> nextCheck = new HashMap<>();
    /** 同一个文件在未修改时不用每五分钟重新解析。 */
    private final Map<Path, FileTime> loadedFiles = new HashMap<>();
    private int nextPage;
    private Instant retryAt = Instant.MIN;
    private final Map<String, WikiRotationRawData> reports = new ConcurrentHashMap<>();

    /** 统一请求频率和响应错误处理。 */
    @Resource
    private HttpClient httpClient;
    /** 英文表格端点。 */
    @Resource
    private WarframeEnglishWikiHttpExchange english;
    /** 英文站点请求范围和开关。 */
    @Resource
    private WarframeRotationWikiProperties properties;
    /** 本机 UTC 校验时钟。 */
    @Resource(name = "warframeClock")
    private Clock clock;

    /** 每次仅取一页。整个站点共享冷却时间，失败不清除同轮有效结果。 */
    public synchronized void refresh() {
        if (!properties.isEnabled())
            return;
        Instant started = clock.instant();
        for (String key : PAGES) {
            String basename = key.replace('/', '_');
            readSavedReport(key, properties.getReportDirectory().resolve(basename + ".html"), started);
            readSavedReport(key, properties.getReportDirectory().resolve(basename + ".txt"), started);
        }
        if (!properties.isHttpEnabled() || started.isBefore(retryAt))
            return;
        String page = duePage(started);
        if (page == null)
            return;
        try {
            String url = properties.getBaseUrl().resolve("/w/" + page).toString();
            HttpResult response = httpClient.executeGetOnce(url, () -> switch (page) {
                case DESCENDIA -> english.descendia();
                case ACRITHIS -> english.acrithis();
                case TENET -> english.tenet();
                case CODA -> english.coda();
                default -> throw new IllegalStateException("未定义的英文 Wiki 页面");
            });
            Instant now = clock.instant();
            boolean challenge = CHALLENGE.equalsIgnoreCase(response.headers().getFirst(CF_MITIGATED));
            Duration retryAfter = response.retryAfter(now);
            if (challenge || response.statusCode() == HttpStatus.FORBIDDEN.value() || response.isTooManyRequests()
                || (!response.isSuccess() && retryAfter != null)) {
                Duration delay = properties.getBlockedDelay();
                if (retryAfter != null && retryAfter.compareTo(delay) > 0)
                    delay = retryAfter;
                retryAt = delay.compareTo(Duration.between(now, Instant.MAX)) >= 0 ? Instant.MAX : now.plus(delay);
                log.info("英文 Wiki 暂停轮换读取，页面={}，HTTP={}，需要验证={}，下次允许时间={}",
                    page, response.statusCode(), challenge, retryAt);
                return;
            }
            if (response.isSuccess())
                WarframeWikiTableParser.read(response.body(), page, now).ifPresent(row -> remember(page, row, now));
        } catch (RuntimeException failure) {
            log.debug("英文 Wiki 轮换表未更新，页面={}", page, failure);
        }
    }

    /** 逐页跳过同轮缓存，全部已命中时本次不访问英文站。 */
    private String duePage(Instant now) {
        for (int i = 0; i < PAGES.size(); i++) {
            String page = PAGES.get(nextPage);
            nextPage = (nextPage + 1) % PAGES.size();
            if (!now.isBefore(nextCheck.getOrDefault(page, Instant.MIN)))
                return page;
        }
        return null;
    }

    /** 上报可能更正，最迟到换轮必须重查，绝不顺延旧报告。 */
    private void remember(String page, WikiRotationRawData report, Instant now) {
        reports.put(page, report);
        Instant check = now.plus(properties.getReportInterval());
        nextCheck.put(page, check.isBefore(report.expiry()) ? check : report.expiry());
    }

    /** 仅接收手工保存的公开内容，和 HTTP 响应共用格式、时间及下游身份校验。 */
    private void readSavedReport(String page, Path file, Instant now) {
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            loadedFiles.remove(file);
            return;
        }
        try {
            FileTime modified = Files.getLastModifiedTime(file, LinkOption.NOFOLLOW_LINKS);
            if (modified.equals(loadedFiles.get(file)))
                return;
            byte[] bytes;
            try (InputStream input = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
                bytes = input.readNBytes(Math.toIntExact(properties.getMaxBytes()) + 1);
            }
            if (bytes.length > properties.getMaxBytes())
                return;
            WarframeWikiTableParser.read(new String(bytes, StandardCharsets.UTF_8), page, now)
                .ifPresent(report -> {
                    remember(page, report, now);
                    loadedFiles.put(file, modified);
                    log.info("本地轮换页格式与时间校验通过，页面={}，截止={}", page, report.expiry());
                });
        } catch (IOException | RuntimeException failure) {
            log.debug("本地轮换页读取失败，保留本轮有效上报，页面={}", page, failure);
        }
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
