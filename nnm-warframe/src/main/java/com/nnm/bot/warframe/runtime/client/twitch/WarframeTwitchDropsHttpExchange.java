package com.nnm.bot.warframe.runtime.client.twitch;

import com.nnm.bot.warframe.runtime.rawdata.twitch.WarframeTwitchDropsRawData;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

/** Drops Alerts 的公开 Twitch 活动目录协议。 */
@HttpExchange(accept = MediaType.APPLICATION_JSON_VALUE)
public interface WarframeTwitchDropsHttpExchange {
    /** @return HTTP 状态与最近一次扫描的活动目录，目录可包含进行中和即将开始的活动。 */
    @GetExchange("/api/twitch/drops")
    ResponseEntity<WarframeTwitchDropsRawData> fetch();
}
