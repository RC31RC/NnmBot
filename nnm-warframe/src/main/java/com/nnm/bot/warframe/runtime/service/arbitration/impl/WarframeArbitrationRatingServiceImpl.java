package com.nnm.bot.warframe.runtime.service.arbitration.impl;

import com.nnm.bot.warframe.persistent.official.pojo.dto.world.WarframeOfficialRegionDTO;
import com.nnm.bot.warframe.persistent.official.service.reference.WarframeOfficialReferenceReviewService;
import com.nnm.bot.warframe.runtime.cache.arbitration.WarframeArbitrationRatingCache;
import com.nnm.bot.warframe.runtime.client.arbitration.WarframeArbitrationRatingClient;
import com.nnm.bot.warframe.runtime.constant.WarframeArbitrationEfficiencyGrade;
import com.nnm.bot.warframe.runtime.pojo.dto.arbitration.ArbitrationRatingDayDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.arbitration.ArbitrationRatingDayDTO.SampleDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.arbitration.ArbitrationRatingsDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.arbitration.ArbitrationRatingsDTO.RatingDTO;
import com.nnm.bot.warframe.runtime.service.arbitration.WarframeArbitrationRatingService;
import jakarta.annotation.Resource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import static com.nnm.bot.warframe.runtime.constant.ArbitrationConstants.RATING_DAYS;
import static com.nnm.bot.warframe.runtime.constant.ArbitrationConstants.RATING_ZONE;

/** 按北京时间滚动统计已结束的比赛日，结果独立于各实例的排期抓取周期。 */
@Service
@Slf4j
public class WarframeArbitrationRatingServiceImpl implements WarframeArbitrationRatingService {
    /** 独立于排期的榜单接口。 */
    @Resource
    private WarframeArbitrationRatingClient warframeArbitrationRatingClient;
    /** 日样本断点和整批发布边界。 */
    @Resource
    private WarframeArbitrationRatingCache warframeArbitrationRatingCache;
    /** 一轮只读一次已采纳的星图，用节点键核实身份。 */
    @Resource
    private WarframeOfficialReferenceReviewService warframeOfficialReferenceReviewService;
    /** 同一轮固定比赛日窗口，跨日执行也不混入新的比赛日。 */
    @Resource
    private Clock warframeClock;

    /** {@inheritDoc} 先检查共享发布日，正常重启不重复访问榜单。 */
    @Override
    public void refresh() throws InterruptedException {
        LocalDate today = LocalDate.now(warframeClock.withZone(ZoneId.of(RATING_ZONE)));
        LocalDate from = today.minusDays(RATING_DAYS);
        LocalDate through = today.minusDays(1);
        ArbitrationRatingsDTO shared = warframeArbitrationRatingCache.reload();
        if (shared != null && !shared.through().isBefore(through))
            return;
        List<WarframeOfficialRegionDTO> regions = warframeOfficialReferenceReviewService.regions();
        if (regions.isEmpty())
            throw new IllegalStateException("仲裁评级等待采纳官方星图");
        Map<LocalDate, Integer> calendar = warframeArbitrationRatingClient.calendar(today);
        Map<LocalDate, ArbitrationRatingDayDTO> days = warframeArbitrationRatingCache.days(from, today);

        // 轮查最久未核对的一天，覆盖总数不变的更正。同批补齐的日期从近到远轮查，
        // 否则初次补齐后会一直选中次日就滑出窗口的那一天。同轮续跑不重复轮查。
        LocalDate recheck = days.values().stream().anyMatch(day -> day.checkedOn().equals(today)) ? null
            : days.values().stream()
                .min(Comparator.comparing(ArbitrationRatingDayDTO::checkedOn)
                    .thenComparing(ArbitrationRatingDayDTO::day, Comparator.reverseOrder()))
                .map(ArbitrationRatingDayDTO::day).orElse(null);
        for (LocalDate date = through; !date.isBefore(from); date = date.minusDays(1)) {
            ArbitrationRatingDayDTO cached = days.get(date);
            Integer count = calendar.get(date);
            if (cached == null || date.equals(recheck) || (count != null && cached.samples().size() != count))
                days.put(date, collect(date, today, count));
        }

        // 日历只覆盖近期。总量一致时只查一次，旧日期迟报时按区间定位变更日。
        int total = warframeArbitrationRatingClient.count(from, through);
        if (total <= 0)
            throw new IllegalStateException("仲裁战绩窗口为空，保留已发布评级");
        reconcile(days, from, through, total, today);
        ArbitrationRatingsDTO ratings = calculate(days, regions, today);
        if (Thread.currentThread().isInterrupted())
            throw new InterruptedException("仲裁战绩采集已中断");
        if (ratings.samples() != total)
            throw new IllegalStateException("仲裁战绩校验未完成，保留已发布评级");
        warframeArbitrationRatingCache.publish(ratings);
        log.info("仲裁评级已更新 区间={}~{} 场数={} 有战绩节点={}", from, through, ratings.samples(),
            ratings.ratings().values().stream().filter(rating -> rating.count() > 0).count());
    }

    /** 分页完整后才写入断点，不会将半天数据当成可复用结果。 */
    private ArbitrationRatingDayDTO collect(LocalDate date, LocalDate today, Integer expected)
        throws InterruptedException {
        ArbitrationRatingDayDTO batch = warframeArbitrationRatingClient.collectDay(date, today, expected);
        warframeArbitrationRatingCache.saveDay(batch);
        return batch;
    }

    /** 区间差异按天二分，已核对的分支不再请求。单日重新拉取仍须与所属区间总量相符。 */
    private void reconcile(Map<LocalDate, ArbitrationRatingDayDTO> days, LocalDate from, LocalDate through,
        int expected, LocalDate today) throws InterruptedException {
        int count = from.datesUntil(through.plusDays(1)).mapToInt(day -> days.get(day).samples().size()).sum();
        if (count == expected)
            return;
        if (expected < 0)
            throw new IllegalStateException("仲裁区间战绩发生变化");
        if (from.equals(through)) {
            days.put(from, collect(from, today, expected));
            return;
        }
        LocalDate middle = from.plusDays(ChronoUnit.DAYS.between(from, through) / 2);
        int left = warframeArbitrationRatingClient.count(from, middle);
        reconcile(days, from, middle, left, today);
        reconcile(days, middle.plusDays(1), through, expected - left, today);
    }

    /** 全窗口核对唯一战绩 ID。节点缺样本时保留零场，不能据此定为 F。 */
    private ArbitrationRatingsDTO calculate(Map<LocalDate, ArbitrationRatingDayDTO> days,
        List<WarframeOfficialRegionDTO> regions, LocalDate today) {
        Map<String, List<BigDecimal>> amounts = new HashMap<>();
        Map<String, String> names = new HashMap<>();
        for (WarframeOfficialRegionDTO region : regions) {
            String key = region.record().bkey();
            if (amounts.putIfAbsent(key, new ArrayList<>()) != null)
                throw new IllegalStateException("已采纳星图节点键不唯一");
            indexName(names, region.record().officialName(), key);
            indexName(names, region.record().localizedName(), key);
        }
        names.values().removeIf(String::isEmpty);
        Map<UUID, LocalDate> ids = new HashMap<>();
        for (ArbitrationRatingDayDTO batch : days.values()) {
            for (SampleDTO sample : batch.samples()) {
                List<BigDecimal> values = amounts.get(sample.nodeId());
                LocalDate previous = ids.putIfAbsent(sample.id(), batch.day());
                if (values == null || previous != null) {
                    // 只让异常比赛日重新下载，避免坏断点导致后续 180 天都无法发布。
                    warframeArbitrationRatingCache.discardDay(batch);
                    if (previous != null && !previous.equals(batch.day()))
                        warframeArbitrationRatingCache.discardDay(days.get(previous));
                    throw new IllegalArgumentException("仲裁战绩存在未知节点或跨日重复 " + batch.day());
                }
                values.add(sample.perHour());
            }
        }
        Map<String, RatingDTO> ratings = new HashMap<>();
        amounts.forEach((key, values) -> ratings.put(key, rate(values)));
        return new ArbitrationRatingsDTO(today.minusDays(RATING_DAYS), today.minusDays(1), warframeClock.instant(),
            ids.size(), ratings, names);
    }

    /** 重名节点不参与无键排期的名称匹配，避免按遍历顺序误配。 */
    private void indexName(Map<String, String> names, String name, String key) {
        if (name != null && !name.isBlank())
            names.merge(name.strip().toLowerCase(Locale.ROOT), key, (left, right) -> left.equals(right) ? left : "");
    }

    /** 每场同权，包括真实的零收益。样本不足时高效收益和评级都留空。 */
    static RatingDTO rate(List<BigDecimal> values) {
        if (values.isEmpty())
            return new RatingDTO(null, null, 0, null);
        values.sort(Comparator.naturalOrder());
        int median = percentile(values, 50);
        WarframeArbitrationEfficiencyGrade grade =
            WarframeArbitrationEfficiencyGrade.fromSamples(values.size(), median);
        return new RatingDTO(median, grade == null ? null : percentile(values, 75), values.size(), grade);
    }

    /** 按 (n - 1) × 分位数做线性插值，最后一次性四舍五入。 */
    private static int percentile(List<BigDecimal> sorted, int percent) {
        int position = (sorted.size() - 1) * percent;
        int index = position / 100;
        BigDecimal lower = sorted.get(index);
        BigDecimal upper = sorted.get(Math.min(index + 1, sorted.size() - 1));
        BigDecimal fraction = BigDecimal.valueOf(position % 100, 2);
        return lower.add(upper.subtract(lower).multiply(fraction)).setScale(0, RoundingMode.HALF_UP).intValueExact();
    }
}
