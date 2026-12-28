package com.nnm.bot.warframe.runtime.pojo.vo.riven;

import com.nnm.bot.core.plugin.annotation.CommandTextHidden;
import java.util.List;

/** 按原料分组的融合配方和同一武器族最近发布的推荐。 */
public record WarframeRivenSpliceVO(String weaponName, @CommandTextHidden String weaponIconUrl, String layout,
    List<DirectionVO> directions, WarframeRivenReferencesVO references) {
    /** 一个原料词条与其全部搭配。 */
    public record DirectionVO(StatVO source, List<RecipeVO> recipes) {
    }

    /** 当前原料的另一项输入和融合产物。 */
    public record RecipeVO(StatVO partner, StatVO result) {
    }

    /** 当前变体满级正词条的指定卡型参考范围，资料不足时保留原词条。 */
    public record StatVO(String code, String name, String imageUrl, String rangeText) {
    }
}
