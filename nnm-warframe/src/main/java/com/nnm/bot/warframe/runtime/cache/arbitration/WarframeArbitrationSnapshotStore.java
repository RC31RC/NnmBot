package com.nnm.bot.warframe.runtime.cache.arbitration;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.runtime.config.arbitration.WarframeArbitrationSourceProperties;
import com.nnm.bot.warframe.runtime.pojo.dto.arbitration.ArbitrationScheduleEntryDTO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

/** 每个 JVM 仅保留一份有界不可变排期快照；重启后重新拉取，不写数据库或 Redis。 */
@Component
public class WarframeArbitrationSnapshotStore {
    @Resource
    private WarframeArbitrationSourceProperties warframeArbitrationSourceProperties;

    private final AtomicReference<Snapshot> current = new AtomicReference<>(new Snapshot(List.of(), null, Set.of()));

    /**
     * 读取当前有效快照或业务状态。
     *
     * @return 快照对象。
     */
    public Snapshot current() {
        return current.get();
    }

    /**
     * 替换当前内容并保持所属业务数据的一致性。
     *
     * @param entries 条目集合。
     * @param fetchedAt 拉取时间时刻。
     */
    public void replace(List<ArbitrationScheduleEntryDTO> entries, Instant fetchedAt) {
        if (entries == null || entries.size() > warframeArbitrationSourceProperties.getMaxRecords())
            throw new IllegalArgumentException("Invalid arbitration snapshot size");
        List<ArbitrationScheduleEntryDTO> sortedEntries =
            entries.stream().sorted(Comparator.comparing(ArbitrationScheduleEntryDTO::activation)).toList();
        Set<String> filterLabels = sortedEntries.stream().flatMap(ArbitrationScheduleEntryDTO::filterLabels)
            .filter(CharSequenceUtil::isNotBlank).collect(Collectors.toUnmodifiableSet());
        current.set(new Snapshot(sortedEntries, fetchedAt, filterLabels));
    }

    /** 同一轮排期与去重后的检索词表在一次替换中发布。 */
    public record Snapshot(List<ArbitrationScheduleEntryDTO> entries, Instant fetchedAt, Set<String> filterLabels) {
        /**
         * 构造快照，并保存初始化参数。
         *
         * @param entries 条目集合。
         * @param fetchedAt 拉取时间时刻。
         * @param filterLabels 可匹配的显示名集合。
         */
        public Snapshot {
            entries = List.copyOf(entries);
            filterLabels = Set.copyOf(filterLabels);
        }
    }
}
