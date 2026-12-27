package com.nnm.bot.warframe.runtime.client.arbitration;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nnm.bot.warframe.runtime.config.arbitration.WarframeArbitrationRatingProperties;
import com.nnm.bot.warframe.runtime.config.jackson.WarframeInputBinding;
import com.nnm.bot.warframe.runtime.pojo.dto.arbitration.ArbitrationRatingDayDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.arbitration.ArbitrationRatingDayDTO.SampleDTO;
import com.nnm.bot.warframe.runtime.rawdata.arbitration.ArbitrationLeaderboardRawData;
import com.nnm.bot.warframe.runtime.rawdata.arbitration.ArbitrationLeaderboardRawData.CalendarRawData;
import com.nnm.bot.warframe.runtime.rawdata.arbitration.ArbitrationLeaderboardRawData.DayRawData;
import com.nnm.bot.warframe.runtime.rawdata.arbitration.ArbitrationLeaderboardRawData.RunRawData;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

/** 串行读取公开榜单，只向采集任务交付日期和分页都已核对的完整战绩。 */
@Component
public class WarframeArbitrationRatingClient {
    private static final int PAGE_SIZE = 50;
    private static final int MAX_DAILY_ROWS = 5_000;
    private static final int MIN_DURATION_SECONDS = 1_800;

    /** 强类型 HTTP 接口，自带单页大小和超时限制。 */
    @Resource
    private WarframeArbitrationRatingHttpExchange warframeArbitrationRatingHttpExchange;
    /** 请求之间的等待只占用本轮采集任务，允许 RDT 取消。 */
    @Resource
    private WarframeArbitrationRatingProperties warframeArbitrationRatingProperties;
    /** 从应用映射器派生本协议专用的严格绑定器。 */
    @Resource
    private ObjectMapper objectMapper;
    private ObjectMapper inputMapper;

    /** 禁止错误类型被宽松转换为场数或收益。 */
    @PostConstruct
    void initialize() {
        inputMapper = WarframeInputBinding.strictMapper(objectMapper)
            .enable(DeserializationFeature.FAIL_ON_NULL_CREATOR_PROPERTIES);
    }

    /** 验证站点日期，未覆盖的历史日期交由明细接口核实。 */
    public Map<LocalDate, Integer> calendar(LocalDate today) throws InterruptedException {
        Thread.sleep(warframeArbitrationRatingProperties.getRequestInterval());
        CalendarRawData calendar = decode(warframeArbitrationRatingHttpExchange.calendar(), CalendarRawData.class);
        if (!today.toString().equals(calendar.today()) || calendar.days().isEmpty())
            throw new IllegalArgumentException("仲裁战绩日历日期或范围无效");
        LocalDate first = LocalDate.parse(calendar.first());
        Map<LocalDate, Integer> counts = new TreeMap<>();
        for (DayRawData entry : calendar.days()) {
            LocalDate date = LocalDate.parse(entry.day());
            if (date.isAfter(today) || date.isBefore(first) || entry.count() < 0 || entry.count() > MAX_DAILY_ROWS
                || counts.putIfAbsent(date, entry.count()) != null)
                throw new IllegalArgumentException("仲裁战绩日历包含无效记录");
        }
        if (!counts.containsKey(today.minusDays(1)))
            throw new IllegalArgumentException("仲裁战绩日历缺少上一比赛日");
        return counts;
    }

    /** 区间总量来自同一查询的第一页，用来发现日历覆盖范围外的迟报或删除。 */
    public int count(LocalDate from, LocalDate through) throws InterruptedException {
        return page(from, through, 1).total();
    }

    /** 按比赛日拉全分页。上传时间可以跨日，不能用 createdAt 再次切分。 */
    public ArbitrationRatingDayDTO collectDay(LocalDate day, LocalDate today, Integer expected)
        throws InterruptedException {
        List<SampleDTO> samples = new ArrayList<>();
        Set<UUID> ids = new HashSet<>();
        int pageNumber = 1;
        int total;
        do {
            ArbitrationLeaderboardRawData page = page(day, day, pageNumber++);
            total = page.total();
            if (total > MAX_DAILY_ROWS || (expected != null && total != expected))
                throw new IllegalArgumentException("仲裁战绩场数与日历或前页不一致 " + day);
            expected = total;
            for (RunRawData run : page.rows()) {
                UUID id = UUID.fromString(run.id());
                if (run.rank() != samples.size() + 1 || !id.toString().equalsIgnoreCase(run.id()) || !ids.add(id)
                    || run.durationSec() < MIN_DURATION_SECONDS)
                    throw new IllegalArgumentException("仲裁战绩身份或时长无效 " + day);
                samples.add(new SampleDTO(id, run.nodeId(), run.perHour()));
            }
        } while (samples.size() < total);
        return new ArbitrationRatingDayDTO(day, today, samples);
    }

    /** 拒绝缺页、超量以及尚未到尾页的空响应。 */
    private ArbitrationLeaderboardRawData page(LocalDate from, LocalDate through, int page)
        throws InterruptedException {
        Thread.sleep(warframeArbitrationRatingProperties.getRequestInterval());
        ArbitrationLeaderboardRawData result =
            decode(warframeArbitrationRatingHttpExchange.page(page, from.toString(), through.toString()),
                ArbitrationLeaderboardRawData.class);
        int remaining = result.total() - (page - 1) * PAGE_SIZE;
        if (result.total() < 0 || result.rows().size() != Math.min(PAGE_SIZE, remaining)
            || (page > 1 && result.rows().isEmpty()))
            throw new IllegalArgumentException("仲裁战绩分页不完整 " + from + " 第 " + page + " 页");
        return result;
    }

    /** 只解析固定协议，对外不输出战绩原文。 */
    private <T> T decode(ResponseEntity<String> response, Class<T> type) {
        if (!response.getStatusCode().is2xxSuccessful() || !response.hasBody())
            throw new IllegalStateException("仲裁排行榜未返回有效响应，HTTP " + response.getStatusCode().value());
        try {
            T payload = inputMapper.readValue(response.getBody(), type);
            if (payload == null)
                throw new IllegalArgumentException("仲裁排行榜返回空数据");
            return payload;
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("仲裁排行榜格式无效", exception);
        }
    }
}
