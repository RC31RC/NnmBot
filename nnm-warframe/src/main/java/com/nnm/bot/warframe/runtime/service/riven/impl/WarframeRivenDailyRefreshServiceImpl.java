package com.nnm.bot.warframe.runtime.service.riven.impl;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.warframe.constant.WarframeDatasetCacheNames;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenFamilyDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenWeaponDTO;
import com.nnm.bot.warframe.persistent.official.service.upgrades.WarframeRivenWeaponService;
import com.nnm.bot.warframe.runtime.cache.WarframeRivenSharedCache;
import com.nnm.bot.warframe.runtime.cache.dataset.WarframeDatasetCache;
import com.nnm.bot.warframe.runtime.config.riven.WarframeRivenDpsProperties;
import com.nnm.bot.warframe.runtime.config.riven.WarframeRivenLensProperties;
import com.nnm.bot.warframe.runtime.config.riven.WarframeRivenMarketProperties;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.RivenMasteryWindow;
import com.nnm.bot.warframe.runtime.constant.WarframeRivenRefreshConstants.Source;
import com.nnm.bot.warframe.runtime.constant.WarframeRivenRefreshConstants.Storage;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenDpsSnapshotDTO.WeaponDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketSampleDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketWindowDTO;
import com.nnm.bot.warframe.runtime.pojo.query.riven.WarframeRivenInsightsQuery;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketService;
import com.nnm.bot.warframe.runtime.service.riven.WarframeRivenDailyRefreshService;
import com.nnm.bot.warframe.runtime.service.riven.WarframeRivenPriceHistoryService;
import io.github.rdt.schedule.ShardItemTemplate;
import io.github.rdt.schedule.ShardItemTemplate.Claim;
import io.github.rdt.schedule.ShardItemTemplate.Completion;
import io.github.rdt.schedule.ShardItemTemplate.Outcome;
import io.github.rdt.schedule.ShardItemTemplate.Scope;
import io.github.rdt.schedule.ShardItemTemplate.Status;
import io.github.rdt.schedule.TaskExecutionContext;
import io.github.rdt.schedule.TaskFailureException;
import io.github.rdt.schedule.TaskShard;
import jakarta.annotation.Resource;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import static com.nnm.bot.warframe.runtime.constant.WarframeRivenRefreshConstants.priceKey;
import static com.nnm.bot.warframe.runtime.constant.WarframeRivenRefreshConstants.Storage.LATEST;
import static com.nnm.bot.warframe.runtime.constant.WarframeRivenRefreshConstants.Storage.ROUND;
import static com.nnm.bot.warframe.runtime.constant.WarframeRivenRefreshConstants.TASK_ID;

/** 各分片按日接续低价采样、独立资料读取和市场榜计算。 */
@Service
@Slf4j
public class WarframeRivenDailyRefreshServiceImpl implements WarframeRivenDailyRefreshService {
    private static final String RECOMMENDATION_VARIANTS = "riven-recommendation-variants";
    private static final String DAILY_ROUND = "daily-started";
    private static final Duration HANDOFF_CHECK = Duration.ofSeconds(10);
    private static final String MARKET_WINDOW = "market-window:";

    /** 分片以已采纳的武器族身份为依据。 */
    @Resource
    private WarframeRivenWeaponService weaponCatalog;
    /** 每版武器清单只需批量计算一次推荐变体。 */
    @Resource
    private WarframeDatasetCache datasetCache;
    /** 段位窗口的上游读取。 */
    @Resource
    private WarframeMarketService marketService;
    /** 低价窗口中位数计算。 */
    @Resource
    private WarframeRivenPriceHistoryService warframeRivenPriceHistoryService;
    /** WFSim 武器身份和分卡型榜单。 */
    @Resource
    private WarframeRivenDpsGuidance wfsim;
    /** RivenLens 独立变体推荐。 */
    @Resource
    private WarframeRivenLensGuidance lens;
    /** WM 高价窗口的合并与计算。 */
    @Resource
    private WarframeRivenMarketGuidance guidance;
    /** 数据与补齐进度共享。 */
    @Resource
    private WarframeRivenSharedCache warframeRivenSharedCache;
    /** 管理本轮的认领与退避，已经发布的数据仍以紫卡缓存为准。 */
    @Resource
    private ShardItemTemplate shardItems;
    /** 分片、价格与市场请求预算。 */
    @Resource
    private WarframeRivenMarketProperties marketProperties;
    /** WFSim 启用状态及请求预算。 */
    @Resource
    private WarframeRivenDpsProperties dpsProperties;
    /** RivenLens 启用状态及请求预算。 */
    @Resource
    private WarframeRivenLensProperties lensProperties;

    /**
     * 补齐尚无已发布结果的武器资料。
     *
     * @param shard 分片
     * @param taskExecutionContext 任务执行上下文
     * @throws InterruptedException 等待或执行期间线程被中断
     */
    @Override
    public void fillMissing(TaskShard shard, TaskExecutionContext taskExecutionContext) throws InterruptedException {
        runRounds(shard, taskExecutionContext, false);
    }

    /**
     * 按当前轮次刷新分片内需要当日结果的武器资料。
     *
     * @param shard 分片
     * @param context 当前操作使用的任务执行上下文
     * @throws InterruptedException 等待或执行期间线程被中断
     */
    @Override
    public void refreshDaily(TaskShard shard, TaskExecutionContext context) throws InterruptedException {
        runRounds(shard, context, true);
    }

    /**
     * 读取 Redis 中当前日刷新轮次的开始标记。
     *
     * @return 检查通过时返回 true
     */
    @Override
    public boolean currentRoundStarted() {
        return warframeRivenSharedCache.get(warframeRivenSharedCache.refreshDate(), DAILY_ROUND, Boolean.class)
            .orElse(false);
    }

    /**
     * 随轮次边界推进采样计划，执行权限失效时停止续做。
     *
     * @param shard 分片
     * @param context 当前操作使用的任务执行上下文
     * @param requireCurrentResult 必需当前结果
     * @throws InterruptedException 等待或执行期间线程被中断
     */
    private void runRounds(TaskShard shard, TaskExecutionContext context, boolean requireCurrentResult)
        throws InterruptedException {
        LocalDate day = warframeRivenSharedCache.refreshDate();
        while (context.lease().getAsBoolean()) {
            context.assertLease();
            Scope scope = new Scope(TASK_ID, day.toString(), Completion.EXTERNAL);
            LocalDate roundDate = day;
            if (requireCurrentResult
                && shardItems.execute(scope, DAILY_ROUND, context, warframeRivenSharedCache.remaining(roundDate),
                    claim -> warframeRivenSharedCache.publish(roundDate, DAILY_ROUND, ROUND, true, claim)
                        ? Outcome.complete() : Outcome.lost()) == Status.LOST)
                break;
            boolean completed = refreshRound(shard, context, scope, day, requireCurrentResult ? day : null);
            LocalDate current = warframeRivenSharedCache.refreshDate();
            if (!current.isAfter(day)) {
                if (completed)
                    return;
                break;
            }
            day = current;
        }
        throw TaskFailureException.permanent("当前分片的刷新认领已失效");
    }

    /**
     * 在指定轮次分批认领缺项及其依赖，并合并已完成步骤。
     *
     * @param shard 分片
     * @param context 当前操作使用的任务执行上下文
     * @param scope 作用域
     * @param day 统计、缓存或查询使用的业务日期
     * @param minimumResultDate 本次操作使用的下限结果{@code Date}
     * @return 检查通过时返回 true
     * @throws InterruptedException 等待或执行期间线程被中断
     */
    private boolean refreshRound(TaskShard shard, TaskExecutionContext context, Scope scope, LocalDate day,
        LocalDate minimumResultDate) throws InterruptedException {
        Map<String, Step> plan = new LinkedHashMap<>();
        List<WarframeRivenFamilyDTO> families = weaponCatalog.families();
        Map<String, WarframeRivenWeaponDTO> variants =
            datasetCache.project(WarframeDatasetCacheNames.official(WarframeOfficialDataDomain.RIVEN_WEAPON),
                RECOMMENDATION_VARIANTS, families, () -> weaponCatalog.recommendationVariants(families));
        String platform = marketService.platform();
        Map<String,
            List<WarframeRivenFamilyDTO>> byIdentity = families.stream()
                .collect(Collectors.groupingBy(
                    family -> CharSequenceUtil.blankToDefault(family.marketSlug(), family.selected().uniqueName()),
                    TreeMap::new, Collectors.toList()));
        for (List<WarframeRivenFamilyDTO> group : shard.partition(List.copyOf(byIdentity.values()))) {
            for (WarframeRivenFamilyDTO family : group)
                addWeapon(plan, family, variants.get(family.selected().uniqueName()), platform, day);
        }
        List<String> outputs = plan.entrySet().stream().filter(entry -> entry.getValue().storage() == LATEST)
            .map(Map.Entry::getKey).toList();
        Set<String> missing = warframeRivenSharedCache.missingPublished(outputs, minimumResultDate);
        log.info("紫卡刷新检查完成 轮次={} 要求当日结果={} 分片={} 已检查={} 待补={}", day, minimumResultDate != null, shard, outputs.size(),
            missing.size());
        if (missing.isEmpty())
            return true;
        Set<String> inputs = new LinkedHashSet<>();
        missing.forEach(key -> inputs.addAll(plan.get(key).requires()));
        Set<String> missingInputs = warframeRivenSharedCache.missingInputs(day, inputs);
        Set<String> pending = new LinkedHashSet<>(plan.keySet());
        pending.removeIf(key -> !missingInputs.contains(key) && !missing.contains(key));
        Set<String> unavailableInputs = new LinkedHashSet<>();
        Map<String, Long> retry = new HashMap<>();
        Map<Source, Long> permits = new EnumMap<>(Source.class);
        // 只保留缺失结果和它们所依赖的输入。每次成功都立即发布，接手实例可从 Redis 恢复。
        while (!pending.isEmpty() && warframeRivenSharedCache.refreshDate().equals(day)) {
            if (!context.lease().getAsBoolean())
                return false;
            long wake = System.nanoTime() + HANDOFF_CHECK.toNanos();
            boolean progressed = false;
            for (String key : List.copyOf(pending)) {
                long now = System.nanoTime();
                Step step = plan.get(key);
                boolean blocked = step.requires().stream().anyMatch(dep -> pending.contains(dep)
                    && (plan.get(dep).source() != Source.RIVEN_LENS || !unavailableInputs.contains(dep)));
                if (blocked)
                    continue;
                long due = Math.max(retry.getOrDefault(key, now), permits.getOrDefault(step.source(), now));
                if (due > now) {
                    wake = Math.min(wake, due);
                    continue;
                }
                // 跳过本地判定尚未就绪的待办。实际认领前校验租约，发布仍由 Redis 原子校验围栏。
                if (!warframeRivenSharedCache.refreshDate().equals(day) || !context.lease().getAsBoolean())
                    return false;
                retry.remove(key);
                Duration spacing = step.source() == Source.LOCAL ? Duration.ZERO : Duration
                    .ofMillis(Math.ceilDiv(Duration.ofMinutes(1).toMillis(), requestsPerMinute(step.source())));
                if (!spacing.isZero())
                    permits.put(step.source(), now + spacing.toNanos());
                Status status = shardItems.execute(scope, key, context, warframeRivenSharedCache.remaining(day),
                    claim -> loadStep(day, key, step, claim));
                switch (status) {
                    case LOST -> {
                        if (!context.lease().getAsBoolean()
                            || !warframeRivenSharedCache.hasPublishAuthority(context.redisShardFence())) {
                            return false;
                        }
                        // 启动补齐和日刷新可能同时命中一个缺项；执行仍有效时接着处理其他项。
                        retry.put(key, now + HANDOFF_CHECK.toNanos());
                    }
                    case COMPLETE -> pending.remove(key);
                    case RETRY_LATER -> {
                        unavailableInputs.add(key);
                        retry.put(key, System.nanoTime() + marketProperties.getRefreshRetryDelay().toNanos());
                    }
                    case PENDING -> retry.put(key, now + (spacing.isZero() ? HANDOFF_CHECK : spacing).toNanos());
                }
                progressed = true;
            }
            if (pending.stream().noneMatch(missing::contains)) {
                log.info("紫卡刷新补齐完成 轮次={} 分片={} 本轮补齐={}", day, shard, missing.size());
                return true;
            }
            if (!progressed)
                Thread.sleep(Duration.ofNanos(Math.max(1, wake - System.nanoTime())));
        }
        return pending.isEmpty();
    }

    /**
     * 读取缓存或通过来源限流发起单项采集，再持认领权限提交结果。
     *
     * @param day 统计、缓存或查询使用的业务日期
     * @param key 目标Warframe紫卡日刷新的键
     * @param step {@code step}
     * @param claim {@code claim}
     * @return 结果
     */
    private Outcome loadStep(LocalDate day, String key, Step step, Claim claim) {
        // 如果上次已经落缓存，接管者可直接完成，无需重新请求来源。
        if (warframeRivenSharedCache.available(day, key, step.storage()))
            return Outcome.complete();
        if (step.source() != Source.LOCAL
            && !warframeRivenSharedCache.tryRequest(step.source().name(), requestsPerMinute(step.source())))
            return Outcome.yield();
        Optional<?> result;
        try {
            result = step.load().get();
        } catch (BusinessException | SystemException unavailable) {
            log.warn("紫卡刷新失败 来源={} 资料键={} 异常={}", step.source(), key, unavailable.getClass().getSimpleName());
            result = Optional.empty();
        }
        if (result.isEmpty())
            return Outcome.retryAfter(marketProperties.getRefreshRetryDelay());
        return warframeRivenSharedCache.publish(day, key, step.storage(), result.get(), claim) ? Outcome.complete()
            : Outcome.lost();
    }

    /**
     * 将指定武器族所需的输入和输出步骤加入当日计划。
     *
     * @param plan 方案
     * @param family 武器族
     * @param variant 变体
     * @param platform 平台
     * @param day 统计、缓存或查询使用的业务日期
     */
    private void addWeapon(Map<String, Step> plan, WarframeRivenFamilyDTO family, WarframeRivenWeaponDTO variant,
        String platform, LocalDate day) {
        String name = family.selected().nameEn();
        String slug = family.marketSlug();
        boolean hasMarket = CharSequenceUtil.isNotBlank(slug);
        if (hasMarket) {
            plan.putIfAbsent(priceKey(platform, slug),
                new Step(Source.MARKET, List.of(), () -> warframeRivenPriceHistoryService.capture(slug, day), LATEST));
        }
        if (CharSequenceUtil.isBlank(name))
            return;

        WarframeRivenInsightsQuery query = new WarframeRivenInsightsQuery(name, family.rivenType(), slug,
            variant == null ? null : variant.nameEn(), Set.of(), Set.of(), null);
        if (dpsProperties.isEnabled()) {
            String identity = wfsim.identityKey(name);
            plan.putIfAbsent(identity, new Step(Source.WFSIM, List.of(), () -> wfsim.fetchIdentity(name), ROUND));
            for (String malus : List.of(WarframeRivenDpsGuidance.NO_MALUS, WarframeRivenDpsGuidance.ANY_MALUS)) {
                plan.putIfAbsent(wfsim.recommendationKey(name, malus), new Step(
                    Source.WFSIM, List.of(identity), () -> warframeRivenSharedCache.get(day, identity, WeaponDTO.class)
                        .map(WeaponDTO::id).flatMap(id -> wfsim.fetchRecommendation(id, query.weaponType(), malus)),
                    LATEST));
            }
        }
        if (!hasMarket)
            return;
        List<String> inputs = new ArrayList<>();
        if (lensProperties.isEnabled()) {
            String lensKey = lens.snapshotKey(query);
            plan.putIfAbsent(lensKey, new Step(Source.RIVEN_LENS, List.of(), () -> lens.fetch(query), ROUND));
            inputs.add(lensKey);
        }
        String market = MARKET_WINDOW + platform + ":" + slug + ":";
        for (RivenMasteryWindow window : RivenMasteryWindow.values()) {
            String key = market + window.name();
            plan.putIfAbsent(key, new Step(Source.MARKET, List.of(),
                () -> marketService.rivenListingWindow(slug, window).map(WarframeRivenMarketWindowDTO::new), ROUND));
        }
        String lower = market + RivenMasteryWindow.LOWER.name();
        String upper = market + RivenMasteryWindow.UPPER.name();
        // 分档优先进入计算；来源暂时失败时仍可用当天的市场样本发布。
        inputs.add(lower);
        inputs.add(upper);
        plan.putIfAbsent(guidance.guidanceKey(query), new Step(Source.LOCAL, List.copyOf(inputs), () -> {
            int floor = marketProperties.getPricePercentile();
            WarframeRivenMarketSampleDTO sample = WarframeRivenMarketSampler.highPriceSample(
                warframeRivenSharedCache.get(day, lower, WarframeRivenMarketWindowDTO.class)
                    .map(WarframeRivenMarketWindowDTO::listings),
                warframeRivenSharedCache.get(day, upper, WarframeRivenMarketWindowDTO.class)
                    .map(WarframeRivenMarketWindowDTO::listings),
                floor, marketProperties.getReorderPricePercentile());
            return sample.complete() ? Optional.of(guidance.calculate(day, query, sample)) : Optional.empty();
        }, LATEST));
    }

    /**
     * 计算或读取{@code requestsPerMinute}。
     *
     * @param source 来源
     * @return {@code requestsPerMinute}
     */
    private int requestsPerMinute(Source source) {
        return switch (source) {
            case MARKET -> marketProperties.getRequestsPerMinute();
            case WFSIM -> dpsProperties.getRequestsPerMinute();
            case RIVEN_LENS -> lensProperties.getRequestsPerMinute();
            case LOCAL -> throw new IllegalStateException("Local steps do not consume request permits");
        };
    }

    /** 可独立认领并写入缓存的一步，来源失败时只保留已完成的其它步骤。 */
    private record Step(Source source, List<String> requires, Supplier<Optional<?>> load, Storage storage) {
    }
}
