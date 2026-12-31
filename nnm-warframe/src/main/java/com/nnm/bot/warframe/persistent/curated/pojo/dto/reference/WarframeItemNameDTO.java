package com.nnm.bot.warframe.persistent.curated.pojo.dto.reference;

import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import java.util.List;
import java.util.regex.Pattern;

/** 一次输入的候选全名，保留版本和部件。别名只提供搜索词，最终身份仍由目标目录确认。 */
public record WarframeItemNameDTO(String input, List<String> candidates, boolean alias) {
    /** 名称索引只接受完整部件名，遗物分词则保留玩家原有的短词。 */
    private static final Pattern NEUROPTICS = Pattern.compile("(?<= )头部(?= *(?:蓝图)?$)");

    /** 固定候选顺序，不允许调用方修改共享的别名列表。 */
    public WarframeItemNameDTO {
        candidates = List.copyOf(candidates);
    }

    /** 同一别名可能指向多个版本，需单个关键词的查询不得擅自取首项。 */
    public String singleOrOriginal() {
        return candidates.size() == 1 ? candidates.getFirst() : input;
    }

    /** 只生成该次查询的查找键，避免把玩家输入写入常驻缓存。 */
    public List<String> keys() {
        return candidates.stream()
            .map(term -> term.contains(" 头部") ? NEUROPTICS.matcher(term).replaceFirst("头部神经光元") : term)
            .map(WarframeNameNormalizer::item).filter(key -> !key.isEmpty()).distinct().toList();
    }
}
