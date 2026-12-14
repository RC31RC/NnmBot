package com.nnm.bot.warframe.runtime.service.riven.impl;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenFamilyDTO;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialLookupService;
import com.nnm.bot.warframe.persistent.official.service.upgrades.WarframeRivenWeaponService;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.WeaponNameMatch;
import com.nnm.bot.warframe.runtime.constant.WarframeRivenErrorCode;
import com.nnm.bot.warframe.runtime.mapper.market.WarframeMarketItemMapper;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionWeaponDTO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenPriceTrendVO;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketWeaponMatcher;
import com.nnm.bot.warframe.runtime.service.riven.WarframeRivenPriceTrendService;
import com.nnm.bot.warframe.runtime.service.riven.WarframeRivenPriceHistoryService;
import jakarta.annotation.Resource;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/** 用与挂牌命令相同的武器身份查询低价区走势。 */
@Service
public class WarframeRivenPriceTrendServiceImpl implements WarframeRivenPriceTrendService {

    /** 与紫卡挂单命令共用武器匹配。 */
    @Resource
    private WarframeMarketWeaponMatcher weaponMatcher;
    /** 读取低价区的有效采样日。 */
    @Resource
    private WarframeRivenPriceHistoryService warframeRivenPriceHistoryService;
    /** 为市场武器的精确游戏路径补齐官方配图与倾向。 */
    @Resource
    private WarframeRivenWeaponService weaponCatalog;
    /** 使用已经匹配的变体身份获取对应的官方武器介绍。 */
    @Resource
    private WarframeOfficialLookupService officialLookup;

    /**
     * 查找Warframe紫卡价格趋势。
     *
     * @param input 输入
     * @return Warframe紫卡价格趋势
     */
    @Override
    public WarframeRivenPriceTrendVO find(String input) {
        Map<String, WarframeRivenFamilyDTO> families =
            weaponCatalog.families().stream().filter(family -> CharSequenceUtil.isNotBlank(family.marketSlug()))
                .collect(Collectors.toMap(family -> family.selected().uniqueName(), Function.identity()));
        List<
            WarframeMarketAuctionWeaponDTO> weapons =
                families.values().stream()
                    .map(family -> new WarframeMarketAuctionWeaponDTO(family.marketSlug(),
                        family.selected().uniqueName(), family.selected().nameEn(), family.selected().nameZh()))
                    .toList();
        BusinessAssert.isTrue(!weapons.isEmpty(), WarframeRivenErrorCode.WEAPON_CATALOG_UNAVAILABLE);
        List<WarframeMarketAuctionWeaponDTO> matches = weaponMatcher.match(input, weapons, WeaponNameMatch.TYPO);
        BusinessAssert.isTrue(!matches.isEmpty(), WarframeRivenErrorCode.WEAPON_NOT_FOUND);
        BusinessAssert.isTrue(matches.stream().map(WarframeMarketAuctionWeaponDTO::slug).distinct().count() == 1,
            WarframeRivenErrorCode.WEAPON_AMBIGUOUS);

        WarframeMarketAuctionWeaponDTO weapon = matches.stream()
            .min(Comparator
                .comparingInt((WarframeMarketAuctionWeaponDTO warframeMarketAuctionWeapon) -> CharSequenceUtil
                    .length(warframeMarketAuctionWeapon.nameEn()))
                .thenComparing(WarframeMarketAuctionWeaponDTO::gameRef))
            .orElseThrow();
        WarframeRivenFamilyDTO family = families.get(weapon.gameRef());
        String name = CharSequenceUtil.blankToDefault(weapon.displayName(), weapon.slug());
        String weaponKey = weapon.gameRef().toLowerCase(Locale.ROOT);
        WarframeOfficialRecordReadDTO equipment = officialLookup.records(WarframeOfficialDataDomain.WEAPON,
            List.of(weaponKey)).get(weaponKey);
        String description = CharSequenceUtil.blankToDefault(WarframeMarketItemMapper.gameDescription(equipment),
            "可用于 " + name + " 的裂罅 MOD。");
        return new WarframeRivenPriceTrendVO(name, weapon.nameEn(), weapon.slug(), family.selected().iconUrl(),
            description, family.disposition(), warframeRivenPriceHistoryService.find(weapon.slug()));
    }
}
