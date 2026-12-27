package com.nnm.bot.warframe.runtime.config;

import com.nnm.bot.warframe.runtime.config.worldstate.WarframeRotationWikiProperties;
import com.nnm.bot.common.http.NnmRestClientFactory;
import com.nnm.bot.warframe.runtime.client.arbitration.WarframeArbitrationHttpExchange;
import com.nnm.bot.warframe.runtime.client.arbitration.WarframeArbitrationRatingHttpExchange;
import com.nnm.bot.warframe.runtime.client.kuva.WarframeKuvaMissionHttpExchange;
import com.nnm.bot.warframe.runtime.client.market.exchange.WarframeMarketV1HttpExchange;
import com.nnm.bot.warframe.runtime.client.market.exchange.WarframeMarketV2HttpExchange;
import com.nnm.bot.warframe.runtime.client.riven.WarframeRivenDpsHttpExchange;
import com.nnm.bot.warframe.runtime.client.riven.WarframeRivenLensHttpExchange;
import com.nnm.bot.warframe.runtime.client.steelincursion.WarframeSteelIncursionHttpExchange;
import com.nnm.bot.warframe.runtime.client.twitch.WarframeTwitchDropsHttpExchange;
import com.nnm.bot.warframe.runtime.client.worldstate.exchange.WarframeBountyCycleHttpExchange;
import com.nnm.bot.warframe.runtime.client.worldstate.exchange.WarframeFornaxWikiHttpExchange;
import com.nnm.bot.warframe.runtime.client.worldstate.exchange.WarframeInvasionHttpExchange;
import com.nnm.bot.warframe.runtime.client.worldstate.exchange.WarframeSteamItemStoreHttpExchange;
import com.nnm.bot.warframe.runtime.client.worldstate.exchange.WarframeWorldStateHttpExchange;
import com.nnm.bot.warframe.runtime.config.arbitration.WarframeArbitrationRatingProperties;
import com.nnm.bot.warframe.runtime.config.arbitration.WarframeArbitrationSourceProperties;
import com.nnm.bot.warframe.runtime.config.kuva.WarframeKuvaMissionProperties;
import com.nnm.bot.warframe.runtime.config.market.WarframeMarketApiProperties;
import com.nnm.bot.warframe.runtime.config.riven.WarframeRivenDpsProperties;
import com.nnm.bot.warframe.runtime.config.riven.WarframeRivenLensProperties;
import com.nnm.bot.warframe.runtime.config.steelincursion.WarframeSteelIncursionProperties;
import com.nnm.bot.warframe.runtime.config.twitch.WarframeTwitchDropsProperties;
import com.nnm.bot.warframe.runtime.config.worldstate.WarframeBountyCycleProperties;
import com.nnm.bot.warframe.runtime.config.worldstate.WarframeInvasionProperties;
import com.nnm.bot.warframe.runtime.config.worldstate.WarframeOfficialApiProperties;
import java.net.URI;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class WarframeClientConfiguration {
    /** 独立 Wiki 数据仓库与刷新周期。 */
    @Bean
    public WarframeRotationWikiProperties warframeRotationWikiProperties() {
        return new WarframeRotationWikiProperties();
    }

    /** @return 带读取超时和大小上限的 Twitch 活动目录代理。 */
    @Bean
    public WarframeTwitchDropsHttpExchange warframeTwitchDropsHttpExchange(NnmRestClientFactory nnmRestClientFactory,
        WarframeTwitchDropsProperties warframeTwitchDropsProperties) {
        return nnmRestClientFactory.createClientWithResponseLimitAndTimeout(warframeTwitchDropsProperties.getBaseUrl(),
            WarframeTwitchDropsHttpExchange.class, warframeTwitchDropsProperties.getMaxResponseBytes(),
            warframeTwitchDropsProperties.getReadTimeout());
    }

    /**
     * @param nnmRestClientFactory 共享 HTTP 代理工厂
     * @param warframeRivenDpsProperties 榜单来源及响应容量
     * @return 有界 WFSim 协议代理
     */
    @Bean
    public WarframeRivenDpsHttpExchange warframeRivenDpsHttpExchange(NnmRestClientFactory nnmRestClientFactory,
        WarframeRivenDpsProperties warframeRivenDpsProperties) {
        return nnmRestClientFactory.createClientWithResponseLimitAndTimeout(warframeRivenDpsProperties.getBaseUrl(),
            WarframeRivenDpsHttpExchange.class, warframeRivenDpsProperties.getMaxResponseBytes(),
            warframeRivenDpsProperties.getReadTimeout());
    }

    /**
     * @param nnmRestClientFactory 共享 HTTP 代理工厂
     * @param warframeRivenLensProperties 推荐接口的来源和请求预算
     * @return 有界 RivenLens 协议代理
     */
    @Bean
    public WarframeRivenLensHttpExchange warframeRivenLensHttpExchange(NnmRestClientFactory nnmRestClientFactory,
        WarframeRivenLensProperties warframeRivenLensProperties) {
        return nnmRestClientFactory.createClientWithResponseLimitAndTimeout(warframeRivenLensProperties.getBaseUrl(),
            WarframeRivenLensHttpExchange.class, warframeRivenLensProperties.getMaxResponseBytes(),
            warframeRivenLensProperties.getReadTimeout());
    }

    /**
     * 创建带 2 MiB 单页上限的 Steam 商店 HTTP 代理。
     *
     * @param nnmRestClientFactory 应用声明式 HTTP 工厂
     * @return 可读取 Steam 国区 TennoGen 目录的代理
     */
    @Bean
    public WarframeSteamItemStoreHttpExchange
        warframeSteamItemStoreHttpExchange(NnmRestClientFactory nnmRestClientFactory) {
        return nnmRestClientFactory.createClientWithResponseLimit(
            URI.create(WarframeSteamItemStoreHttpExchange.BASE_URL), WarframeSteamItemStoreHttpExchange.class,
            2 * 1024 * 1024L);
    }

    /**
     * 注册统一使用 UTC 的业务时钟，供运行时刷新与过期判断使用。
     *
     * @return 时钟对象。
     */
    @Bean
    public Clock warframeClock() {
        return Clock.systemUTC();
    }

    /**
     * 取得游戏资料市场HTTP声明式接口。
     *
     * @param nnmRestClientFactory 客户端工厂。
     * @param warframeMarketApiProperties 当前业务配置。
     * @return 游戏资料市场HTTP声明式接口对象。
     */
    @Bean
    public WarframeMarketV1HttpExchange warframeMarketV1HttpExchange(NnmRestClientFactory nnmRestClientFactory,
        WarframeMarketApiProperties warframeMarketApiProperties) {
        return nnmRestClientFactory.createClientWithReadTimeout(warframeMarketApiProperties.getV1BaseUrl(),
            WarframeMarketV1HttpExchange.class, warframeMarketApiProperties.getReadTimeout());
    }

    /**
     * 取得游戏资料市场HTTP声明式接口。
     *
     * @param nnmRestClientFactory 客户端工厂。
     * @param warframeMarketApiProperties 当前业务配置。
     * @return 游戏资料市场HTTP声明式接口对象。
     */
    @Bean
    public WarframeMarketV2HttpExchange warframeMarketV2HttpExchange(NnmRestClientFactory nnmRestClientFactory,
        WarframeMarketApiProperties warframeMarketApiProperties) {
        return nnmRestClientFactory.createClientWithReadTimeout(warframeMarketApiProperties.getV2BaseUrl(),
            WarframeMarketV2HttpExchange.class, warframeMarketApiProperties.getReadTimeout());
    }

    /**
     * 取得游戏资料世界状态HTTP声明式接口。
     *
     * @param nnmRestClientFactory 客户端工厂。
     * @param warframeOfficialApiProperties 当前业务配置。
     * @return 游戏资料世界状态HTTP声明式接口对象。
     */
    @Bean
    public WarframeWorldStateHttpExchange warframeWorldStateHttpExchange(NnmRestClientFactory nnmRestClientFactory,
        WarframeOfficialApiProperties warframeOfficialApiProperties) {
        return nnmRestClientFactory.createClient(warframeOfficialApiProperties.getWorldStateUrl(),
            WarframeWorldStateHttpExchange.class);
    }

    /**
     * 创建使用来源响应上限的赤毒任务 HTTP 接口。
     *
     * @param nnmRestClientFactory HTTP 声明式接口工厂。
     * @param warframeKuvaMissionProperties 赤毒任务来源配置。
     * @return 赤毒任务 HTTP 接口。
     */
    @Bean
    public WarframeKuvaMissionHttpExchange warframeKuvaMissionHttpExchange(NnmRestClientFactory nnmRestClientFactory,
        WarframeKuvaMissionProperties warframeKuvaMissionProperties) {
        return nnmRestClientFactory.createClientWithResponseLimit(warframeKuvaMissionProperties.requestUrl(),
            WarframeKuvaMissionHttpExchange.class, warframeKuvaMissionProperties.getMaxBytes());
    }

    /**
     * 创建使用来源响应上限的仲裁排期 HTTP 接口。
     *
     * @param nnmRestClientFactory HTTP 声明式接口工厂。
     * @param warframeArbitrationSourceProperties 仲裁来源配置。
     * @return 仲裁排期 HTTP 接口。
     */
    @Bean
    public WarframeArbitrationHttpExchange warframeArbitrationHttpExchange(NnmRestClientFactory nnmRestClientFactory,
        WarframeArbitrationSourceProperties warframeArbitrationSourceProperties) {
        return nnmRestClientFactory.createClientWithResponseLimit(warframeArbitrationSourceProperties.requestUrl(),
            WarframeArbitrationHttpExchange.class, warframeArbitrationSourceProperties.getMaxResponseBytes());
    }

    /** @return 有独立读取超时和单页大小限制的仲裁战绩客户端。 */
    @Bean
    public WarframeArbitrationRatingHttpExchange warframeArbitrationRatingHttpExchange(
        NnmRestClientFactory nnmRestClientFactory,
        WarframeArbitrationRatingProperties warframeArbitrationRatingProperties) {
        return nnmRestClientFactory.createClientWithResponseLimitAndTimeout(
            warframeArbitrationRatingProperties.getBaseUrl(), WarframeArbitrationRatingHttpExchange.class,
            warframeArbitrationRatingProperties.getMaxResponseBytes(),
            warframeArbitrationRatingProperties.getReadTimeout());
    }

    /**
     * 创建使用来源响应上限的钢铁侵袭 HTTP 接口。
     *
     * @param nnmRestClientFactory HTTP 声明式接口工厂。
     * @param warframeSteelIncursionProperties 钢铁侵袭来源配置。
     * @return 钢铁侵袭 HTTP 接口。
     */
    @Bean
    public WarframeSteelIncursionHttpExchange warframeSteelIncursionHttpExchange(
        NnmRestClientFactory nnmRestClientFactory, WarframeSteelIncursionProperties warframeSteelIncursionProperties) {
        return nnmRestClientFactory.createClientWithResponseLimit(warframeSteelIncursionProperties.requestUrl(),
            WarframeSteelIncursionHttpExchange.class, warframeSteelIncursionProperties.getMaxResponseBytes());
    }

    /**
     * 创建赏金轮换补充数据 HTTP 接口。
     *
     * @param nnmRestClientFactory HTTP 声明式接口工厂。
     * @param warframeBountyCycleProperties 赏金轮换来源配置。
     * @return 赏金轮换 HTTP 接口。
     */
    @Bean
    public WarframeBountyCycleHttpExchange warframeBountyCycleHttpExchange(NnmRestClientFactory nnmRestClientFactory,
        WarframeBountyCycleProperties warframeBountyCycleProperties) {
        return nnmRestClientFactory.createClientWithResponseLimitAndTimeout(warframeBountyCycleProperties.getUrl(),
            WarframeBountyCycleHttpExchange.class, warframeBountyCycleProperties.getMaxBytes(),
            warframeBountyCycleProperties.getReadTimeout());
    }

    /** 为熔城可选补充源设置独立的读取预算，与官方轮询共享传输配置。 */
    @Bean
    public WarframeFornaxWikiHttpExchange warframeFornaxWikiHttpExchange(NnmRestClientFactory nnmRestClientFactory,
        WarframeBountyCycleProperties warframeBountyCycleProperties) {
        return nnmRestClientFactory.createClientWithResponseLimitAndTimeout(
            warframeBountyCycleProperties.getFornaxWikiUrl(), WarframeFornaxWikiHttpExchange.class,
            warframeBountyCycleProperties.getMaxBytes(), warframeBountyCycleProperties.getFornaxWikiTimeout());
    }

    /**
     * 创建入侵任务类型补充数据 HTTP 接口。
     *
     * @param nnmRestClientFactory HTTP 声明式接口工厂。
     * @param warframeInvasionProperties 入侵任务来源配置。
     * @return 入侵任务 HTTP 接口。
     */
    @Bean
    public WarframeInvasionHttpExchange warframeInvasionHttpExchange(NnmRestClientFactory nnmRestClientFactory,
        WarframeInvasionProperties warframeInvasionProperties) {
        return nnmRestClientFactory.createClientWithResponseLimitAndTimeout(warframeInvasionProperties.getUrl(),
            WarframeInvasionHttpExchange.class, warframeInvasionProperties.getMaxBytes(),
            warframeInvasionProperties.getReadTimeout());
    }
}
