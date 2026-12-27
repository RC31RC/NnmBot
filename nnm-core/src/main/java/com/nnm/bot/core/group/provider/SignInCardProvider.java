package com.nnm.bot.core.group.provider;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nnm.bot.common.http.ExternalResponseTooLargeException;
import com.nnm.bot.common.http.NnmRestClientFactory;
import com.nnm.bot.common.retry.RetryBackoff;
import com.nnm.bot.core.group.config.SignInProperties;
import com.nnm.bot.core.group.pojo.dto.PointBalanceDTO;
import com.nnm.bot.core.group.pojo.vo.PointCommandVO;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.Base64;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.event.Level;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;

/** 签到取图只读已验证的本地快照，后台逐张替换，网络请求不占用取图锁。 */
@Component
@Slf4j
public class SignInCardProvider {
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy.MM.dd  EEEE", Locale.CHINA);
    private static final String QUERY = "?r18=2&num=20&size=regular";
    private static final int EXTRA_CANDIDATES = 2;
    private static final int MAX_EDGE = 1200;
    private static final Duration REFILL_INTERVAL = Duration.ofMinutes(1);
    private static final List<String> GREETINGS = List.of("欢迎回来，Tenno。轨道飞行器已就绪，下一站由你决定。", "指挥官，奥迪斯已完成自检。今天也请平安归航。",
        "Tenno，星图上又亮起了新的信号。去看看吧。", "欢迎登舰，指挥官。导航已上线，祝你今天金光满仓。", "Tenno，夜灵平野的晨雾散了。带上钓矛，出发吧。");

    /** 与其他外部来源共享连接、TLS 和响应体限额。 */
    @Resource
    private NnmRestClientFactory nnmRestClientFactory;
    /** 候选目录按协议解析，图片正文不经过 JSON 转换。 */
    @Resource
    private ObjectMapper objectMapper;
    /** 每个实例独立的缓存和重试预算。 */
    @Resource
    private SignInProperties signInProperties;
    /** 独立的两路下载执行器，公共刷新线程只负责触发。 */
    @Resource
    private AsyncTaskExecutor signInArtworkExecutor;
    private SignInArtworkExchange catalogExchange;
    private SignInArtworkExchange imageExchange;

    /** 所有轮换状态由 pool 锁保护。未使用作品优先发放，已用作品按最近使用顺序保留以备下载失败。 */
    private final Set<Long> unused = new HashSet<>();
    private final LinkedHashMap<Long, UUID> recent = new LinkedHashMap<>();
    private final LinkedHashMap<Long, Artwork> pool = new LinkedHashMap<>();
    private final LinkedHashMap<String, LinkedHashSet<Long>> history = new LinkedHashMap<>(16, 0.75f, true);
    private boolean refreshing;
    private Instant nextAttempt = Instant.MIN;
    private int failedBatches;

    /** 目录和图片共用连接池，各自的读取时限不影响命令附件下载。 */
    @PostConstruct
    void initialize() {
        URI endpoint = signInProperties.getEndpoint();
        int limit = signInProperties.getMaxImageBytes();
        catalogExchange = nnmRestClientFactory.createClientWithResponseLimitAndTimeout(endpoint,
            SignInArtworkExchange.class, limit, signInProperties.getCatalogReadTimeout());
        imageExchange = nnmRestClientFactory.createClientWithResponseLimitAndTimeout(endpoint,
            SignInArtworkExchange.class, limit, signInProperties.getImageReadTimeout());
    }

    /** 调度线程只认领空缺。已有批次、满池和退避期间不提交任务、不发起网络请求。 */
    public void requestRefill() {
        int missing;
        synchronized (pool) {
            missing = signInProperties.getCapacity() - unused.size();
            if (!signInProperties.isEnabled() || refreshing || missing <= 0 || Instant.now().isBefore(nextAttempt))
                return;
            refreshing = true;
        }
        try {
            signInArtworkExecutor.execute(() -> refill(missing));
        } catch (RuntimeException rejected) {
            synchronized (pool) {
                refreshing = false;
            }
            throw rejected;
        }
    }

    /** 执行器的两条线程共同消费一批候选，先完成的图片可立即用于签到。 */
    private void refill(int missing) {
        DownloadBatch batch = new DownloadBatch();
        try {
            loadCandidates(batch, missing);
            if (batch.pending.isEmpty())
                return;
            CompletableFuture<Void> worker = missing > 1 && batch.pending.size() > 1
                ? signInArtworkExecutor.submitCompletable(() -> downloadCandidates(batch))
                : CompletableFuture.completedFuture(null);
            try {
                downloadCandidates(batch);
            } finally {
                worker.join();
            }
        } finally {
            completeBatch(batch);
        }
    }

    /** 目录只请求一次。无效地址和已知作品不消耗图片下载预算。 */
    private void loadCandidates(DownloadBatch batch, int missing) {
        Feed feed;
        try {
            ResponseEntity<byte[]> response = catalogExchange.fetch(URI.create(signInProperties.getEndpoint() + QUERY));
            batch.catalogStatus = Integer.toString(response.getStatusCode().value());
            if (!response.getStatusCode().is2xxSuccessful())
                return;
            feed = response.getBody() == null ? null : objectMapper.readValue(response.getBody(), Feed.class);
        } catch (IOException | RuntimeException failure) {
            batch.catalogStatus = failure.getClass().getSimpleName();
            log.debug("签到插画目录读取失败", failure);
            return;
        }
        if (feed == null || !"".equals(feed.error()) || feed.data() == null) {
            batch.catalogStatus = "数据无效";
            return;
        }
        Set<Long> known;
        synchronized (pool) {
            known = new HashSet<>(recent.keySet());
            known.addAll(pool.keySet());
        }
        for (Candidate item : feed.data()) {
            if (item != null && item.hasValidImageUrl() && known.add(item.pid()))
                batch.pending.add(item);
            if (batch.pending.size() >= missing + EXTRA_CANDIDATES)
                break;
        }
        batch.candidates = batch.pending.size();
    }

    /** 空池在下次调度时继续补图。有可用作品时才对连续失败退避，成功后恢复正常间隔。 */
    private void completeBatch(DownloadBatch batch) {
        int available;
        int remaining;
        int added = batch.added.get();
        synchronized (pool) {
            available = pool.size();
            remaining = unused.size();
            if (available == 0 || added > 0) {
                failedBatches = 0;
                nextAttempt = available == 0 ? Instant.MIN : Instant.now().plus(REFILL_INTERVAL);
            } else {
                Duration delay =
                    RetryBackoff.exponential(REFILL_INTERVAL, signInProperties.getMaxBackoff(), ++failedBatches);
                nextAttempt = Instant.now().plus(delay);
            }
            refreshing = false;
        }
        log.atLevel(added == 0 ? Level.WARN : Level.INFO).log(
            "签到插画补充完成 可用={} 未使用={} 容量={} 目录={} 候选={} 重试={} 新增={} 超时={} 请求失败={} 校验失败={}", available, remaining,
            signInProperties.getCapacity(), batch.catalogStatus, batch.candidates, batch.retried, added, batch.timeouts,
            batch.failed, batch.invalid.get());
    }

    /** 网络和解码都在池锁外执行。单个候选失败不会撤销本批已成功的图片。 */
    private void downloadCandidates(DownloadBatch batch) {
        while (!Thread.currentThread().isInterrupted()) {
            synchronized (pool) {
                if (unused.size() >= signInProperties.getCapacity())
                    return;
            }
            Candidate item = batch.next();
            if (item == null)
                return;
            byte[] bytes = downloadImage(item, batch);
            if (bytes == null)
                continue;
            try {
                if (!validJpeg(bytes)) {
                    batch.invalid.incrementAndGet();
                    continue;
                }
            } catch (IOException | RuntimeException failure) {
                batch.invalid.incrementAndGet();
                log.debug("签到插画解码失败 pid={}", item.pid(), failure);
                continue;
            }
            if (storeArtwork(item, bytes))
                batch.added.incrementAndGet();
        }
    }

    /** 仅对临时传输故障、请求超时和服务端故障补试，限流、超限及内容错误留给其他候选。 */
    private byte[] downloadImage(Candidate item, DownloadBatch batch) {
        long started = System.nanoTime();
        try {
            ResponseEntity<byte[]> response = imageExchange.fetch(URI.create(item.urls().regular()));
            if (response.getStatusCode().is2xxSuccessful()) {
                if (response.getBody() == null)
                    batch.invalid.incrementAndGet();
                return response.getBody();
            }
            boolean timeout = response.getStatusCode().equals(HttpStatus.REQUEST_TIMEOUT)
                || response.getStatusCode().equals(HttpStatus.GATEWAY_TIMEOUT);
            boolean retryable = (timeout || response.getStatusCode().is5xxServerError())
                && !response.getHeaders().containsHeader(HttpHeaders.RETRY_AFTER);
            batch.recordFailure(item, timeout, retryable);
        } catch (ExternalResponseTooLargeException failure) {
            batch.invalid.incrementAndGet();
        } catch (RestClientException failure) {
            if (failure.contains(ExternalResponseTooLargeException.class)) {
                batch.invalid.incrementAndGet();
                return null;
            }
            // JDK 客户端读取正文超时可能只报告流已关闭，需结合本次读取耗时识别。
            boolean transport = failure instanceof ResourceAccessException || failure.contains(IOException.class);
            boolean timeout =
                failure.contains(HttpTimeoutException.class) || failure.contains(SocketTimeoutException.class)
                    || transport && System.nanoTime() - started >= signInProperties.getImageReadTimeout().toNanos();
            batch.recordFailure(item, timeout, transport);
            log.debug("签到插画传输失败 pid={}", item.pid(), failure);
        } catch (RuntimeException failure) {
            // 单条候选的协议异常不能中止同批其他图片的下载，也不能追加网络请求。
            batch.recordFailure(item, false, false);
            log.debug("签到插画请求异常 pid={}", item.pid(), failure);
        }
        return null;
    }

    /** 编码后再次检查容量及内容指纹，只有可用的新图才能替换最早使用的旧图。 */
    private boolean storeArtwork(Candidate item, byte[] bytes) {
        UUID fingerprint = UUID.nameUUIDFromBytes(bytes);
        Artwork artwork = new Artwork(item.pid(), item.author().strip(),
            "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(bytes), fingerprint);
        synchronized (pool) {
            if (unused.size() >= signInProperties.getCapacity() || recent.containsValue(fingerprint)
                || pool.values().stream().anyMatch(existing -> existing.fingerprint().equals(fingerprint)))
                return false;
            if (pool.size() >= signInProperties.getCapacity()) {
                Long oldestUsed = pool.keySet().stream().filter(pid -> !unused.contains(pid)).findFirst().orElseThrow();
                pool.remove(oldestUsed);
            }
            pool.put(item.pid(), artwork);
            unused.add(item.pid());
            recent.put(item.pid(), fingerprint);
            if (recent.size() > signInProperties.getRecentArtworkCapacity())
                recent.pollFirstEntry();
            return true;
        }
    }

    /** 两个下载任务共用候选和重试预算。首轮队列耗尽后才取重试项，避免慢图反复占槽。 */
    private final class DownloadBatch {
        private final ArrayDeque<Candidate> pending = new ArrayDeque<>();
        private final ArrayDeque<Candidate> retries = new ArrayDeque<>();
        private final Set<Long> retryPids = new HashSet<>();
        private final AtomicInteger added = new AtomicInteger();
        private final AtomicInteger invalid = new AtomicInteger();
        private int candidates;
        private int retried;
        private int timeouts;
        private int failed;
        private String catalogStatus = "未完成";

        /** 每次只把一个候选交给一条线程，不持锁下载。 */
        private synchronized Candidate next() {
            if (!pending.isEmpty())
                return pending.remove();
            if (retries.isEmpty())
                return null;
            retried++;
            return retries.remove();
        }

        /** 失败数按实际请求计，只有真正出队的重试才计入重试次数。 */
        private synchronized void recordFailure(Candidate item, boolean timeout, boolean retryable) {
            if (timeout)
                timeouts++;
            else
                failed++;
            if (retryable && retryPids.size() < signInProperties.getMaxRetriesPerBatch() && retryPids.add(item.pid()))
                retries.add(item);
        }
    }

    /** 解码前先限制像素尺寸，拒绝错误页、截断文件及过大图片。 */
    private static boolean validJpeg(byte[] bytes) throws IOException {
        if (bytes == null || bytes.length < 4 || bytes[bytes.length - 2] != (byte)0xff
            || bytes[bytes.length - 1] != (byte)0xd9) {
            return false;
        }
        ImageReader reader = ImageIO.getImageReadersByFormatName("JPEG").next();
        try (MemoryCacheImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            reader.setInput(input);
            int height = reader.getHeight(0);
            int width = reader.getWidth(0);
            return height <= MAX_EDGE && width <= MAX_EDGE && reader.read(0) != null;
        } finally {
            reader.dispose();
        }
    }

    /** 同一用户优先用完一轮再重选，有其他候选时避免与上一张相同。 */
    public PointCommandVO card(PointBalanceDTO balance, BotMessageContext context) {
        Artwork artwork = null;
        synchronized (pool) {
            if (!pool.isEmpty()) {
                String key = context.platform() + ":" + context.botAccountId() + ":" + context.senderId();
                LinkedHashSet<Long> seen = history.computeIfAbsent(key, ignored -> new LinkedHashSet<>());
                if (history.size() > signInProperties.getHistoryCapacity()) {
                    history.pollFirstEntry();
                }
                seen.retainAll(pool.keySet());
                Long previous = seen.isEmpty() ? null : seen.getLast();
                if (seen.size() == pool.size()) {
                    seen.clear();
                }
                // 优先取全实例未发过的作品。补图未完成时，选该用户本轮未见且最久未发的作品。
                Long pid = pool.keySet().stream().filter(unused::contains).findFirst()
                    .orElseGet(() -> pool.keySet().stream().filter(id -> !seen.contains(id) && !id.equals(previous))
                        .findFirst().orElse(pool.firstEntry().getKey()));
                boolean fresh = unused.remove(pid);
                seen.add(pid);
                artwork = pool.get(pid);
                pool.putLast(pid, artwork);
                log.info("签到插画选用 pid={} 首次使用={} 未使用={} 可用={}", pid, fresh, unused.size(), pool.size());
            }
        }
        return new PointCommandVO(balance.points(), balance.totalEarned(), balance.totalSpent(),
            DATE.format(LocalDate.now(ZONE)), GREETINGS.get(ThreadLocalRandom.current().nextInt(GREETINGS.size())),
            null, null, balance.coins(), null, artwork == null ? null : artwork.uri(),
            artwork == null ? null : artwork.artist(), artwork == null ? null : artwork.pid());
    }

    /** 图片和署名作为整体替换。 */
    private record Artwork(long pid, String artist, String uri, UUID fingerprint) {
    }

    /** Lolicon v2 候选列表。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Feed(String error, List<Candidate> data) {
    }

    /** 只接受指定反代的首选尺寸。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Urls(String regular) {
    }

    /** 接口返回的作品信息。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Candidate(long pid, String author, Urls urls) {
        /** 下载前绑定图片地址与作品 ID，避免向任意主机发起请求。 */
        boolean hasValidImageUrl() {
            return pid > 0 && author != null && !author.isBlank() && author.length() <= 60 && urls != null
                && urls.regular() != null && urls.regular()
                    .matches("https://i[.]pixiv[.]re/img-master/img/[0-9/]+/" + pid + "_p[0-9]+_master1200[.]jpg");
        }
    }
}
