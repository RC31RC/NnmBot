package com.nnm.bot.warframe.config;

import com.nnm.bot.warframe.runtime.config.arbitration.WarframeArbitrationProperties;
import com.nnm.bot.warframe.runtime.config.arbitration.WarframeArbitrationRatingProperties;
import com.nnm.bot.warframe.runtime.config.arbitration.WarframeArbitrationSourceProperties;
import com.nnm.bot.warframe.persistent.curated.config.reference.WarframeCommunityProperties;
import com.nnm.bot.warframe.runtime.config.cache.WarframeCacheProperties;
import com.nnm.bot.warframe.persistent.curated.config.forum.ForumProperties;
import com.nnm.bot.warframe.persistent.curated.config.forum.ForumStorageProperties;
import com.nnm.bot.warframe.persistent.official.config.image.WarframeImageDataProperties;
import com.nnm.bot.warframe.runtime.config.market.WarframeMarketApiProperties;
import com.nnm.bot.warframe.runtime.config.worldstate.WarframeOfficialApiProperties;
import com.nnm.bot.warframe.persistent.official.config.WarframeOfficialImportProperties;
import com.nnm.bot.warframe.runtime.config.riven.WarframeRivenWeeklyProperties;
import com.nnm.bot.warframe.runtime.config.riven.WarframeRivenDpsProperties;
import com.nnm.bot.warframe.runtime.config.riven.WarframeRivenMarketProperties;
import com.nnm.bot.warframe.runtime.config.riven.WarframeRivenLensProperties;
import com.nnm.bot.warframe.runtime.config.twitch.WarframeTwitchDropsProperties;
import com.nnm.bot.warframe.runtime.config.worldstate.WarframeBountyCycleProperties;
import com.nnm.bot.warframe.runtime.config.worldstate.WarframeInvasionProperties;
import com.nnm.bot.warframe.runtime.config.kuva.WarframeKuvaMissionProperties;
import com.nnm.bot.warframe.runtime.config.steelincursion.WarframeSteelIncursionProperties;
import com.nnm.bot.warframe.runtime.config.worldstate.WarframeCycleProperties;
import com.nnm.bot.warframe.runtime.config.worldstate.WarframeSteamItemStoreProperties;
import com.nnm.bot.warframe.persistent.curated.config.watch.WarframeSubscriptionProperties;
import com.nnm.bot.warframe.persistent.official.config.worldstate.WarframeWorldStateDataProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 各业务根配置独立绑定前缀，嵌套容量和生命周期仍由所属业务统一管理。 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties
public class WarframePropertiesConfiguration {
    /**
     * 注册社区配置，前缀由属性类声明。
     *
     * @return 游戏资料社区配置对象。
     */
    @Bean
    public WarframeCommunityProperties warframeCommunityProperties() {
        return new WarframeCommunityProperties();
    }

    /**
     * 注册论坛配置，前缀由属性类声明。
     *
     * @return 论坛配置对象。
     */
    @Bean
    public ForumProperties warframeForumProperties() {
        return new ForumProperties();
    }

    /**
     * 注册论坛文件存储子配置，与论坛根配置共享同一绑定结果。
     *
     * @param forumProperties 当前业务配置。
     * @return 论坛存储配置对象。
     */
    @Bean
    public ForumStorageProperties warframeForumStorageProperties(ForumProperties forumProperties) {
        return forumProperties.getStorage();
    }

    /**
     * 注册官方实时接口配置，前缀由属性类声明。
     *
     * @return 官方接口配置对象。
     */
    @Bean
    public WarframeOfficialApiProperties warframeOfficialApiProperties() {
        return new WarframeOfficialApiProperties();
    }

    /**
     * 注册官方数据集配置，前缀由属性类声明。
     *
     * @return 官方数据集配置对象。
     */
    @Bean
    public WarframeOfficialImportProperties warframeOfficialImportProperties() {
        return new WarframeOfficialImportProperties();
    }

    /**
     * 注册市场接口配置，前缀由属性类声明。
     *
     * @return 市场接口配置对象。
     */
    @Bean
    public WarframeMarketApiProperties warframeMarketApiProperties() {
        return new WarframeMarketApiProperties();
    }

    /** @return Twitch 掉宝公开目录连接及刷新预算。 */
    @Bean
    public WarframeTwitchDropsProperties warframeTwitchDropsProperties() {
        return new WarframeTwitchDropsProperties();
    }

    /**
     * 注册赏金轮换配置，前缀由属性类声明。
     *
     * @return 赏金轮换配置对象。
     */
    @Bean
    public WarframeBountyCycleProperties warframeBountyCycleProperties() {
        return new WarframeBountyCycleProperties();
    }

    /** @return 入侵双方任务类型的可选补充源配置。 */
    @Bean
    public WarframeInvasionProperties warframeInvasionProperties() {
        return new WarframeInvasionProperties();
    }

    /** @return 与官方快照独立的结构化赤毒任务流配置。 */
    @Bean
    public WarframeKuvaMissionProperties warframeKuvaMissionProperties() {
        return new WarframeKuvaMissionProperties();
    }

    /** @return browse.wf 钢铁侵袭来源及刷新周期配置。 */
    @Bean
    public WarframeSteelIncursionProperties warframeSteelIncursionProperties() {
        return new WarframeSteelIncursionProperties();
    }

    /**
     * 注册紫卡每周数据配置，前缀由属性类声明。
     *
     * @return 紫卡每周数据配置对象。
     */
    @Bean
    public WarframeRivenWeeklyProperties warframeRivenWeeklyProperties() {
        return new WarframeRivenWeeklyProperties();
    }

    /** @return WFSim 参考榜单的来源配置。 */
    @Bean
    public WarframeRivenDpsProperties warframeRivenDpsProperties() {
        return new WarframeRivenDpsProperties();
    }

    /** @return 紫卡热门挂牌的采样预算及有效期。 */
    @Bean
    public WarframeRivenMarketProperties warframeRivenMarketProperties() {
        return new WarframeRivenMarketProperties();
    }

    /** @return RivenLens 推荐查询来源配置。 */
    @Bean
    public WarframeRivenLensProperties warframeRivenLensProperties() {
        return new WarframeRivenLensProperties();
    }

    /**
     * 注册图片数据配置，前缀由属性类声明。
     *
     * @return 图片数据配置对象。
     */
    @Bean
    public WarframeImageDataProperties warframeImageDataProperties() {
        return new WarframeImageDataProperties();
    }

    /**
     * 注册订阅查询配置，前缀由属性类声明。
     *
     * @return 订阅查询配置对象。
     */
    @Bean
    public WarframeSubscriptionProperties warframeSubscriptionProperties() {
        return new WarframeSubscriptionProperties();
    }

    /**
     * 注册世界状态代码簿配置，前缀由属性类声明。
     *
     * @return 世界状态代码簿配置对象。
     */
    @Bean
    public WarframeWorldStateDataProperties warframeWorldStateDataProperties() {
        return new WarframeWorldStateDataProperties();
    }

    /** @return Steam 国区报价采集配置。 */
    @Bean
    public WarframeSteamItemStoreProperties warframeSteamItemStoreProperties() {
        return new WarframeSteamItemStoreProperties();
    }

    /**
     * 注册周期计算配置，前缀由属性类声明。
     *
     * @return 周期计算配置对象。
     */
    @Bean
    public WarframeCycleProperties warframeCycleProperties() {
        return new WarframeCycleProperties();
    }

    /**
     * 注册仲裁查询配置，前缀由属性类声明。
     *
     * @return 仲裁查询配置对象。
     */
    @Bean
    public WarframeArbitrationProperties warframeArbitrationProperties() {
        return new WarframeArbitrationProperties();
    }

    /**
     * 注册仲裁来源拉取配置，前缀由属性类声明。
     *
     * @return 仲裁来源拉取配置对象。
     */
    @Bean
    public WarframeArbitrationSourceProperties warframeArbitrationSourceProperties() {
        return new WarframeArbitrationSourceProperties();
    }

    /** @return 独立于仲裁排期的排行榜采集配置。 */
    @Bean
    public WarframeArbitrationRatingProperties warframeArbitrationRatingProperties() {
        return new WarframeArbitrationRatingProperties();
    }

    /**
     * 注册缓存容量和生命周期配置，前缀由属性类声明。
     *
     * @return 缓存配置对象。
     */
    @Bean
    public WarframeCacheProperties warframeCacheProperties() {
        return new WarframeCacheProperties();
    }
}
