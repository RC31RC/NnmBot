package com.nnm.bot.warframe.runtime.pojo.vo.riven;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.nnm.bot.core.plugin.annotation.CommandTextHidden;
import com.nnm.bot.warframe.runtime.mapper.WarframeTimeDisplay;
import java.time.Instant;
import java.util.List;

/** 紫卡分析的卡型、配装与市场补充数据。 */
public record WarframeRivenInsightsVO(String englishName, String layout, Double disposition, Integer referenceRank,
    boolean assumedRank, List<WeaponVO> compatibleWeapons, List<SpliceVO> splices, MarketVO market, DpsVO dps) {

    /** 与同一张紫卡兼容的武器名称与官方配图。 */
    public record WeaponVO(String name, String englishName, @CommandTextHidden String iconUrl) {
    }

    /** 官方配方，数值是在保留已知单条词条浮动时得到的参考估算。 */
    public record SpliceVO(String source, String partner, String target, boolean partnerOnCard, Double estimate,
        String unit, String grade) {
    }

    /** 跨平台归一后的出现率及同组换一词条的挂牌价差信号。 */
    public record HotStatVO(String code, String name, int count, double sharePercent, double weightedSharePercent,
        Double premiumPlatinum, int matchedGroups, double score) {
    }

    /** 同卡型的高价挂牌热门榜及实际平台覆盖。 */
    public record MarketVO(List<String> platforms, Instant observedAt, int sampleSize, int upstreamCount,
        List<HotStatVO> positive, List<HotStatVO> negative, String notice) {
        /** @return 样本采集的北京时间。 */
        @JsonProperty(value = "observedAtLabel", access = JsonProperty.Access.READ_ONLY)
        public String observedAtLabel() {
            return observedAt == null ? null : WarframeTimeDisplay.format(observedAt);
        }
    }

    /** WFSim 已发布的同组合配装参考，评分单位取决于其基准。 */
    public record DpsVO(String weapon, List<DpsBuildVO> rows, String notice, int sampleSize, List<DpsStatVO> positive,
        List<DpsStatVO> negative, DpsBuildVO bestBuild, List<DpsEffectVO> effects) {
    }

    /** 同卡型高分配装中的词条支持数及整套配装的平均基准增幅。 */
    public record DpsStatVO(String code, String name, int count, double meanGainPercent) {
    }

    /** 固定其余词条，比较当前词条与一个已发布的替换词条的实测配装差异。 */
    public record DpsEffectVO(String name, String replacement, boolean negative, double score, double replacementScore,
        double differencePercent) {
    }

    /** 同一武器变体、基准及模式的评分对比。 */
    public record DpsBuildVO(String benchmark, String mode, double baseline, double score, double gainPercent,
        String url, List<String> bonuses, String malus, boolean exact) {
    }
}
