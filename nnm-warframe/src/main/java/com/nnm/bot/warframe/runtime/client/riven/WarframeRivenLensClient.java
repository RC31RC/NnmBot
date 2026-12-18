package com.nnm.bot.warframe.runtime.client.riven;

import com.nnm.bot.common.http.HttpDiagnostics;
import com.nnm.bot.warframe.runtime.rawdata.riven.RivenLensGuidanceRawData;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenLensSnapshotDTO;
import jakarta.annotation.Resource;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;

/** 将 RivenLens 的 HTTP 或协议故障限制在可选的热门窗口。 */
@Component
@Slf4j
public class WarframeRivenLensClient {
    /** 在后台刷新时对已确认武器发起有界读取。 */
    @Resource
    private WarframeRivenLensHttpExchange warframeRivenLensHttpExchange;

    /**
     * @param weapon 已确认的武器英文名
     * @param weaponClass 上游支持的类别，可为空
     * @return 有推荐内容的资料，接口失败时为空
     */
    public Optional<WarframeRivenLensSnapshotDTO> read(String weapon, String weaponClass) {
        try {
            ResponseEntity<RivenLensGuidanceRawData> response =
                warframeRivenLensHttpExchange.guidance(weapon, weaponClass);
            RivenLensGuidanceRawData rivenLensGuidanceRawData = response.getBody();
            if (!response.getStatusCode().is2xxSuccessful() || rivenLensGuidanceRawData == null
                || !rivenLensGuidanceRawData.ok()) {
                log.debug("RivenLens read unavailable, status={}", response.getStatusCode().value());
                return Optional.empty();
            }
            return Optional.of(new WarframeRivenLensSnapshotDTO(
                rivenLensGuidanceRawData.result() != null && rivenLensGuidanceRawData.result().guidance() != null
                    ? rivenLensGuidanceRawData.result() : null));
        } catch (RestClientException failure) {
            Throwable root = NestedExceptionUtils.getMostSpecificCause(failure);
            log.debug("RivenLens 请求失败 异常={} 根因={} 详情={}", failure.getClass().getSimpleName(),
                root.getClass().getSimpleName(), HttpDiagnostics.safeFailureMessage(root.getMessage(), null));
            return Optional.empty();
        }
    }
}
