package com.nnm.bot.warframe.runtime.pojo.vo.vendor;

import com.nnm.bot.core.plugin.annotation.CommandTextHidden;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldPriceVO;
import java.math.BigDecimal;
import java.util.List;

/** 武器商人的命令卡片，仅保留玩家需要的当期商品与已知加成。 */
public record WeaponVendorCardVO(List<VendorVO> vendors) {
    /** 各商人的开放窗口独立计算，时间已转换为北京时间。 */
    public record VendorVO(String label, String round, String expiry, String batch, List<WeaponVO> weapons) {
    }

    /** 未上报加成时仍保留武器和兑换价格。 */
    public record WeaponVO(String name, @CommandTextHidden String imageUrl, String element,
        @CommandTextHidden String elementIconUrl, BigDecimal bonusPercent, String bonusSource,
        List<WarframeWorldPriceVO> prices) {
    }
}
