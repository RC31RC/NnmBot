package com.nnm.bot.warframe.runtime.mapper.worldstate;

import cn.hutool.core.text.CharSequenceUtil;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/** 将赏金快照引用的本轮奖池转换为命令图片的条目。 */
final class WarframeBountyRewardSummaryMapper {
    /** 仅提供展示映射。 */
    private WarframeBountyRewardSummaryMapper() {}

    /**
     * 为官方赏金任务附加本轮奖池摘要。候选奖池仍使用各自的原始条目。
     *
     * @param regions 已解析并补齐图标的地区数据
     * @return 附加本轮奖池摘要的地区数据
     */
    static List<Map<?, ?>> summarize(List<Map<?, ?>> regions) {
        return regions.stream().<Map<?, ?>>map(region -> {
            if (!(region.get("jobs") instanceof List<?> jobs))
                return region;
            Map<Object, Object> displayedRegion = new LinkedHashMap<>(region);
            displayedRegion.put("jobs", jobs.stream().map(job -> {
                if (!(job instanceof Map<?, ?> jobRow) || !(jobRow.get("rewards") instanceof List<?> rewards))
                    return job;
                Map<Object, Object> displayedJob = new LinkedHashMap<>(jobRow);
                displayedJob.put("rewardSummary", summarizeRewards(rewards));
                return displayedJob;
            }).toList());
            return displayedRegion;
        }).toList();
    }

    /**
     * 与管理端本轮奖池一致，按物品身份和数量合并，保留首次出现顺序及各分组的掉率区间。
     *
     * @param rewards 本轮奖池中的已解析奖励
     * @return 每种物品和数量的唯一展示记录
     */
    private static List<Map<String, Object>> summarizeRewards(List<?> rewards) {
        Map<RewardKey, RewardSummary> rewardsByKey = new LinkedHashMap<>();
        for (Object reward : rewards) {
            if (!(reward instanceof Map<?, ?> rewardRow))
                continue;
            String displayName = rewardName(rewardRow);
            if (displayName == null)
                continue;
            Object itemKey = rewardRow.get("itemKey");
            BigDecimal count = decimal(rewardRow.get("count"));
            RewardKey rewardKey = new RewardKey(itemKey == null ? displayName : itemKey,
                count == null ? null : count.stripTrailingZeros());
            RewardSummary rewardSummary = rewardsByKey.computeIfAbsent(rewardKey, key -> {
                Map<String, Object> displayedReward = new LinkedHashMap<>();
                displayedReward.put("displayName", displayName);
                if (count != null)
                    displayedReward.put("count", count.stripTrailingZeros().toPlainString());
                return new RewardSummary(displayedReward, new TreeSet<>());
            });
            BigDecimal probability = decimal(rewardRow.get("probability"));
            if (probability != null)
                rewardSummary.probabilities().add(probability);
            if (rewardRow.get("imageUrl") instanceof String imageUrl && CharSequenceUtil.isNotBlank(imageUrl))
                rewardSummary.displayedReward().putIfAbsent("imageUrl", imageUrl);
            if (rewardRow.get("imageLayers") != null)
                rewardSummary.displayedReward().putIfAbsent("imageLayers", rewardRow.get("imageLayers"));
        }
        return rewardsByKey.values().stream().map(rewardSummary -> {
            TreeSet<BigDecimal> probabilities = rewardSummary.probabilities();
            Map<String, Object> displayedReward = rewardSummary.displayedReward();
            if (!probabilities.isEmpty())
                displayedReward.put("minProbability", probabilities.getFirst());
            if (probabilities.size() > 1)
                displayedReward.put("maxProbability", probabilities.getLast());
            return displayedReward;
        }).toList();
    }

    /**
     * @param rewardRow 原始奖励行
     * @return 名称优先，缺失时使用原始物品键
     */
    private static String rewardName(Map<?, ?> rewardRow) {
        for (String field : List.of("displayName", "itemKey", "item")) {
            if (rewardRow.get(field) instanceof String text && CharSequenceUtil.isNotEmpty(text))
                return text;
        }
        return null;
    }

    /**
     * @param value 协议中的数量或概率
     * @return 有限的数值，缺失或非数值时返回 null
     */
    private static BigDecimal decimal(Object value) {
        return value instanceof Number number && Double.isFinite(number.doubleValue())
            ? new BigDecimal(number.toString()) : null;
    }

    /** 与管理端一致，通过物品身份与掉落数量定位一条本轮奖池记录。 */
    private record RewardKey(Object itemKey, BigDecimal count) {}

    /** 本轮奖池条目的展示内容与不同分组给出的概率。 */
    private record RewardSummary(Map<String, Object> displayedReward, TreeSet<BigDecimal> probabilities) {}
}
