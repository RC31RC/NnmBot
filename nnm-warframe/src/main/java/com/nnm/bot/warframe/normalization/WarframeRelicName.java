package com.nnm.bot.warframe.normalization;

import com.nnm.bot.warframe.persistent.official.constant.WarframeRelicEra;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 识别包含纪元和编号的完整遗物名称，其他输入仍可按奖励或获取地点搜索。 */
public record WarframeRelicName(WarframeRelicEra era, String code) {
    private static final Pattern FULL_NAME = Pattern.compile(
        "(?i)(Lith|Meso|Neo|Axi|前纪|古纪|中纪|后纪|亚希)\\s*([A-Z][1-9][0-9]{0,2})(?:\\s*(?:Relic|遗物))?");

    /** @return 唯一纪元和编号，奖励词与不完整编号不视为完整名称。 */
    public static Optional<WarframeRelicName> from(String input) {
        if (input == null)
            return Optional.empty();
        Matcher matcher = FULL_NAME.matcher(input.strip());
        if (!matcher.matches())
            return Optional.empty();
        WarframeRelicEra era = switch (matcher.group(1).toLowerCase(Locale.ROOT)) {
            case "lith", "古纪" -> WarframeRelicEra.LITH;
            case "meso", "前纪" -> WarframeRelicEra.MESO;
            case "neo", "中纪" -> WarframeRelicEra.NEO;
            case "axi", "后纪", "亚希" -> WarframeRelicEra.AXI;
            default -> throw new IllegalStateException("无法识别已匹配的遗物纪元");
        };
        return Optional.of(new WarframeRelicName(era, matcher.group(2).toUpperCase(Locale.ROOT)));
    }

    /** @return 目录中的英文完整名称。 */
    public String english() {
        return era.english() + " " + code + " Relic";
    }

    /** @return 目录中的中文完整名称。 */
    public String chinese() {
        return era.chinese() + " " + code + " 遗物";
    }
}
