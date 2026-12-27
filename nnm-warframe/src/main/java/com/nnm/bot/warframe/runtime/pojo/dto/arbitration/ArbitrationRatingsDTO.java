package com.nnm.bot.warframe.runtime.pojo.dto.arbitration;

import com.nnm.bot.warframe.runtime.constant.WarframeArbitrationEfficiencyGrade;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Map;

import static com.nnm.bot.warframe.runtime.constant.ArbitrationConstants.RATING_DAYS;

/** 一次发布完整统计区间及节点结果。日期首尾均包含，所有实例读取同一批结果。 */
public record ArbitrationRatingsDTO(LocalDate from, LocalDate through, Instant publishedAt, int samples,
    Map<String, RatingDTO> ratings, Map<String, String> nodeNames) {

    /** 快照发布和反序列化都冻结内容，防止读者看见部分更新。 */
    public ArbitrationRatingsDTO {
        if (from == null || !from.plusDays(RATING_DAYS - 1L).equals(through) || publishedAt == null || samples <= 0
            || ratings.values().stream().mapToLong(RatingDTO::count).sum() != samples)
            throw new IllegalArgumentException("仲裁评级统计窗口或场数无效");
        ratings = Map.copyOf(ratings);
        nodeNames = Map.copyOf(nodeNames);
    }

    /** 文本排期只按节点键查找。仅缺少键的 JSON 排期才允许匹配唯一官方名称。 */
    public RatingDTO rating(ArbitrationScheduleEntryDTO entry) {
        String key = entry.nodeReference();
        if (key == null && entry.node() != null) {
            String name = entry.node().strip();
            if (entry.planet() != null) {
                name = name.replace(" (" + entry.planet() + ")", "").replace("（" + entry.planet() + "）", "");
            }
            key = nodeNames.get(name.strip().toLowerCase(Locale.ROOT));
        }
        return key == null ? null : ratings.get(key);
    }

    /** 典型收益、高效收益、战绩数和评级。已确认无样本与未取得快照分别表达。 */
    public record RatingDTO(Integer median, Integer upperQuartile, int count,
        WarframeArbitrationEfficiencyGrade grade) {
    }
}
