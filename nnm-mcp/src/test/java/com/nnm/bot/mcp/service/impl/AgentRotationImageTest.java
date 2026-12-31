package com.nnm.bot.mcp.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.spy;

import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.ocr.OcrTextResult;
import com.nnm.bot.warframe.runtime.ocr.WarframeRotationScreenshot;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.AcrithisVO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.AcrithisVO.OfferVO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.WarframeWeaponVendorVO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.WarframeWeaponVendorVO.VendorVO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.WarframeWeaponVendorVO.WeaponVO;
import com.nnm.bot.warframe.runtime.service.vendor.impl.WarframeVendorRotationServiceImpl;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** 截图只采用可唯一匹配的商品，核对与文字录入等价的选择及误识别边界。 */
class AgentRotationImageTest {
    private final WarframeVendorRotationServiceImpl vendors = spy(new WarframeVendorRotationServiceImpl());

    /** 名称含空白时允许 OCR 分词，只采纳全名，命中超额商品仍拒绝。 */
    @Test
    void acceptsOnlyKnownWeeklyItems() {
        List<OfferVO> offers = List.of(new OfferVO("a", "物品甲", null, 1, List.of(), false, Set.of()),
            new OfferVO("b", "物品乙", null, 1, List.of(), false, Set.of()),
            new OfferVO("c", "物品丙", null, 1, List.of(), false, Set.of()));
        doReturn(new AcrithisVO(Instant.now(), "GitHub", List.of(), 2, offers, List.of())).when(vendors).acrithis();
        assertThat(vendors.prepareAcrithisFromScreenshot(rows("物品 甲", "物品乙 × 1", "确认 0123456789abcdef")))
            .isEqualTo(vendors.prepareAcrithis(List.of("物品甲", "物品乙")));
        assertThat(vendors.prepareAcrithisFromScreenshot(rows("非物品甲", "物品乙")).selection().keys()).containsExactly("b");
        assertThatThrownBy(() -> vendors.prepareAcrithisFromScreenshot(rows("物品甲", "物品乙", "物品丙")))
            .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> rows("物品甲").matchDistinctOffers(List.of("物品甲", "物品 甲")))
            .isInstanceOf(BusinessException.class);
    }

    /** 不从图标猜元素，不从多把武器或多个百分数中挑选。 */
    @Test
    void requiresUniqueWeaponElementAndPercent() {
        List<WeaponVO> weapons = List.of(new WeaponVO("a", "信条甲", null, List.of(), null, null, null),
            new WeaponVO("b", "信条乙", null, List.of(), null, null, null));
        VendorVO vendor = new VendorVO("TENET", "信条", "round", Instant.now(), "A", weapons);
        doReturn(new WarframeWeaponVendorVO(List.of(), List.of(vendor))).when(vendors).weapons();
        assertThat(vendors.prepareObservationFromScreenshot(rows("信条 甲", "火焰 +52.8％")))
            .isEqualTo(vendors.prepareObservation("信条甲", "火焰", new BigDecimal("52.8")));
        for (WarframeRotationScreenshot image : List.of(rows("信条甲", "52%"), rows("信条甲", "火焰", "60.1%"),
            rows("信条甲", "火焰", "52%", "43%"), rows("信条甲", "火焰", "电击", "52%"), rows("信条甲", "信条乙", "火焰", "52%"),
            rows("信条甲", "火焰", "-52%"), rows("信条甲", "火焰", "暴击52%")))
            assertThatThrownBy(() -> vendors.prepareObservationFromScreenshot(image))
                .isInstanceOf(BusinessException.class);
    }

    /** 构造等价的 OCR 行。 */
    private static WarframeRotationScreenshot rows(String... lines) {
        return new WarframeRotationScreenshot(new OcrTextResult("", List.of(lines)));
    }
}
