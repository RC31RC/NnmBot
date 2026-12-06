package com.nnm.bot.warframe.persistent.official.mapper.crafting;

import static com.nnm.bot.warframe.persistent.official.constant.OfficialDataConstants.OFFICIAL_SOURCE_CODE;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.pojo.vo.crafting.WarframeRecipeVO;
import java.util.*;
import org.springframework.stereotype.Component;
import static com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialValues.*;
import com.nnm.bot.warframe.persistent.official.pojo.dto.crafting.OfficialRecipeDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.crafting.OfficialDojoRecipeDTO;
import com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialValues;

/** 将具体官方字段转换为OfficialRecipeMapper展示结构，不读取字符串 JSON 路径。 */
@Component
public class OfficialRecipeMapper {
    /**
     * 按实际输入类型选择编译期字段映射。
     *
     * @param warframeOfficialRecordRead 当前数据行。
     * @return 单个配方及材料的展示条目。
     */
    public WarframeRecipeVO.EntryVO map(WarframeOfficialRecordReadDTO warframeOfficialRecordRead) {
        return switch (warframeOfficialRecordRead.data()) {
            case OfficialRecipeDTO value -> map(warframeOfficialRecordRead, value);
            case OfficialDojoRecipeDTO value -> map(warframeOfficialRecordRead, value);
            default -> null;
        };
    }

    /**
     * OfficialRecipeDTO 的具体字段映射。
     *
     * @param row 当前数据行。
     * @param officialRecipe 待处理的字段值。
     * @return 单个配方及材料的展示条目。
     */
    private WarframeRecipeVO.EntryVO map(WarframeOfficialRecordReadDTO row, OfficialRecipeDTO officialRecipe) {
        List<WarframeRecipeVO.IngredientVO> ingredients = new ArrayList<>();
        for (OfficialRecipeDTO.IngredientsDTO item : values(officialRecipe.getIngredients())) {
            Long quantity = count(item.getItemCount());
            ingredients.add(new WarframeRecipeVO.IngredientVO(first(item.getItemType()),
                first(item.getItemNameZh(), item.getItemNameEn(), item.getItemName()),
                quantity == null ? 0 : quantity));
        }
        return new WarframeRecipeVO.EntryVO(row.bkey(), first(officialRecipe.getUniqueName()), name(row),
            first(officialRecipe.getRecipeKind()), "", first(officialRecipe.getResultType()),
            first(officialRecipe.getResultItemNameZh(), officialRecipe.getResultItemNameEn(),
                officialRecipe.getResultItemName(), officialRecipe.getName()),
            count(officialRecipe.getBuildPrice()), count(officialRecipe.getBuildTime()),
            count(officialRecipe.getSkipBuildTimePrice()), null, count(officialRecipe.getNum()),
            first(officialRecipe.getQuantityBasis()), ingredients, "",
            first(officialRecipe.getResultItemIconUrl(), officialRecipe.getIconUrl()), OFFICIAL_SOURCE_CODE,
            "ROOT_SELECTED");
    }

    /**
     * OfficialDojoRecipeDTO 的具体字段映射。
     *
     * @param row 当前数据行。
     * @param officialDojoRecipe 待处理的字段值。
     * @return 单个配方及材料的展示条目。
     */
    private WarframeRecipeVO.EntryVO map(WarframeOfficialRecordReadDTO row, OfficialDojoRecipeDTO officialDojoRecipe) {
        List<WarframeRecipeVO.IngredientVO> ingredients = new ArrayList<>();
        for (OfficialDojoRecipeDTO.IngredientsDTO item : values(officialDojoRecipe.getIngredients())) {
            Long quantity = count(item.getItemCount());
            ingredients
                .add(new WarframeRecipeVO.IngredientVO(first(item.getItemType()), "", quantity == null ? 0 : quantity));
        }
        return new WarframeRecipeVO.EntryVO(row.bkey(), "", name(row), "dojo", "",
            first(officialDojoRecipe.getResultType()), first(officialDojoRecipe.getName()),
            count(officialDojoRecipe.getPrice()), count(officialDojoRecipe.getTime()),
            count(officialDojoRecipe.getSkipTimePrice()), count(officialDojoRecipe.getReplicatePrice()), null, "",
            ingredients, first(officialDojoRecipe.getIcon()), first(officialDojoRecipe.getIconUrl()),
            OFFICIAL_SOURCE_CODE, "ROOT_SELECTED");
    }
}
