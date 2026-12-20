package com.nnm.bot.warframe.persistent.official.mapper.market;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.persistent.official.constant.WarframeMarketItemTags;
import com.nnm.bot.warframe.persistent.official.pojo.dto.market.OfficialMarketItemDTO;

/** 市场目录和实时行情共用的图片地址选择规则。 */
public final class WarframeMarketImages {
    private static final String MARKET_ASSETS = "https://warframe.market/static/assets/";

    private static final String UNKNOWN_ICON = "items/unknown.png";

    /** 仅提供无状态的图片映射。 */
    private WarframeMarketImages() {}

    /** MOD 和赋能使用市场商品完整图，其他物品沿用游戏图优先。 */
    public static String adoptedIcon(OfficialMarketItemDTO officialMarketItemDTO) {
        if (officialMarketItemDTO.getTags() != null
            && (officialMarketItemDTO.getTags().contains(WarframeMarketItemTags.MOD_TAG)
                || officialMarketItemDTO.getTags().contains(WarframeMarketItemTags.ARCANE_TAG)))
            return CharSequenceUtil.firstNonBlank(imageUrl(officialMarketItemDTO.getIconUrl()),
                imageUrl(officialMarketItemDTO.getIcon()), imageUrl(officialMarketItemDTO.getThumbUrl()),
                imageUrl(officialMarketItemDTO.getGameItemIconUrl()));
        return CharSequenceUtil.firstNonBlank(imageUrl(officialMarketItemDTO.getGameItemIconUrl()),
            imageUrl(officialMarketItemDTO.getIconUrl()), imageUrl(officialMarketItemDTO.getIcon()),
            imageUrl(officialMarketItemDTO.getThumbUrl()));
    }

    /** 市场 v2 可用相对资源路径表示图标，将其补为可渲染的地址。 */
    public static String imageUrl(String path) {
        if (CharSequenceUtil.isBlank(path) || UNKNOWN_ICON.equals(path) || (MARKET_ASSETS + UNKNOWN_ICON).equals(path))
            return null;
        if (path.startsWith("https://"))
            return path;
        return path.startsWith("items/") ? MARKET_ASSETS + path : null;
    }
}
