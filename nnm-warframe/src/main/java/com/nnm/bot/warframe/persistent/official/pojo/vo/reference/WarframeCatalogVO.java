package com.nnm.bot.warframe.persistent.official.pojo.vo.reference;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Collectors;

/** 资料查找只返回公开名称和掉落事实，数据库主键及原始 JSON 留在业务层。 */
public final class WarframeCatalogVO {
    private static final String MOD_DROPS_BY_SOURCE = "Mod Drops by Source";

    /** 仅作为相关结果类型的容器。 */
    private WarframeCatalogVO() {}

    /** 群聊资料卡的同一行同时用于图片和文字。 */
    public record RowVO(String name, String description) {
    }

    /** 群聊只展示当前页，结构化工具保留原始业务分页。 */
    public record CardVO(String query, List<RowVO> items) {
        /** 渠道缺少模板或无法发图时保留名称和说明。 */
        public String plainText() {
            return query + "\n" + items.stream().map(row -> row.description() == null || row.description().isBlank()
                ? row.name() : row.name() + "\n" + row.description()).collect(Collectors.joining("\n"));
        }
    }

    /** 同名物品按来源类别展示，便于继续精确查询。 */
    public record NameVO(String category, String name, String english) {
    }

    /** 名称解析只传公开身份。歧义针对整个候选集，末页只有一项时仍需澄清。 */
    public record EntityVO(String category, String name, String english, String source, boolean ambiguous) {
    }

    /** 来源说明是官方原文，不代表实测刷新密度。两种概率均以百分数表示，作用范围沿用来源。 */
    public record DropVO(String item, String english, String source, String sourceEnglish, String sourceCategory,
        String sourceDescription, String group, BigDecimal count, BigDecimal dropChancePercent,
        BigDecimal sourceDropChancePercent, String probabilityScope, String rarity) {
        /** 只折算明确按敌人触发、再从表内抽取的 MOD。其它奖励缺少统一的单杀语义，保留原始概率。 */
        @JsonProperty("perKillChancePercent")
        public BigDecimal perKillChancePercent() {
            if (!MOD_DROPS_BY_SOURCE.equals(sourceCategory) || group != null
                || (probabilityScope != null && !probabilityScope.isBlank()) || sourceDropChancePercent == null
                || dropChancePercent == null) {
                return null;
            }
            return sourceDropChancePercent.multiply(dropChancePercent).movePointLeft(2);
        }

        /** 保持掉落视图只读，只为当前页复制有来源说明的行。 */
        public DropVO withSourceDescription(String description) {
            return new DropVO(item, english, source, sourceEnglish, sourceCategory, description, group, count,
                dropChancePercent, sourceDropChancePercent, probabilityScope, rarity);
        }
    }
}
