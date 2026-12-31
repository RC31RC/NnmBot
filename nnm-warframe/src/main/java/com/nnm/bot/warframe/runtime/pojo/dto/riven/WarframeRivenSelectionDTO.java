package com.nnm.bot.warframe.runtime.pojo.dto.riven;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionWeaponDTO;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** 走势和融合先确认唯一武器族。未选定时只带可选武器，不读取历史或推荐数据。 */
public record WarframeRivenSelectionDTO<T>(T value, List<WarframeMarketAuctionWeaponDTO> choices) {
    /** 查询成功和待选择互斥，不能拿空结果冒充成功。 */
    public WarframeRivenSelectionDTO {
        choices = List.copyOf(choices);
        if (value == null ? choices.size() < 2 : !choices.isEmpty())
            throw new IllegalArgumentException("需要唯一结果或多个候选武器");
    }

    /** 按调用方的业务身份合并同族变体，保留原来优先短英文名的代表选择规则。 */
    public static <K> List<WarframeMarketAuctionWeaponDTO> representatives(List<WarframeMarketAuctionWeaponDTO> matches,
        Function<WarframeMarketAuctionWeaponDTO, K> identity) {
        if (matches.size() < 2)
            return matches;
        Map<K, WarframeMarketAuctionWeaponDTO> families = new LinkedHashMap<>();
        matches.stream()
            .sorted(Comparator
                .comparingInt((WarframeMarketAuctionWeaponDTO weapon) -> CharSequenceUtil.length(weapon.nameEn()))
                .thenComparing(WarframeMarketAuctionWeaponDTO::gameRef))
            .forEach(weapon -> families.putIfAbsent(identity.apply(weapon), weapon));
        return List.copyOf(families.values());
    }
}
