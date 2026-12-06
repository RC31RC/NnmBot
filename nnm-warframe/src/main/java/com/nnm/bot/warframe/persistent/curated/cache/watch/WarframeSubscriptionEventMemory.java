package com.nnm.bot.warframe.persistent.curated.cache.watch;

import com.nnm.bot.warframe.persistent.curated.config.watch.WarframeSubscriptionProperties;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeWatchMatchDTO;
import jakarta.annotation.Resource;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;
import org.springframework.stereotype.Component;

/** 保存当前进程处理过的订阅事件，进程重启后重新匹配。 */
@Component
public class WarframeSubscriptionEventMemory {

    private final Map<Long, Map<String, Instant>> remembered = new HashMap<>();
    /** 保护当前 JVM 内的事件认领窗口。 */
    private final ReentrantLock memoryLock = new ReentrantLock();

    /** 每条规则的容量与事件退场后的记忆期限。 */
    @Resource
    private WarframeSubscriptionProperties warframeSubscriptionProperties;

    /** 与订阅快照使用同一时间基准。 */
    @Resource
    private Clock warframeClock;

    /**
     * 认领指定规则本进程内的新事件。
     *
     * @param ruleId 持久化的订阅规则主键。
     * @param matches 当前快照命中的事件身份和截止时间。
     * @return 本次首次认领的事件身份。
     */
    public Set<String> claim(long ruleId, List<WarframeWatchMatchDTO> matches) {
        memoryLock.lock();
        try {
            if (matches.isEmpty()) {
                return Set.of();
            }
            Instant now = warframeClock.instant();
            Map<String, Instant> events = remembered.computeIfAbsent(ruleId, ignored -> new HashMap<>());
            removeExpired(events, now);
            Set<String> claimed = new HashSet<>();
            for (WarframeWatchMatchDTO match : matches) {
                Instant expires = match.expiry();
                if (events.containsKey(match.key())) {
                    // 入侵等无截止时间的事件持续出现时，延长已有认领。
                    if (expires == null) {
                        events.put(match.key(), now.plus(warframeSubscriptionProperties.getMatchRetention()));
                    }
                    continue;
                }
                // 容量满时保留仍有效的身份，下一轮仍可识别已经提醒过的事件。
                if (events.size() < warframeSubscriptionProperties.getMaxRememberedMatches()) {
                    Instant retainFrom = expires != null && expires.isAfter(now) ? expires : now;
                    events.put(match.key(), retainFrom.plus(warframeSubscriptionProperties.getMatchRetention()));
                    claimed.add(match.key());
                }
            }
            return claimed;
        } finally {
            memoryLock.unlock();
        }
    }

    /** 每轮刷新清理失效事件，包括已停用或删除规则名下的历史事件。 */
    public void pruneExpired() {
        memoryLock.lock();
        try {
            Instant now = warframeClock.instant();
            remembered.values().removeIf(events -> {
                removeExpired(events, now);
                return events.isEmpty();
            });
        } finally {
            memoryLock.unlock();
        }
    }

    /**
     * 移除已过期。
     *
     * @param events {@code events}
     * @param now 执行本操作使用的当前时刻
     */
    private void removeExpired(Map<String, Instant> events, Instant now) {
        events.values().removeIf(expiry -> !expiry.isAfter(now));
    }
}
