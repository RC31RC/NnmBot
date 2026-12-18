package com.nnm.bot.warframe.plugin.runtime.market;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.OrderFilter;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionEntryDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionWeaponDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketItemSummaryDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketOrderEntryDTO;

/** 将选中的市场挂单格式化为可直接粘贴到游戏聊天框的一行私聊。 */
final class MarketTradeWhisper {

    private MarketTradeWhisper() {
    }

    /** 采用实际挂单等级和变体，并以发出私聊的玩家为主语确定交易方向。 */
    static String order(String name, WarframeMarketItemSummaryDTO warframeMarketItemSummaryDTO,
        WarframeMarketOrderEntryDTO order, OrderFilter contactSide) {
        String listing =
            bilingualName(name, warframeMarketItemSummaryDTO == null ? null : warframeMarketItemSummaryDTO.nameEn());
        if (CharSequenceUtil.isNotBlank(order.subtype())) {
            listing += " (" + order.subtype() + ")";
        }
        listing += detail("rank", order.rank()) + detail("charges", order.charges())
            + detail("amber stars", order.amberStars()) + detail("cyan stars", order.cyanStars());
        return format(order.userName(), contactSide == OrderFilter.BUY ? "sell" : "buy", listing, order.platinum());
    }

    /** 采用一口价、裂罅名称和实际强化等级，方便卖家辨认对应紫卡。 */
    static String riven(WarframeMarketAuctionWeaponDTO weapon, WarframeMarketAuctionEntryDTO auction) {
        String nameEn = CharSequenceUtil.isBlank(weapon.nameEn()) ? null : weapon.nameEn() + " Riven";
        String nameZh = CharSequenceUtil.isBlank(weapon.nameZh())
            || CharSequenceUtil.equalsIgnoreCase(weapon.nameZh(), weapon.nameEn()) ? nameEn : weapon.nameZh() + " 紫卡";
        String listing = bilingualName(nameZh, nameEn);
        WarframeMarketAuctionEntryDTO.AuctionItemDTO item = auction.item();
        if (item != null) {
            if (CharSequenceUtil.isNotBlank(item.name())) {
                listing += " " + item.name();
            }
            listing += detail("rank", item.modRank());
        }
        return format(auction.userName(), "buy", listing, auction.buyoutPrice());
    }

    /** 仅在两个可用名称不同时附上英文。 */
    private static String bilingualName(String localized, String english) {
        if (CharSequenceUtil.isBlank(localized)) {
            return CharSequenceUtil.nullToEmpty(english);
        }
        return CharSequenceUtil.isBlank(english) || localized.equalsIgnoreCase(english)
            ? localized : localized + "(" + english + ")";
    }

    /** 保留值为零的有效挂单字段。 */
    private static String detail(String label, Integer value) {
        return value == null ? "" : " (" + label + " " + value + ")";
    }

    /** 统一挂单文本中的括号，避免游戏将物品名解析为聊天链接。 */
    private static String format(String userName, String direction, String listing, int platinum) {
        String itemText = listing.replace('[', '(').replace(']', ')').replace('"', '\'');
        return "/w %s Hi! I want to %s: \"%s\" for %d platinum. (warframe.market)"
            .formatted(userName.strip(), direction, itemText, platinum).replaceAll("\\R", " ");
    }
}
