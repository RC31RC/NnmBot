package com.nnm.bot.warframe.plugin.runtime.vendor;

import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.persistent.official.service.image.WarframeImageResolver;
import com.nnm.bot.warframe.runtime.constant.WarframeValenceElement;
import com.nnm.bot.warframe.runtime.mapper.WarframeTimeDisplay;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.WarframeWeaponVendorVO.WeaponVO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.WeaponVendorCardVO;
import com.nnm.bot.warframe.runtime.service.vendor.WarframeVendorRotationService;
import jakarta.annotation.Resource;
import java.time.Instant;
import java.util.List;

/** 查询两位玄骸商人的当期武器、兑换价格和已核对的元素加成。 */
@BotPluginCommand(code = WarframeCommandCodes.WEAPON_VENDORS)
public final class WeaponVendorsPlugin extends BotPlugin<Void> {
    /** 提供管理端与命令共用的轮换数据和商品图片。 */
    @Resource
    private WarframeVendorRotationService warframeVendorRotationService;

    /** 按受管文本图标索引查找元素图，不改变管理端的元素代码。 */
    @Resource
    private WarframeImageResolver warframeImageResolver;

    /** 将两个商人各自的轮次起点和到期时刻转换为北京时间。 */
    @Override
    public CommandResult handle(CommandInvocation invocation, Void parsed) {
        List<WeaponVendorCardVO.VendorVO> vendors = warframeVendorRotationService.weapons().vendors().stream()
            .map(vendor -> new WeaponVendorCardVO.VendorVO(vendor.label(),
                WarframeTimeDisplay.formatMinute(Instant.parse(vendor.round())),
                WarframeTimeDisplay.formatMinute(vendor.expiry()), vendor.batch(),
                vendor.weapons().stream().map(this::weaponCard).toList()))
            .toList();
        return CommandResult.html(new WeaponVendorCardVO(vendors));
    }

    /** 元素缺图时保留文字，未识别的代码也不丢弃。 */
    private WeaponVendorCardVO.WeaponVO weaponCard(WeaponVO weapon) {
        WarframeValenceElement element = WarframeValenceElement.find(weapon.element());
        String label = element == null ? weapon.element() : element.getLabel();
        String icon = element == null ? null : warframeImageResolver.resolveTextIcon(element.getIconToken(), null);
        return new WeaponVendorCardVO.WeaponVO(weapon.name(), weapon.imageUrl(), label, icon, weapon.bonusPercent(),
            weapon.bonusSource(), weapon.prices());
    }
}
