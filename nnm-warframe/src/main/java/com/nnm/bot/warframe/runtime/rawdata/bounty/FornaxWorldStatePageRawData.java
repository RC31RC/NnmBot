package com.nnm.bot.warframe.runtime.rawdata.bounty;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

/** worldstate.wf.wiki 首页数据中与熔城轮换相关的协议字段。 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record FornaxWorldStatePageRawData(String server, String lang, Long timestamp, Bounties bounties) {

    /** 轮换到期毫秒和本站支持的地区赏金分组。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Bounties(Long expiry, List<Group> groups) {
    }

    /** 以稳定据点标识串起对应的本轮任务。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Group(String tag, String name, List<Job> jobs) {
    }

    /** 页面已解析的节点、任务类型和附加条件。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Job(String node, String mission, String challenge) {
    }
}
