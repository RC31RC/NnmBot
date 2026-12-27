package com.nnm.bot.warframe.runtime.client.arbitration;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

/** 社区仲裁排行榜的战绩日历和按比赛日期分页的明细接口。 */
@HttpExchange(accept = MediaType.APPLICATION_JSON_VALUE)
public interface WarframeArbitrationRatingHttpExchange {
    /** @return 最近各比赛日的战绩总数。 */
    @GetExchange("/api/leaderboard/calendar")
    ResponseEntity<String> calendar();

    /** 按时间排序，起止日期均包含在范围内。 */
    @GetExchange("/api/leaderboard?board=latest")
    ResponseEntity<String> page(@RequestParam("page") int page, @RequestParam("since") String since,
        @RequestParam("until") String until);
}
