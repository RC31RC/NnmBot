package com.nnm.bot.warframe.runtime.client.riven;

import cn.hutool.core.collection.CollUtil;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nnm.bot.warframe.runtime.rawdata.riven.RivenDpsMcpRequestRawData;
import com.nnm.bot.warframe.runtime.rawdata.riven.RivenDpsMcpRequestRawData.ToolRawData;
import com.nnm.bot.warframe.runtime.rawdata.riven.RivenDpsMcpResponseRawData;
import com.nnm.bot.warframe.runtime.rawdata.riven.RivenDpsMcpResponseRawData.ContentRawData;
import com.nnm.bot.warframe.runtime.rawdata.riven.RivenDpsMcpResponseRawData.PayloadRawData;
import com.nnm.bot.warframe.runtime.rawdata.riven.RivenDpsMcpResponseRawData.ResultRawData;
import jakarta.annotation.Resource;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;

/** 兼容 WFSim 的 JSON 与流式响应，故障仅影响可选的配装窗口。 */
@Component
@Slf4j
public class WarframeRivenDpsClient {
    /** 外部协议的一次性、有响应大小上限的 HTTP 调用。 */
    @Resource
    private WarframeRivenDpsHttpExchange exchange;
    /** 复用应用的类型化 JSON 绑定。 */
    @Resource
    private ObjectMapper objectMapper;

    /**
     * 读取可公开查询的 WFSim 工具结果。
     *
     * @param tool 工具名称
     * @param arguments 工具的结构化请求参数
     * @return 合法结果；HTTP、协议或工具失败时为空
     */
    public Optional<PayloadRawData> read(String tool, Map<String, ?> arguments) {
        try {
            ResponseEntity<String> response =
                exchange.call(new RivenDpsMcpRequestRawData("2.0", 1, "tools/call", new ToolRawData(tool, arguments)));
            if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null)
                return Optional.empty();
            String body = response.getBody().strip();
            if (!body.startsWith("{")) {
                body = body.lines().filter(line -> line.startsWith("data:"))
                    .map(line -> line.substring("data:".length()).stripLeading()).collect(Collectors.joining("\n"));
            }
            RivenDpsMcpResponseRawData envelope = objectMapper.readValue(body, RivenDpsMcpResponseRawData.class);
            ResultRawData result = envelope == null ? null : envelope.result();
            if (result == null || result.isError())
                return Optional.empty();
            if (result.structuredContent() != null)
                return Optional.of(result.structuredContent());
            return readTextPayload(result);
        } catch (RestClientException | JsonProcessingException failure) {
            log.debug("WFSim read failed, tool={}, cause={}", tool, failure.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    private Optional<PayloadRawData> readTextPayload(ResultRawData result) throws JsonProcessingException {
        for (ContentRawData content : CollUtil.emptyIfNull(result.content())) {
            if (content != null && content.text() != null && content.text().stripLeading().startsWith("{"))
                return Optional.of(objectMapper.readValue(content.text(), PayloadRawData.class));
        }
        return Optional.empty();
    }
}
