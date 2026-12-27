package com.nnm.bot.warframe.persistent.official.pojo.vo.reference;

import java.math.BigDecimal;

/** 资料查找只返回公开名称和掉落事实，数据库主键及原始 JSON 留在业务层。 */
public final class WarframeCatalogVO {
    /** 仅作为相关结果类型的容器。 */
    private WarframeCatalogVO() {}

    /** 同名物品按来源类别展示，便于继续精确查询。 */
    public record NameVO(String category, String name, String english) {
    }

    /** 名称解析只传公开身份。歧义针对整个候选集，末页只有一项时仍需澄清。 */
    public record EntityVO(String category, String name, String english, String source, boolean ambiguous) {
    }

    /** 两种概率均沿用来源百分数，保留概率作用范围，不推算综合概率。 */
    public record DropVO(String item, String english, String source, String group, BigDecimal count,
        BigDecimal dropChancePercent, BigDecimal sourceDropChancePercent, String probabilityScope, String rarity) {
    }
}
