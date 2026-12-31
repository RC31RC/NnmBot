package com.nnm.bot.warframe.plugin.persistent.official.reference;

import cn.hutool.core.util.StrUtil;
import com.nnm.bot.warframe.persistent.official.pojo.query.reference.WarframeCatalogQuery;
import com.nnm.bot.warframe.persistent.official.pojo.vo.crafting.WarframeRecipeVO;
import com.nnm.bot.warframe.persistent.official.pojo.vo.equipment.WarframeEquipmentVO;
import com.nnm.bot.warframe.persistent.official.pojo.vo.reference.WarframeCatalogVO.CardVO;
import com.nnm.bot.warframe.persistent.official.pojo.vo.reference.WarframeCatalogVO.DropVO;
import com.nnm.bot.warframe.persistent.official.pojo.vo.reference.WarframeCatalogVO.EntityVO;
import com.nnm.bot.warframe.persistent.official.pojo.vo.reference.WarframeCatalogVO.NameVO;
import com.nnm.bot.warframe.persistent.official.pojo.vo.reference.WarframeCatalogVO.RowVO;
import com.nnm.bot.warframe.persistent.official.pojo.vo.upgrades.WarframeUpgradeVO;
import com.nnm.bot.warframe.runtime.mapper.worldstate.WarframeWorldStateMarkupCleaner;
import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** 只格式化当前页的公开字段，不读取图片、路径或其他资料。 */
final class CatalogPresentation {
    /** 所有转换均为无状态函数。 */
    private CatalogPresentation() {}

    /** 资料类型和页数跟随结果，避免纯文字渠道丢失翻页信息。 */
    static CardVO card(WarframeCatalogQuery query, List<?> entries, int pages) {
        String heading = join(query.section().label(), query.keyword(), query.other(),
            pages > 1 ? query.page() + "/" + pages + " 页" : null);
        return new CardVO(heading, entries.stream().map(CatalogPresentation::row).toList());
    }

    /** 名称候选不猜测版本，装备属性及配方按服务返回的顺序展示。 */
    private static RowVO row(Object entry) {
        return switch (entry) {
            case EntityVO entity -> new RowVO(join(entity.category(), entity.name()),
                join(entity.english(), entity.source(), entity.ambiguous() ? "多项匹配" : null));
            case NameVO name -> new RowVO(join(name.category(), name.name()), name.english());
            case WarframeEquipmentVO.EntryVO equipment -> new RowVO(equipment.name(),
                lines(equipment.description(),
                    equipment.metrics().stream().map(metric -> metric.label() + " " + number(metric.value()))
                        .collect(Collectors.joining("　")),
                    equipment.abilities().stream().map(ability -> join(ability.name(), ability.description()))
                        .collect(Collectors.joining("\n"))));
            case WarframeUpgradeVO.EntryVO upgrade -> new RowVO(join(upgrade.name(), upgrade.english()),
                lines(
                    join(upgrade.rank() == null ? null : upgrade.rank() + upgrade.rankUnit(), upgrade.compatibility()),
                    upgrade.effects().isEmpty() ? upgrade.description() : String.join("\n", upgrade.effects())));
            case WarframeRecipeVO.EntryVO recipe ->
                new RowVO(StrUtil.blankToDefault(recipe.productName(), recipe.name()),
                    join(recipe.buildPrice() == null ? null : recipe.buildPrice() + " 现金", recipe.ingredients().stream()
                        .map(material -> material.name() + " ×" + material.count()).collect(Collectors.joining("、"))));
            case DropVO drop -> new RowVO(join(drop.item(), drop.source(), drop.group()),
                join(drop.count() == null ? null : "数量 " + number(drop.count()),
                    chance("触发", drop.sourceDropChancePercent()), chance("掉落表", drop.dropChancePercent()),
                    chance("单杀", drop.perKillChancePercent()), drop.probabilityScope()));
            default -> throw new IllegalArgumentException("未知资料展示类型");
        };
    }

    /** 仅展示存在的概率，缺失时不能当作零。 */
    private static String chance(String label, BigDecimal percent) {
        return percent == null ? null : label + " " + number(percent) + "%";
    }

    /** 避免小概率以科学计数法显示。 */
    private static String number(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    /** 省略未提供的字段。 */
    private static String join(String... values) {
        return Stream.of(values).filter(StrUtil::isNotBlank).distinct().collect(Collectors.joining(" · "));
    }

    /** 只对群聊文案清理游戏标记和换行。结构化查询保留原始的技能、等级及效果字段。 */
    private static String lines(String... values) {
        return Stream.of(values).filter(StrUtil::isNotBlank).flatMap(String::lines)
            .map(WarframeWorldStateMarkupCleaner::clean).filter(StrUtil::isNotBlank).collect(Collectors.joining("\n"));
    }
}
