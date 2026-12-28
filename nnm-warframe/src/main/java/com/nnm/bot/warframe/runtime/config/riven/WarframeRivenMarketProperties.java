package com.nnm.bot.warframe.runtime.config.riven;

import jakarta.annotation.PostConstruct;
import java.time.Duration;
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** 紫卡热门采样的价格、时效、共享缓存及外部请求预算。 */
@Getter
@Setter
@ConfigurationProperties("warframe.pull.riven-market")
public class WarframeRivenMarketProperties {
    private static final Duration MAX_LISTING_AGE = Duration.ofDays(90);

    /** 是否在每天北京时间凌晨四点刷新，默认开启。启动补齐独立执行。 */
    private boolean dailyRefreshEnabled = true;
    /** 所有 WM 家族直接采用单轮正面榜的业务日期（北京时间 04:00 起）。未设置或已过期时走跨日确认。 */
    private LocalDate positiveReorderOn;
    /** 高价词条榜默认只纳入最近 60 天创建的挂牌。 */
    private Duration listingAge = Duration.ofDays(60);
    /** 低价走势只采样最近 20 天创建的挂牌。 */
    private Duration lowPriceListingAge = Duration.ofDays(20);
    /** 从合并挂牌中选取候选的价格分位数，范围 0～100，默认 P50。 */
    private int pricePercentile = 50;
    /** 重排前五的价格分位数，范围 0～100，默认 P60；低于选词分位时共用选词样本。 */
    private int reorderPricePercentile = 60;
    /** 44bananas 售卖候选的最高加分，范围 0～0.10，按该词条的挂牌样本量折减。 */
    private double saleHintMaxWeight = .045;
    /** RivenLens 分档的最高加分，范围 0～0.10，按候选间的同配价差组数折减。 */
    private double lensMaxWeight = .08;
    /** RivenLens 各档融合候选入榜所需的最低同配溢价比例，默认 20%。 */
    private double fusionAdmissionPremiumRatio = .20;
    /** 负面榜额外考虑单一卡型支持度的比例，默认 0，仅使用跨卡型的折算支持率。 */
    private double negativeLayoutWeight;
    /** 负面榜同一组正词条下的对数价差系数，默认 0.10。 */
    private double negativePriceWeight = .10;
    /** RivenLens 理想负面的最高加分，默认 0.08；可接受负面使用一半上限。 */
    private double negativeLensMaxWeight = .08;
    /** WM 全集群每分钟最多发送六个后台请求。 */
    private int requestsPerMinute = 6;
    /** 单个上游缺项失败后的最短重试间隔，默认十分钟。 */
    private Duration refreshRetryDelay = Duration.ofMinutes(10);

    /** 启动时校验采样范围和请求上限。 */
    @PostConstruct
    public void validate() {
        if (pricePercentile < 0 || pricePercentile > 100 || reorderPricePercentile < 0 || reorderPricePercentile > 100
            || !validWeight(saleHintMaxWeight) || !validWeight(lensMaxWeight)
            || !validFraction(fusionAdmissionPremiumRatio) || !validFraction(negativeLayoutWeight)
            || !validFraction(negativePriceWeight) || !validFraction(negativeLensMaxWeight)
            || !validListingAge(listingAge) || !validListingAge(lowPriceListingAge) || requestsPerMinute < 1
            || requestsPerMinute > 8 || refreshRetryDelay == null
            || refreshRetryDelay.compareTo(Duration.ofMinutes(1)) < 0
            || refreshRetryDelay.compareTo(Duration.ofHours(1)) > 0)
            throw new IllegalArgumentException("Invalid warframe.pull.riven-market configuration");
    }

    /**
     * 判断挂单年龄是否满足约束。
     *
     * @param age 本次操作使用的年龄
     * @return 挂单年龄是否满足约束
     */
    private static boolean validListingAge(Duration age) {
        return age != null && age.compareTo(Duration.ofDays(1)) >= 0 && age.compareTo(MAX_LISTING_AGE) <= 0;
    }

    /**
     * 判断权重是否满足约束。
     *
     * @param weight 权重
     * @return 权重是否满足约束
     */
    private static boolean validWeight(double weight) {
        return weight >= 0 && weight <= .10;
    }

    /**
     * 判断{@code Fraction}是否满足约束。
     *
     * @param value 本次操作接收的值
     * @return {@code Fraction}是否满足约束
     */
    private static boolean validFraction(double value) {
        return value >= 0 && value <= 1;
    }
}
