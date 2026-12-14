package com.nnm.bot.warframe.runtime.pojo.vo.worldstate;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.nnm.bot.core.plugin.annotation.CommandTextHidden;
import java.math.BigDecimal;

/** 世界数据页面和命令模板共用的计价项，包含原币金额及其图标。 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record WarframeWorldPriceVO(@CommandTextHidden String currencyKey, @CommandTextHidden BigDecimal amount,
    @CommandTextHidden String iconUrl, @JsonPropertyDescription("报价") String displayText,
    @CommandTextHidden
    String qualifier) {

    /**
     * 组装原币金额、图标和可直接展示的文字。
     *
     * @param currencyKey 货币业务身份。
     * @param amount 原币金额。
     * @param iconUrl 已解析的货币图标，可为空。
     * @param label 货币展示名称或适用范围。
     * @param qualifier 使用货币图标时仍需呈现的报价说明，可为空。
     * @return 带原币种和展示文字的计价项。
     */
    public static WarframeWorldPriceVO of(String currencyKey, BigDecimal amount, String iconUrl, String label,
        String qualifier) {
        return new WarframeWorldPriceVO(currencyKey, amount, iconUrl,
            amount.stripTrailingZeros().toPlainString() + " " + label, qualifier);
    }

    /** @return 图标旁的十进制金额，保留完整数值并避免科学计数法 */
    @JsonProperty("amountText")
    @CommandTextHidden
    public String amountText() {
        return amount == null ? null : amount.stripTrailingZeros().toPlainString();
    }
}
