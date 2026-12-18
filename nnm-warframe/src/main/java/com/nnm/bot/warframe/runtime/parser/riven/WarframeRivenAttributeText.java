package com.nnm.bot.warframe.runtime.parser.riven;

import cn.hutool.core.text.CharSequenceUtil;
import cn.hutool.core.util.BooleanUtil;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenAttributeDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenAttributeDTO.ParameterDTO;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 官方词条文本规则，解析和展示共用同一套占位符与名称处理。 */
public final class WarframeRivenAttributeText {
    private static final Set<String> SEARCH_PLACEHOLDERS = Set.of("has", "none");
    private static final Pattern LEADING_EFFECT_SIGN = Pattern.compile("^[+＋−-]\\s*");
    private static final Pattern PERCENT_CARD_EFFECT = Pattern.compile("^\\|val\\|\\h*%\\h*(.+)$");
    public static final String SHARED_FIRE_RATE = "fire_rate_/_attack_speed";

    /** 仅通过静态方法处理已采纳的定义。 */
    private WarframeRivenAttributeText() {}

    /** 是否可以出现在实际卡面或推荐结果中。 */
    public static boolean cardAttribute(WarframeRivenAttributeDTO details) {
        return CharSequenceUtil.isNotBlank(details.code()) && !BooleanUtil.isTrue(details.searchOnly())
            && !SEARCH_PLACEHOLDERS.contains(details.code());
    }

    /** 截图、挂牌和融合共用卡面定义。排除检索占位，同一编码按采纳顺序取第一项。 */
    public static Map<String, WarframeRivenAttributeDTO>
        indexCardDefinitions(List<WarframeRivenAttributeDTO> definitions) {
        Map<String, WarframeRivenAttributeDTO> byCode = new LinkedHashMap<>();
        for (WarframeRivenAttributeDTO definition : definitions) {
            if (cardAttribute(definition))
                byCode.putIfAbsent(definition.code(), definition);
        }
        return byCode;
    }

    /** 提取官方伤害或速度模板中的名称，去掉百分比值插槽。 */
    public static String percentCardLabel(ParameterDTO parameter) {
        Matcher template = PERCENT_CARD_EFFECT.matcher(CharSequenceUtil.trimToEmpty(parameter.description()));
        return template.matches() ? template.group(1).strip() : "";
    }

    /** 去掉官方译名附带的展示符号，词条的实际方向由卡面数值和属性语义确定。 */
    public static String unsignedEffectName(String effectName) {
        return LEADING_EFFECT_SIGN.matcher(CharSequenceUtil.trimToEmpty(effectName)).replaceFirst("");
    }
}
