package com.nnm.bot.warframe.runtime.constant;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;

import static com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.MARKET_HISTORY_ZONE;

/** 紫卡日快照的后台刷新和保留约定。 */
public final class WarframeRivenRefreshConstants {
    private static final int REFRESH_HOUR = 4;
    private static final int REFRESH_MINUTE = 0;
    public static final String TASK_ID = "warframe-riven-daily";
    public static final int PRICE_HISTORY_DAYS = 7;
    /** 市场族自动榜使用代表武器名区分缓存，独立于核验榜、低价采样和 WFSim。 */
    public static final String MARKET_GUIDANCE_PREFIX = "market-guidance-v2:";
    /** 仅当 WM 排名口径变化、需要用完整挂牌重新计分时递增。与自然日、软件发布版本无关。 */
    public static final int MARKET_RANKING_REVISION = 1;
    public static final String DAILY_CRON = "0 " + REFRESH_MINUTE + " " + REFRESH_HOUR + " * * *";
    public static final LocalTime REFRESH_START = LocalTime.of(REFRESH_HOUR, REFRESH_MINUTE);
    private static final String PRICE = "recent-low-price:";

    /**
     * @param instant 采集或读取时刻
     * @return 当前刷新轮次的北京时间日期，凌晨四点前仍使用前一轮
     */
    public static LocalDate refreshDate(Instant instant) {
        ZonedDateTime local = instant.atZone(MARKET_HISTORY_ZONE);
        return local.toLocalTime().isBefore(REFRESH_START) ? local.toLocalDate().minusDays(1) : local.toLocalDate();
    }

    /**
     * @param platform 市场平台编码
     * @param slug 市场武器族
     * @return 低价走势的日样本键
     */
    public static String priceKey(String platform, String slug) {
        return PRICE + platform + ":" + slug;
    }

    /**
     * @param name 已发布结果的业务键
     * @return 是否为保留逐日样本的价格序列
     */
    public static boolean isPriceKey(String name) {
        return name.startsWith(PRICE);
    }

    /** 此类型通过静态成员使用，无需创建实例。 */
    private WarframeRivenRefreshConstants() {}

    /** 日内输入按轮次到期，已发布快照跨轮次读取，由各类资料分别管理保留期。 */
    public enum Storage {
        ROUND, LATEST
    }

    /** 各数据来源独立申请请求额度，本地计算只受调度执行器约束。 */
    public enum Source {
        MARKET, WFSIM, RIVEN_LENS, LOCAL
    }
}
