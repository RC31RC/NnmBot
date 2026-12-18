package com.nnm.bot.core.group.provider;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.nnm.bot.common.http.HttpClient;
import com.nnm.bot.core.group.config.SignInProperties;
import com.nnm.bot.core.group.pojo.dto.PointBalanceDTO;
import com.nnm.bot.core.group.pojo.vo.PointCommandVO;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import jakarta.annotation.Resource;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ThreadLocalRandom;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.stereotype.Component;

/** 签到取图只读已验证的本地快照，后台逐张替换，网络请求不占用取图锁。 */
@Component
@Slf4j
public class SignInCardProvider {
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy.MM.dd  EEEE", Locale.CHINA);
    private static final String QUERY = "?r18=2&num=20&size=regular";
    private static final int EXTRA_CANDIDATES = 2;
    private static final int MAX_EDGE = 1200;
    private static final List<String> GREETINGS = List.of("欢迎回来，Tenno。轨道飞行器已就绪，下一站由你决定。", "指挥官，奥迪斯已完成自检。今天也请平安归航。",
        "Tenno，星图上又亮起了新的信号。去看看吧。", "欢迎登舰，指挥官。导航已上线，祝你今天金光满仓。", "Tenno，夜灵平野的晨雾散了。带上钓矛，出发吧。");

    /** 统一下载上限和网络超时。 */
    @Resource
    private HttpClient httpClient;
    /** 每个实例独立的缓存预算。 */
    @Resource
    private SignInProperties signInProperties;
    /** 与刷新线程各负责一路下载，单张超时不阻挡另一条线路。 */
    @Resource
    private AsyncTaskExecutor applicationTaskExecutor;

    /** 所有轮换状态由 pool 锁保护。未使用作品优先发放，已用作品按最近使用顺序保留以备下载失败。 */
    private final Set<Long> unused = new HashSet<>();
    private final LinkedHashMap<Long, UUID> recent = new LinkedHashMap<>();
    private final LinkedHashMap<Long, Artwork> pool = new LinkedHashMap<>();
    private final LinkedHashMap<String, LinkedHashSet<Long>> history = new LinkedHashMap<>(16, 0.75f, true);

    /** 所有渠道共用混合查询，成功下载后才替换已有图片。 */
    public void refreshArtwork() {
        if (!signInProperties.isEnabled()) {
            return;
        }
        int missing;
        Set<Long> known;
        synchronized (pool) {
            missing = signInProperties.getCapacity() - unused.size();
            if (missing == 0)
                return;
            known = new HashSet<>(recent.keySet());
            known.addAll(pool.keySet());
        }
        Feed feed;
        try {
            feed = httpClient.get(signInProperties.getEndpoint() + QUERY, Feed.class);
        } catch (RuntimeException failure) {
            log.warn("签到插画目录请求失败，保留现有图片池", failure);
            return;
        }
        if (feed == null || !"".equals(feed.error()) || feed.data() == null) {
            return;
        }
        ConcurrentLinkedQueue<Candidate> pending = new ConcurrentLinkedQueue<>();
        for (Candidate item : feed.data()) {
            if (item != null && item.hasValidImageUrl() && known.add(item.pid()))
                pending.add(item);
            if (pending.size() >= missing + EXTRA_CANDIDATES)
                break;
        }
        CompletableFuture<Void> worker = missing > 1 && pending.size() > 1
            ? applicationTaskExecutor.submitCompletable(() -> downloadCandidates(pending))
            : CompletableFuture.completedFuture(null);
        downloadCandidates(pending);
        worker.join();
        synchronized (pool) {
            log.info("签到插画补充完成 可用={} 未使用={} 容量={}", pool.size(), unused.size(), signInProperties.getCapacity());
        }
    }

    /** 候选仅消费一次。网络与解码在锁外执行，成功后仅替换已用图片。 */
    private void downloadCandidates(ConcurrentLinkedQueue<Candidate> pending) {
        Candidate item;
        while ((item = pending.poll()) != null) {
            synchronized (pool) {
                if (unused.size() >= signInProperties.getCapacity())
                    return;
            }
            try {
                byte[] bytes =
                    httpClient.getLimitedBytes(item.urls().regular(), Map.of(), signInProperties.getMaxImageBytes());
                if (!validJpeg(bytes))
                    continue;
                UUID fingerprint = UUID.nameUUIDFromBytes(bytes);
                Artwork artwork = new Artwork(item.pid(), item.author().strip(),
                    "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(bytes), fingerprint);
                synchronized (pool) {
                    if (unused.size() >= signInProperties.getCapacity())
                        return;
                    if (recent.containsValue(fingerprint)
                        || pool.values().stream().anyMatch(existing -> existing.fingerprint().equals(fingerprint)))
                        continue;
                    if (pool.size() >= signInProperties.getCapacity()) {
                        Long oldestUsed =
                            pool.keySet().stream().filter(pid -> !unused.contains(pid)).findFirst().orElseThrow();
                        pool.remove(oldestUsed);
                    }
                    pool.put(item.pid(), artwork);
                    unused.add(item.pid());
                    recent.put(item.pid(), fingerprint);
                    if (recent.size() > signInProperties.getRecentArtworkCapacity())
                        recent.pollFirstEntry();
                }
            } catch (IOException | RuntimeException failure) {
                log.debug("签到插画下载或解码失败 pid={}", item.pid(), failure);
            }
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
            null, null, artwork == null ? null : artwork.uri(), artwork == null ? null : artwork.artist(),
            artwork == null ? null : artwork.pid());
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
