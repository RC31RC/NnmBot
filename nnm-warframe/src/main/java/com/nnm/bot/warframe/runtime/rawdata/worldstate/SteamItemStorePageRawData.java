package com.nnm.bot.warframe.runtime.rawdata.worldstate;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/** Steam Item Store AJAX 响应，商品卡片由 results_html 承载。 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record SteamItemStorePageRawData(Boolean success, Integer start, @JsonProperty("total_count") Integer totalCount,
    @JsonProperty("results_html") String resultsHtml) {
}
