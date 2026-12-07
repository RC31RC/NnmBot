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

    /** WFSim 在同一测试基准下公布的代表变体第一名。 */
    public record DpsVO(String weapon, String benchmark, String mode, double score, List<String> bonuses,
        String malus, String url, int sampleCount, List<DpsStatVO> positive, List<DpsStatVO> negative) {
    }

    /** 对应词条在高分配装中的出现次数。 */
    public record DpsStatVO(String name, long appearances) {
    }
}
