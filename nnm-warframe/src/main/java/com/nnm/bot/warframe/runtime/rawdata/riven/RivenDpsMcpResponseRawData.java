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

    /** 武器查询返回 rows，紫卡分析返回 weapon 与 groups。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PayloadRawData(Boolean ok, List<WeaponRawData> rows, String weapon, List<GroupRawData> groups) {
    }

    /** WFSim 的具体武器身份。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record WeaponRawData(String id, String name) {
    }

    /** 每个基准和模式都有各自独立的无紫卡基准。 */
    @JsonNaming(SnakeCaseStrategy.class)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record GroupRawData(String ruler, String rulerId, String mode, ScoreRawData rivenFree,
        List<BuildRawData> rivens) {
    }

    /** 同场景的无紫卡基准。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ScoreRawData(Double score) {
    }

    /** 榜单上的已评分词条组合。 */
    @JsonNaming(SnakeCaseStrategy.class)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record BuildRawData(Double score, StatIdsRawData statIds, String link) {
    }

    /** WFSim 词条身份。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record StatIdsRawData(List<String> bonuses, String malus) {
    }
}
