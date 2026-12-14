package com.nnm.bot.warframe.runtime.pojo.vo.market;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Collectors;

/** 单张查价卡的物品、价格及常用货币图标。 */
public record WarframeMarketBatchPriceVO(List<QuoteVO> items, String ducatsIcon, String platinumIcon, TotalsVO totals,
    boolean matched) {
    /** 保留输入顺序并快照化输出清单。 */
    public WarframeMarketBatchPriceVO {
        items = List.copyOf(items);
    }

    /** @return 图像不可用时可直接发送的查价结果 */
    public String summary() {
        String heading = totals == null ? "批量查价\n" : "批量查价\n" + totals.summary() + "\n";
        return items.stream().map(QuoteVO::summary).collect(Collectors.joining("\n", heading, ""));
    }

    /** 每行展示单件价格及杜卡德，截图中重复出现的物品只占一行。 */
    public record QuoteVO(String name, String iconUrl, Integer ducats, BigDecimal ratio, BigDecimal price,
        String notice, int screenshotQuantity) {
        /** @return 含重复格数量的文本报价 */
        private String summary() {
            String label = screenshotQuantity > 1 ? name + " ×" + screenshotQuantity : name;
            String platinum = price == null ? notice : price.stripTrailingZeros().toPlainString() + " 白金";
            return label + " · " + platinum + (ducats == null ? "" : " · " + ducats + " 杜卡德");
        }
    }

    /** 两种货币按各自可确认的截图格数累计，缺失报价时可以独立展示小计。 */
    public record TotalsVO(int screenshotCount, BigDecimal platinum, Integer ducats, int pricedCount,
        int ducatCount) {
        /** @return 含分别覆盖格数的文本汇总 */
        private String summary() {
            String platinumText = platinum == null ? "—" : platinum.stripTrailingZeros().toPlainString();
            return "截图 %d 格 · 白金折算 %s（%d/%d 格） · 杜卡德 %s（%d/%d 格）"
                .formatted(screenshotCount, platinumText, pricedCount, screenshotCount,
                    ducats == null ? "—" : ducats.toString(), ducatCount, screenshotCount);
        }
    }
}
