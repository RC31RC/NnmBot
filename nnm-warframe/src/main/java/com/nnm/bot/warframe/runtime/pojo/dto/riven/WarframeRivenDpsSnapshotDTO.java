package com.nnm.bot.warframe.runtime.pojo.dto.riven;

import java.util.List;
import java.util.Map;

/** 日任务已计算的 WFSim 推荐及同卡面组合对照所需的已评分配装。 */
public record WarframeRivenDpsSnapshotDTO(boolean weaponFound, List<BuildDTO> builds,
    Map<Integer, RankingDTO> rankings) {
    /** 同卡型的已发布正、负词条排名。 */
    public record RankingDTO(List<StatDTO> positive, List<StatDTO> negative) {
    }

    /** 使用项目的词条编码；命令只查询显示名称。 */
    public record StatDTO(String code, int count, double meanGainPercent) {
    }

    /** 武器确认结果；null 表示来源暂缺，空字符串表示本次未找到唯一武器。 */
    public record WeaponDTO(String id) {
    }

    /** 以 WFSim 词条编码保存评分，展示时再按当前社区映射翻译。 */
    public record BuildDTO(String benchmark, String mode, double baseline, double score, double gainPercent, String url,
        List<String> bonuses, String malus) {
    }
}
