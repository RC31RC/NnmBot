package com.nnm.bot.warframe.runtime.pojo.dto.vendor;

import com.nnm.bot.warframe.runtime.constant.WeeklyShopSource;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/** 每个商人每周一份 JSON。只记补录商品、按商品和材料索引的修正数量及最后编辑来源。 */
public record WeeklyShopDTO<T>(T selection, Map<String, Map<String, Integer>> quantities, WeeklyShopSource source) {
    /** 撤销最后一项编辑后，保存响应和下次查询应给出相同的来源。 */
    public WeeklyShopDTO {
        if (selection == null && quantities.isEmpty())
            source = WeeklyShopSource.GITHUB;
    }

    /** 尚无编辑时直接使用 GitHub 本周数据。 */
    public static <T> WeeklyShopDTO<T> empty() {
        return new WeeklyShopDTO<>(null, Map.of(), WeeklyShopSource.GITHUB);
    }

    /** 未修改的材料使用采集报价或官方参考值。 */
    public Integer quantity(String offerKey, String currencyKey) {
        return quantities.getOrDefault(offerKey, Map.of()).get(currencyKey);
    }

    /** 选择商品不改材料报价，重复保存不改变来源。 */
    public WeeklyShopDTO<T> withSelection(T updated, WeeklyShopSource origin) {
        return Objects.equals(updated, selection) ? this : new WeeklyShopDTO<>(updated, quantities, origin);
    }

    /** 管理端仅替换一项材料的数量，撤销时移除空的商品记录。 */
    public WeeklyShopDTO<T> withPrice(WeeklyVendorPriceDTO price) {
        Map<String, Map<String, Integer>> values = new HashMap<>(quantities);
        Map<String, Integer> costs = new HashMap<>(values.getOrDefault(price.offerKey(), Map.of()));
        if (price.amount() == null)
            costs.remove(price.currencyKey());
        else
            costs.put(price.currencyKey(), price.amount().intValueExact());
        if (costs.isEmpty())
            values.remove(price.offerKey());
        else
            values.put(price.offerKey(), Map.copyOf(costs));
        return values.equals(quantities) ? this
            : new WeeklyShopDTO<>(selection, Map.copyOf(values), WeeklyShopSource.ADMIN);
    }
}
