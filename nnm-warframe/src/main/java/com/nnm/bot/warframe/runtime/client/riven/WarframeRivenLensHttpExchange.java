package com.nnm.bot.warframe.runtime.client.riven;

import com.nnm.bot.warframe.runtime.rawdata.riven.RivenLensGuidanceRawData;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;

/** RivenLens 武器推荐的只读 HTTP 协议。 */
public interface WarframeRivenLensHttpExchange {
    /**
     * @param weapon 已确认的武器英文名
     * @param weaponClass 已确认且由 RivenLens 支持的类别，可为空
     * @return 站点返回的推荐资料和 HTTP 状态
     */
    @GetExchange("/api/secure-profile-guidance")
    ResponseEntity<RivenLensGuidanceRawData> guidance(@RequestParam("weapon") String weapon,
        @RequestParam(name = "class", required = false) String weaponClass);
}
