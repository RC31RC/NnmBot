package com.nnm.bot.warframe.runtime.cache;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import tools.jackson.databind.json.JsonMapper;

/** 仅编码 WM 续算状态和核验统计。榜单与轮次保持明文，日常查榜无需解压。 */
final class WarframeRivenMarketCacheCodec {
    // 对计数、名次和组合方向省略 0 / false，读取时按对应的基本类型还原。
    private static final JsonInclude.Value OMIT_DEFAULT =
        JsonInclude.Value.empty().withValueInclusion(JsonInclude.Include.NON_DEFAULT);
    private static final JsonSetter.Value READ_DEFAULT = JsonSetter.Value.forValueNulls(Nulls.AS_EMPTY);
    private static final JsonMapper JSON = JsonMapper.builder()
        .withConfigOverride(int.class,
            config -> config.setIncludeAsProperty(OMIT_DEFAULT).setNullHandling(READ_DEFAULT))
        .withConfigOverride(boolean.class,
            config -> config.setIncludeAsProperty(OMIT_DEFAULT).setNullHandling(READ_DEFAULT))
        .build();

    /** 编解码器无可变状态。 */
    private WarframeRivenMarketCacheCodec() {}

    /** 各字段独立存为可直接查看的 JSON，字段名和有效数值保持原样。 */
    static String encode(Object field) {
        return JSON.writeValueAsString(field);
    }

    /** 缺失字段保持空值，损坏的状态不得被误当成首次采样覆盖原榜。 */
    static <T> T decode(String field, Class<T> type) {
        return field == null ? null : JSON.readValue(field, type);
    }
}
