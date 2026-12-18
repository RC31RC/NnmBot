package com.nnm.bot.warframe.runtime.mapper.worldstate;

import cn.hutool.core.text.CharSequenceUtil;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 为赏金命令图片整理本轮和候选奖池，按物品身份合并数量不同的条目。 */
final class WarframeBountyRewardSummaryMapper {
    private static final String WARFRAME_BLUEPRINT_PATH = "/Lotus/Types/Recipes/WarframeRecipes/";

    /** 仅提供展示映射。 */
    private WarframeBountyRewardSummaryMapper() {}

    /**
     * 在图片投影中为每个任务和候选池生成可显示的奖励清单。
     *
     * @param regions 已解析并补齐图标的地区数据
     * @return 合并同物品奖励后的图片数据
     */
    static List<Map<?, ?>> summarize(List<Map<?, ?>> regions) {
        return regions.stream().<Map<?, ?>>map(region -> {
            Map<Object, Object> displayedRegion = new LinkedHashMap<>(region);
            if (region.get("jobs") instanceof List<?> jobs)
                displayedRegion.put("jobs", jobs.stream().map(job -> summarizePool(job, "rewardSummary")).toList());
            if (region.get("supplementalJobs") instanceof List<?> jobs)
                displayedRegion.put("supplementalJobs",
                    jobs.stream().map(WarframeBountyRewardSummaryMapper::summarizeSupplementalJob).toList());
            if (region.get("staticRewardPools") instanceof List<?> pools)
                displayedRegion.put("staticRewardPools",
                    pools.stream().map(pool -> summarizePool(pool, "rewards")).toList());
            return displayedRegion;
        }).toList();
    }

    /**
     * 将熔城各档候选池按已确认的据点合并，并将各据点共有的物品只列一次。
     *
     * @param regions 当前轮换及已采纳的候选奖池
     * @return 已按据点身份附加候选掉落的本轮任务和独立奖池
     */
    static List<Map<?, ?>> summarizeFornax(List<Map<?, ?>> regions) {
        return summarize(regions).stream().<Map<?, ?>>map(region -> {
            if (!(region.get("staticRewardPools") instanceof List<?> pools))
                return region;
            Map<String, List<Object>> bySite = new LinkedHashMap<>();
            Map<String, String> siteNames = new LinkedHashMap<>();
            List<Object> otherPools = new ArrayList<>();
            for (Object value : pools) {
                if (value instanceof Map<?, ?> pool && pool.get("siteKey") instanceof String siteKey
                    && pool.get("site") instanceof String name && pool.get("rewards") instanceof List<?> rewards) {
                    bySite.computeIfAbsent(siteKey, key -> new ArrayList<>()).addAll(rewards);
                    siteNames.putIfAbsent(siteKey, name);
                } else {
                    otherPools.add(value);
                }
            }
            if (bySite.isEmpty())
                return region;
            Map<String, Map<String, Map<String, Object>>> siteRewards = new LinkedHashMap<>();
            bySite.forEach((site, rewards) -> siteRewards.put(site, rewardsByIdentity(rewards)));
            Set<String> shared = new LinkedHashSet<>();
            if (siteRewards.size() > 1) {
                shared.addAll(siteRewards.values().iterator().next().keySet());
                siteRewards.values().forEach(rewards -> shared.retainAll(rewards.keySet()));
            }
            List<Map<String, Object>> sharedRewards = new ArrayList<>();
            Map<String, Map<String, Object>> sites = new LinkedHashMap<>();
            siteRewards.forEach((site, rewards) -> {
                List<Map<String, Object>> unique = rewards.entrySet().stream()
                    .filter(entry -> !shared.contains(entry.getKey())).map(Map.Entry::getValue).toList();
                sites.put(site,
                    Map.of("name", siteNames.get(site), "blueprints",
                        unique.stream().filter(WarframeBountyRewardSummaryMapper::isWarframeBlueprint).toList(),
                        "rewards", unique.stream().filter(reward -> !isWarframeBlueprint(reward)).toList()));
                rewards.forEach((key, reward) -> {
                    if (shared.contains(key))
                        sharedRewards.add(reward);
                });
            });
            Map<Object, Object> result = new LinkedHashMap<>(region);
            if (region.get("siteBounties") instanceof List<?> currentSites)
                result.put("siteBounties", currentSites.stream().map(site -> attachCandidates(site, sites)).toList());
            result.put("fornaxSites", List.copyOf(sites.values()));
            result.put("fornaxSharedRewards", summarizeRewards(sharedRewards));
            result.put("staticRewardPools", otherPools);
            return result;
        }).toList();
    }

    /** 以官方据点标识绑定候选，未匹配奖池交给单独的静态展示区。 */
    private static Object attachCandidates(Object site, Map<String, Map<String, Object>> candidates) {
        if (!(site instanceof Map<?, ?> siteRow) || !(siteRow.get("key") instanceof String key))
            return site;
        Map<String, Object> pool = candidates.remove(key);
        if (pool == null)
            return site;
        Map<Object, Object> displayedSite = new LinkedHashMap<>(siteRow);
        displayedSite.put("candidatePool", pool);
        return displayedSite;
    }

    /** @param reward 已确认身份的掉落；@return 是否为战甲部件的蓝图。 */
    private static boolean isWarframeBlueprint(Map<String, Object> reward) {
        return reward.get("itemKey") instanceof String key && key.startsWith(WARFRAME_BLUEPRINT_PATH);
    }

    /**
     * 整理当前档位的候选奖池，保留任务自己的显示字段。
     *
     * @param job 补充赏金任务
     * @return 用于图片的任务行
     */
    private static Object summarizeSupplementalJob(Object job) {
        if (!(job instanceof Map<?, ?> jobRow) || !(jobRow.get("candidateRewardPool") instanceof Map<?, ?> pool))
            return job;
        Map<Object, Object> displayedJob = new LinkedHashMap<>(jobRow);
        displayedJob.put("candidateRewardPool", summarizePool(pool, "rewards"));
        return displayedJob;
    }

    /**
     * 从一份任务或候选奖励池提取图片条目。
     *
     * @param pool 含有奖励数据的任务或候选池
     * @param displayField 图片模板读取的奖励字段
     * @return 包含图片奖励清单的副本
     */
    private static Object summarizePool(Object pool, String displayField) {
        if (!(pool instanceof Map<?, ?> poolRow) || !(poolRow.get("rewards") instanceof List<?> rewards))
            return pool;
        Map<Object, Object> displayedPool = new LinkedHashMap<>(poolRow);
        List<?> visible = Boolean.TRUE.equals(poolRow.get("rotationOnly")) ? rewards.stream().filter(
            value -> !(value instanceof Map<?, ?> reward) || !Boolean.TRUE.equals(reward.get("fixedAcrossRotations")))
            .toList() : rewards;
        displayedPool.put(displayField, summarizeRewards(visible));
        return displayedPool;
    }

    /**
     * 按物品键合并，同名的不同物品保留独立条目；后续出现的图标可补齐首条。
     *
     * @param rewards 本轮奖池中的已解析奖励
     * @return 按首次出现顺序排列的名称和配图
     */
    private static List<Map<String, Object>> summarizeRewards(List<?> rewards) {
        return List.copyOf(rewardsByIdentity(rewards).values());
    }

    /** @param rewards 奖池奖励；@return 保留展示信息的物品身份索引。 */
    private static Map<String, Map<String, Object>> rewardsByIdentity(List<?> rewards) {
        Map<String, Map<String, Object>> rewardsByKey = new LinkedHashMap<>();
        for (Object reward : rewards) {
            if (!(reward instanceof Map<?, ?> rewardRow))
                continue;
            String displayName = rewardName(rewardRow);
            // 未解析的轮换物品交给模板显示原键，避免将整行误报成仅有固定奖励。
            String itemKey =
                rewardRow.get("itemKey") instanceof String key && CharSequenceUtil.isNotBlank(key) ? key : null;
            if (itemKey == null && displayName == null)
                continue;
            String identity = itemKey == null ? displayName : itemKey;
            Map<String, Object> displayedReward = rewardsByKey.computeIfAbsent(identity, key -> new LinkedHashMap<>());
            if (itemKey != null)
                displayedReward.putIfAbsent("itemKey", itemKey);
            if (displayName != null)
                displayedReward.putIfAbsent("displayName", displayName);
            if (rewardRow.get("probability") instanceof Number probability && probability.doubleValue() > 0)
                displayedReward.putIfAbsent("probability", probability);
            if (rewardRow.get("imageUrl") instanceof String imageUrl && CharSequenceUtil.isNotBlank(imageUrl))
                displayedReward.putIfAbsent("imageUrl", imageUrl);
            if (rewardRow.get("imageLayers") instanceof List<?> layers && !layers.isEmpty())
                displayedReward.putIfAbsent("imageLayers", layers);
        }
        return rewardsByKey;
    }

    /**
     * @param rewardRow 原始奖励行
     * @return 仅使用可读的奖励名称
     */
    private static String rewardName(Map<?, ?> rewardRow) {
        for (String field : List.of("displayName", "item", "itemKey")) {
            if (rewardRow.get(field) instanceof String text && CharSequenceUtil.isNotBlank(text)
                && !WarframeWorldStateResolutionMapper.isProtocolLabel(text))
                return text;
        }
        return null;
    }
}
