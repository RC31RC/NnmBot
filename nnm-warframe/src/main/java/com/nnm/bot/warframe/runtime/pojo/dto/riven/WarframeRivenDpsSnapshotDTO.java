package com.nnm.bot.warframe.runtime.pojo.dto.riven;

import java.util.List;

/**
 * 固定测试基准下的第一名和领先配装中出现较多的正负词条。
 *
 * @param winner 没有已发布排名时为空
 * @param sampleCount 通过校验的领先配装数量
 * @param positive 正词条的出现次数摘要
 * @param negative 负词条的出现次数摘要
 */
public record WarframeRivenDpsSnapshotDTO(WinnerDTO winner, int sampleCount, List<StatDTO> positive,
    List<StatDTO> negative) {
    /** 旧缓存没有榜单字段，读取时仍可展示其中的第一名。 */
    public WarframeRivenDpsSnapshotDTO {
        positive = positive == null ? List.of() : List.copyOf(positive);
        negative = negative == null ? List.of() : List.copyOf(negative);
    }

    /** 词条编码和它在这一组不同配装中出现的次数。 */
    public record StatDTO(String code, long appearances) {
    }

    /** 用已采纳的词条编码保存一份排名结果，展示名称由读取方解析。 */
    public record WinnerDTO(String mode, double score, List<String> bonuses, String malus, String url) {
    }

    /** 空身份表示 WFSim 没有找到与官方名称唯一对应的武器。 */
    public record WeaponDTO(String id) {
    }
}
