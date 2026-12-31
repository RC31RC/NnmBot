package com.nnm.bot.warframe.runtime.service.riven.impl;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.warframe.constant.WarframeDatasetCacheNames;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeCommunityMappingScope;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeCommunityCatalogService;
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
import com.nnm.bot.warframe.runtime.constant.WarframeRivenStatType;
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
    private static final Duration HANDOFF_CHECK = Duration.ofSeconds(10);
    private static final String MARKET_WINDOW = "market-window:";

    /** 分片以已采纳的武器族身份为依据。 */
    @Resource
    private WarframeRivenWeaponService warframeRivenWeaponService;
    /** 本轮共用的已审核紫卡类别映射。 */
    @Resource
    private WarframeCommunityCatalogService warframeCommunityCatalogService;
    /** 每版武器清单只需批量计算一次推荐变体。 */
    @Resource
    private WarframeDatasetCache warframeDatasetCache;
    /** 段位窗口的上游读取。 */
    @Resource
    private WarframeMarketService warframeMarketService;
    /** 低价窗口中位数计算。 */
    @Resource
    private WarframeRivenPriceHistoryService warframeRivenPriceHistoryService;
    /** WFSim 武器身份和跨形态第一名。 */
    @Resource
    private WarframeRivenDpsGuidance warframeRivenDpsGuidance;
    /** RivenLens 独立变体推荐。 */
    @Resource
    private WarframeRivenLensGuidance warframeRivenLensGuidance;
    /** WM 高价窗口的合并与计算。 */
    @Resource
    private WarframeRivenMarketGuidance warframeRivenMarketGuidance;
    /** 数据与补齐进度共享。 */
    @Resource
    private WarframeRivenSharedCache warframeRivenSharedCache;
    /** 管理本轮的认领与退避，已经发布的数据仍以紫卡缓存为准。 */
    @Resource
    private ShardItemTemplate shardItemTemplate;
    /** 分片、价格与市场请求预算。 */
    @Resource
    private WarframeRivenMarketProperties warframeRivenMarketProperties;
    /** WFSim 启用状态及请求预算。 */
    @Resource
    private WarframeRivenDpsProperties warframeRivenDpsProperties;
    /** RivenLens 启用状态及请求预算。 */
    @Resource
    private WarframeRivenLensProperties warframeRivenLensProperties;

    /**
     * 随轮次边界推进采样计划，执行权限失效时停止续做。
     *
     * @param shard 分片
     * @param context 当前操作使用的任务执行上下文
     * @throws InterruptedException 等待或执行期间线程被中断
     */
    @Override
    public void refreshCurrentResults(TaskShard shard, TaskExecutionContext context) throws InterruptedException {
        LocalDate day = warframeRivenSharedCache.refreshDate();
        while (context.lease().getAsBoolean()) {
            context.assertLease();
            Scope scope = new Scope(TASK_ID, day.toString(), Completion.EXTERNAL);
            boolean completed = refreshRound(shard, context, scope, day);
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
     * @return 检查通过时返回 true
     * @throws InterruptedException 等待或执行期间线程被中断
     */
    private boolean refreshRound(TaskShard shard, TaskExecutionContext context, Scope scope, LocalDate day)
        throws InterruptedException {
        Map<String, Step> plan = new LinkedHashMap<>();
        List<WarframeRivenFamilyDTO> families = warframeRivenWeaponService.families();
        Map<String, WarframeRivenWeaponDTO> variants =
            warframeDatasetCache.project(WarframeDatasetCacheNames.official(WarframeOfficialDataDomain.RIVEN_WEAPON),
                RECOMMENDATION_VARIANTS, families, () -> warframeRivenWeaponService.recommendationVariants(families));
        String platform = warframeMarketService.platform();
        Map<String,
            List<WarframeRivenFamilyDTO>> byIdentity = families.stream()
                .collect(Collectors.groupingBy(
                    family -> CharSequenceUtil.blankToDefault(family.marketSlug(), family.selected().uniqueName()),
                    TreeMap::new, Collectors.toList()));
        Map<WarframeCommunityMappingScope, Map<String, List<String>>> mappings =
            warframeCommunityCatalogService.mappingTargets();
        for (List<WarframeRivenFamilyDTO> group : shard.partition(List.copyOf(byIdentity.values()))) {
            String slug = group.getFirst().marketSlug();
            if (CharSequenceUtil.isNotBlank(slug))
                plan.putIfAbsent(priceKey(platform, slug), new Step(Source.MARKET, List.of(),
                    () -> warframeRivenPriceHistoryService.capture(slug, day), LATEST));
            // WFSim 按具体武器独立取数，市场挂牌、参考分档和跨日榜按分片中的武器族共用。
            for (WarframeRivenFamilyDTO family : group)
                addDpsWeapon(plan, family.selected().nameEn(), WarframeRivenStatType.resolve(family, mappings), day);
            if (CharSequenceUtil.isBlank(slug))
                continue;
            WarframeRivenWeaponDTO variant = variants.get(slug);
            WarframeRivenFamilyDTO representative = variant == null ? group.getFirst()
                : group.stream().filter(family -> family.selected().uniqueName().equals(variant.uniqueName()))
                    .findFirst().orElse(group.getFirst());
            WarframeRivenInsightsQuery query = WarframeRivenInsightsQuery.forMarketFamily(representative,
                WarframeRivenStatType.resolve(representative, mappings), variant == null ? null : variant.nameEn());
            addMarketFamily(plan, query, platform, day);
        }
        List<String> outputs = plan.entrySet().stream().filter(entry -> entry.getValue().storage() == LATEST)
            .map(Map.Entry::getKey).toList();
        Set<String> missing = warframeRivenSharedCache.missingPublished(outputs, day);
        log.info("紫卡刷新检查完成 轮次={} 分片={} 已检查={} 缺失或过期={}", day, shard, outputs.size(), missing.size());
        if (missing.isEmpty())
            return true;
        Set<String> inputs = new LinkedHashSet<>();
        missing.forEach(key -> inputs.addAll(plan.get(key).requires()));
        Set<String> missingInputs = warframeRivenSharedCache.missingInputs(day, inputs);
        // 同一市场武器的输出在同一个分片。共享输入保留到轮次结束，独占的高价挂牌在结果落盘时回收。
        Map<String,
            Long> marketInputConsumers = plan.values().stream().flatMap(step -> step.requires().stream())
                .filter(input -> input.startsWith(MARKET_WINDOW))
                .collect(Collectors.groupingBy(input -> input, Collectors.counting()));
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
                Status status = shardItemTemplate.execute(scope, key, context, warframeRivenSharedCache.remaining(day),
                    claim -> loadStep(day, key, step, claim, marketInputConsumers));
                switch (status) {
                    case LOST -> {
                        if (!context.lease().getAsBoolean()
                            || !warframeRivenSharedCache.hasPublishAuthority(context.redisShardFence())) {
                            return false;
                        }
                        // 分片接管可能先认领了该数据项，当前执行仍有效时接着处理其他项。
                        retry.put(key, now + HANDOFF_CHECK.toNanos());
                    }
                    case COMPLETE -> pending.remove(key);
                    case RETRY_LATER -> {
                        unavailableInputs.add(key);
                        retry.put(key,
                            System.nanoTime() + warframeRivenMarketProperties.getRefreshRetryDelay().toNanos());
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
     * @param marketInputConsumers 高价挂牌输入在当前分片的使用数
     * @return 结果
     */
    private Outcome loadStep(LocalDate day, String key, Step step, Claim claim,
        Map<String, Long> marketInputConsumers) {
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
            return Outcome.retryAfter(warframeRivenMarketProperties.getRefreshRetryDelay());
        boolean published;
        if (!step.supersededNames().isEmpty()) {
            published =
                warframeRivenSharedCache.publishReplacing(day, key, result.get(), claim, step.supersededNames());
        } else {
            List<String> consumedInputs =
                step.requires().stream().filter(input -> marketInputConsumers.getOrDefault(input, 0L) == 1).toList();
            published = consumedInputs.isEmpty()
                ? warframeRivenSharedCache.publish(day, key, step.storage(), result.get(), claim)
                : warframeRivenSharedCache.publishReleasingInputs(day, key, result.get(), claim, consumedInputs);
        }
        return published ? Outcome.complete() : Outcome.lost();
    }

    /** 每个具名武器仍单独刷新 WFSim 配装。 */
    private void addDpsWeapon(Map<String, Step> plan, String name, WarframeRivenStatType statType, LocalDate day) {
        if (CharSequenceUtil.isBlank(name) || !warframeRivenDpsProperties.isEnabled())
            return;
        String identity = warframeRivenDpsGuidance.identityKey(name);
        plan.putIfAbsent(identity,
            new Step(Source.WFSIM, List.of(), () -> warframeRivenDpsGuidance.fetchIdentity(name), ROUND));
        plan.putIfAbsent(warframeRivenDpsGuidance.recommendationKey(name),
            new Step(Source.WFSIM, List.of(identity),
                () -> warframeRivenSharedCache.get(day, identity, WeaponDTO.class).map(WeaponDTO::id)
                    .flatMap(id -> warframeRivenDpsGuidance.fetchRecommendation(id, statType)),
                LATEST, warframeRivenDpsGuidance.supersededBoards(name)));
    }

    /** 每个 WM 家族仅安排两个段位窗口、一份参考分档和一次推荐计算。 */
    private void addMarketFamily(Map<String, Step> plan, WarframeRivenInsightsQuery query, String platform,
        LocalDate day) {
        String slug = query.marketSlug();
        if (CharSequenceUtil.isBlank(query.weaponEnglishName()))
            return;
        List<String> inputs = new ArrayList<>();
        if (warframeRivenLensProperties.isEnabled()) {
            String lensKey = warframeRivenLensGuidance.snapshotKey(query);
            plan.putIfAbsent(lensKey,
                new Step(Source.RIVEN_LENS, List.of(), () -> warframeRivenLensGuidance.fetch(query), ROUND));
            inputs.add(lensKey);
        }
        String market = MARKET_WINDOW + platform + ":" + slug + ":";
        for (RivenMasteryWindow window : RivenMasteryWindow.values()) {
            String key = market + window.name();
            plan.putIfAbsent(key,
                new Step(Source.MARKET, List.of(),
                    () -> warframeMarketService.rivenListingWindow(slug, window).map(WarframeRivenMarketWindowDTO::new),
                    ROUND));
        }
        String lower = market + RivenMasteryWindow.LOWER.name();
        String upper = market + RivenMasteryWindow.UPPER.name();
        // 分档优先进入计算；来源暂时失败时仍可用当天的市场样本发布。
        inputs.add(lower);
        inputs.add(upper);
        plan.putIfAbsent(warframeRivenMarketGuidance.guidanceKey(query),
            new Step(Source.LOCAL, List.copyOf(inputs), () -> {
                int floor = warframeRivenMarketProperties.getPricePercentile();
                WarframeRivenMarketSampleDTO sample = WarframeRivenMarketSampler.highPriceSample(
                    warframeRivenSharedCache.get(day, lower, WarframeRivenMarketWindowDTO.class)
                        .map(WarframeRivenMarketWindowDTO::listings),
                    warframeRivenSharedCache.get(day, upper, WarframeRivenMarketWindowDTO.class)
                        .map(WarframeRivenMarketWindowDTO::listings),
                    floor, warframeRivenMarketProperties.getReorderPricePercentile());
                if (!sample.complete())
                    return Optional.empty();
                return Optional.of(WarframeRivenMarketStatistics
                    .summarize(warframeRivenMarketGuidance.calculate(day, query, sample), sample));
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
            case MARKET -> warframeRivenMarketProperties.getRequestsPerMinute();
            case WFSIM -> warframeRivenDpsProperties.getRequestsPerMinute();
            case RIVEN_LENS -> warframeRivenLensProperties.getRequestsPerMinute();
            case LOCAL -> throw new IllegalStateException("Local steps do not consume request permits");
        };
    }

    /** 可独立认领并写入缓存的一步，来源失败时只保留已完成的其它步骤。 */
    /** 单项任务声明资料来源、前置输入、发布方式及可随本结果回收的旧快照。 */
    private record Step(Source source, List<String> requires, Supplier<Optional<?>> load, Storage storage,
        List<String> supersededNames) {

        /** 创建没有旧资料需要回收的常规刷新步骤。 */
        private Step(Source source, List<String> requires, Supplier<Optional<?>> load, Storage storage) {
            this(source, requires, load, storage, List.of());
        }
    }
}
