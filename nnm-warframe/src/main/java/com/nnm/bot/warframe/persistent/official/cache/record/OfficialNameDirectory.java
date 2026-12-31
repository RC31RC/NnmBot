package com.nnm.bot.warframe.persistent.official.cache.record;

import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * 官方配方、掉落的多名称倒排目录。只在所属快照构建时填充，发布后只读。 同一行可以有多个名称，两个值完全相同的独立奖池行则必须保留。
 */
public final class OfficialNameDirectory<T> {
    private final Map<String, List<T>> rowsByName = new LinkedHashMap<>();

    /** 一次登记一行业务数据。中英文规范化后相同也只登记一次。 */
    public void add(T row, String... labels) {
        for (String label : labels) {
            if (label == null || label.startsWith("/"))
                continue;
            String key = WarframeNameNormalizer.item(label);
            if (key.isEmpty())
                continue;
            List<T> rows = rowsByName.computeIfAbsent(key, ignored -> new ArrayList<>());
            if (rows.isEmpty() || rows.getLast() != row)
                rows.add(row);
        }
    }

    /** 单个规范键直接取只读视图，多键按命中顺序合并同一行的引用。 */
    public List<T> exact(List<String> keys) {
        if (keys.isEmpty())
            return List.of();
        if (keys.size() == 1)
            return Collections.unmodifiableList(rowsByName.getOrDefault(keys.getFirst(), List.of()));
        return collect(keys.stream());
    }

    /** 未命中的普通关键词只扫描去重后的名称，避免反复规范化同名的每行详情。 */
    public List<T> fragments(String key) {
        if (key.isEmpty())
            return List.of();
        return collect(rowsByName.keySet().stream().filter(name -> name.contains(key)));
    }

    /** 按引用去重，保留各自独立的来源、分组和概率。 */
    private List<T> collect(Stream<String> keys) {
        Set<T> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        return keys.flatMap(key -> rowsByName.getOrDefault(key, List.of()).stream()).filter(seen::add).toList();
    }
}
