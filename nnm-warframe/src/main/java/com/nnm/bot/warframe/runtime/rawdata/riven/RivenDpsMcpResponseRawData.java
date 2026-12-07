package com.nnm.bot.warframe.runtime.rawdata.riven;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import java.util.List;

/** WFSim 武器查找与紫卡榜单共用的 JSON-RPC 响应。 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RivenDpsMcpResponseRawData(ResultRawData result) {
    /** MCP 可直接返回结构化资料，旧工具也可能把 JSON 放在 text 内容中。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ResultRawData(boolean isError, PayloadRawData structuredContent, List<ContentRawData> content) {
    }

    /** 兼容 MCP 的文本内容。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ContentRawData(String text) {
    }

    /** 武器查找与榜单共用 rows，工具决定每行有哪些字段。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PayloadRawData(Boolean ok, List<RowRawData> rows, String weapon) {
    }

    /** 武器身份行提供 id、name，榜单行提供排名、形态及紫卡实测结果。 */
    @JsonNaming(SnakeCaseStrategy.class)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RowRawData(String id, String name, Integer rank, String rulerId, String mode, Boolean riven,
        Double score, StatIdsRawData rivenStats, String link) {
    }

    /** WFSim 词条身份。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record StatIdsRawData(List<String> bonuses, String malus) {
    }
}
