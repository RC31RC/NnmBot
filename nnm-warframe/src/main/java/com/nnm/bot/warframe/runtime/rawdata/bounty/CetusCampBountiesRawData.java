package com.nnm.bot.warframe.runtime.rawdata.bounty;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.Map;

/**
 * 营地轮次补充协议，只绑定希图斯分组。
 *
 * @param expiry 官方轮次对应的 Unix 毫秒
 * @param camps 帐篷标识到任务定义路径
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record CetusCampBountiesRawData(Long expiry,
    @JsonProperty("CetusSyndicate")
    Map<String, List<String>> camps) {
}
