package com.nnm.bot.warframe.runtime.service.riven.impl;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenFamilyDTO;
import com.nnm.bot.warframe.persistent.official.service.upgrades.WarframeRivenWeaponService;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.AuctionType;
import com.nnm.bot.warframe.runtime.constant.WarframeRivenErrorCode;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketItemDTO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenPriceTrendVO;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketService;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketWeaponMatcher;
import com.nnm.bot.warframe.runtime.service.riven.WarframeRivenPriceTrendService;
import com.nnm.bot.warframe.runtime.service.riven.WarframeRivenPriceHistoryService;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketItemDTO.WarframeMarketItemI18nDTO;
import jakarta.annotation.Resource;
import java.util.List;
import org.springframework.stereotype.Service;

/** 用与挂牌命令相同的武器身份查询低价区走势。 */
@Service
public class WarframeRivenPriceTrendServiceImpl implements WarframeRivenPriceTrendService {

    /** 与紫卡挂单命令共用武器匹配。 */
    @Resource
    private WarframeMarketWeaponMatcher weaponMatcher;
    /** 提供按拍卖类型缓存的实时武器目录。 */
    @Resource
    private WarframeMarketService marketService;
    /** 读取低价区的有效采样日。 */
    @Resource
    private WarframeRivenPriceHistoryService history;
    /** 为市场武器的精确游戏路径补齐官方配图与倾向。 */
    @Resource
    private WarframeRivenWeaponService weaponCatalog;

    @Override
    public WarframeRivenPriceTrendVO find(String input) {
        List<WarframeMarketItemDTO> weapons = marketService.fetchAuctionWeapons(AuctionType.RIVEN.getCode());
        BusinessAssert.isTrue(!weapons.isEmpty(), WarframeRivenErrorCode.WEAPON_CATALOG_UNAVAILABLE);
        List<WarframeMarketItemDTO> matches = weaponMatcher.match(input, weapons, false);
        BusinessAssert.isTrue(!matches.isEmpty(), WarframeRivenErrorCode.WEAPON_NOT_FOUND);
        BusinessAssert.isTrue(matches.size() == 1, WarframeRivenErrorCode.WEAPON_AMBIGUOUS);
        WarframeMarketItemDTO weapon = matches.getFirst();

        String displayName = CharSequenceUtil.blankToDefault(weapon.localizedName("zh-hans"), weapon.slug());
        String englishName = weapon.localizedName("en");
        WarframeMarketItemI18nDTO localized = weapon.i18n().getOrDefault("zh-hans", weapon.i18n().get("en"));
        WarframeRivenFamilyDTO family =
            CharSequenceUtil.isBlank(weapon.gameRef()) ? null : weaponCatalog.family(weapon.gameRef()).orElse(null);
        String icon = family != null ? family.selected().iconUrl() : localized == null ? "" : localized.icon();
        return new WarframeRivenPriceTrendVO(displayName, englishName, weapon.slug(), icon,
            family == null ? null : family.disposition(), history.find(weapon.slug()));
    }
}
