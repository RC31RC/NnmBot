package com.nnm.bot.warframe.runtime.service.worldstate.impl;

import com.nnm.bot.warframe.runtime.client.worldstate.WarframeSteamItemStoreClient;
import com.nnm.bot.warframe.runtime.config.worldstate.WarframeSteamItemStoreProperties;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.SteamItemStorePriceDTO;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeSteamPriceService;
import jakarta.annotation.Resource;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** 管理独立于官方世界状态的 Steam 国区价格快照，展示查询不发起 HTTP 请求。 */
@Slf4j
@Service
public class WarframeSteamPriceServiceImpl implements WarframeSteamPriceService {
    private static final Pattern WORD_SEPARATOR = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final Set<String> OCULUS_LISTING_QUALIFIERS = Set.of("drifter", "operator", "skin");

    /** 提供通过分页和人民币单位校验的完整报价目录。 */
    @Resource
    private WarframeSteamItemStoreClient client;
    /** 决定是否刷新，以及报价何时过期。 */
    @Resource
    private WarframeSteamItemStoreProperties properties;
    /** 各运行时快照共用的 UTC 时钟。 */
    @Resource
    private Clock warframeClock;

    /** 首次快照和定时调度共用同一次目录采集。 */
    private final AtomicBoolean refreshing = new AtomicBoolean();

    /** 只有完成目录采集才替换快照。 */
    private volatile Snapshot current;

    @Override
    public void refreshIfDue() {
        if (!properties.isEnabled() || !refreshing.compareAndSet(false, true)) {
            return;
        }
        try {
            Snapshot previous = current;
            if (previous != null
                && warframeClock.instant().isBefore(previous.fetchedAt().plus(properties.getRefreshInterval()))) {
                return;
            }
            Map<String, BigDecimal> quotes = new HashMap<>();
            Set<String> ambiguous = new HashSet<>();
            for (SteamItemStorePriceDTO quote : client.prices()) {
                String key = titleKey(quote.name());
                if (!key.isEmpty() && quotes.putIfAbsent(key, quote.cny()) != null)
                    ambiguous.add(key);
            }
            ambiguous.forEach(quotes::remove);
            current = new Snapshot(warframeClock.instant(), Map.copyOf(quotes));
            log.debug("Steam TennoGen 国区目录已刷新，唯一有效报价数={}", quotes.size());
        } catch (RuntimeException failure) {
            log.warn("Steam TennoGen 价格刷新失败，保留有效期内的目录 原因={}", failure.getClass().getSimpleName());
            log.debug("Steam TennoGen 价格采集异常", failure);
        } finally {
            refreshing.set(false);
        }
    }

    @Override
    public Map<String, BigDecimal> prices(Map<String, String> officialNames) {
        Snapshot snapshot = current;
        if (!properties.isEnabled() || officialNames.isEmpty() || snapshot == null
            || !warframeClock.instant().isBefore(snapshot.fetchedAt().plus(properties.getMaxAge()))) {
            return Map.of();
        }
        Map<String, BigDecimal> matched = new HashMap<>();
        officialNames.forEach((path, name) -> {
            BigDecimal price = snapshot.quotes().get(titleKey(name));
            if (price != null)
                matched.put(path, price);
        });
        return Map.copyOf(matched);
    }

    private static String titleKey(String title) {
        List<String> words = Arrays.stream(WORD_SEPARATOR.split(title.toLowerCase(Locale.ROOT)))
            .filter(word -> !word.isEmpty()).toList();
        boolean oculus = words.contains("oculus") || words.contains("glasses");
        // 眼饰在 Steam 商品名会带 Operator/Drifter 和 Skin，游戏内以 Oculus 统一命名。
        return words.stream().filter(word -> !oculus || !OCULUS_LISTING_QUALIFIERS.contains(word))
            .map(word -> switch (word) {
                case "claws" -> "claw";
                case "glasses" -> "oculus";
                default -> word;
            }).sorted().collect(Collectors.joining(" "));
    }

    /** 只有完整分页通过验证后才发布新目录。 */
    private record Snapshot(Instant fetchedAt, Map<String, BigDecimal> quotes) {
    }
}
