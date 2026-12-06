package com.nnm.bot.warframe.runtime.pojo.vo.riven;

import com.nnm.bot.core.plugin.annotation.CommandTextHidden;
import java.util.List;

/** 紫卡分析的卡型、配装及热门词条数据。 */
public record WarframeRivenInsightsVO(String englishName, String layout, Double disposition,
    List<WeaponVO> compatibleWeapons, List<SpliceVO> splices, GuidanceVO guidance, DpsVO dps) {

    /** 与同一张紫卡兼容的武器名称与官方配图。 */
    public record WeaponVO(String name, String englishName, @CommandTextHidden String iconUrl) {
    }

    /** 官方配方，数值是在保留已知单条词条浮动时得到的参考估算。 */
    public record SpliceVO(String source, String partner, String target, boolean partnerOnCard, Double estimate,
        String unit, String grade) {
    }

    /** 热门推荐的来源、顺序与适用的武器范围。 */
    public record GuidanceVO(String weapon, boolean variantSpecific, String reviewedAt, List<RankedStatVO> positive,
        List<RankedStatVO> negative, List<SynergyVO> synergies, String notice, String source) {
    }

    /** 同一推荐列表内从 1 开始的上游顺序。 */
    public record RankedStatVO(int rank, String code, String name) {
    }

    /** 上游给出的协同搭配及其组成词条。 */
    public record SynergyVO(String label, List<String> stats) {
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
