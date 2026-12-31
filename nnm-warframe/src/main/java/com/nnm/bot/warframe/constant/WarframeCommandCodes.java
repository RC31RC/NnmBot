package com.nnm.bot.warframe.constant;

import com.nnm.bot.core.plugin.api.CommandSpecification;
import com.nnm.bot.core.plugin.constant.CommandTemplateScene;
import com.nnm.bot.core.plugin.constant.CommandTemplateScene.Common;
import lombok.Getter;
import lombok.experimental.Accessors;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 本模块命令的统一定义：稳定编码、中文名称与排序。
 *
 * <p>
 * 注解必须使用编译期字符串常量，因此保留本类编码字段；对应元数据在同文件的 {@link Definition} 中维护。 Provider 仅负责将此目录注册给 Core，不再维护第二份名称映射。
 * </p>
 */
public final class WarframeCommandCodes {
    public static final String GAME_CODE = "warframe";

    public static final String ALERTS = "alerts";
    public static final String ARBITRATION = "arbitration";
    public static final String EFFICIENT_ARBITRATION = "efficient-arbitration";
    public static final String ARCHON_HUNTS = "archon-hunts";
    public static final String DEEP_ARCHIMEDEAS = "deep-archimedeas";
    public static final String HEX_ARCHIMEDEAS = "hex-archimedeas";
    public static final String DESCENTS = "descents";
    public static final String CALENDAR_1999 = "calendar-1999";
    public static final String NEWS = "news";
    /** Twitch 公开观看与订阅掉宝目录。 */
    public static final String TWITCH_DROPS = "twitch-drops";
    public static final String FLASH_SALES = "flash-sales";
    public static final String SYNDICATE_MISSIONS = "syndicate-missions";
    public static final String CONSTRUCTION_PROGRESS = "construction-progress";
    public static final String SENTIENT_OUTPOSTS = "sentient-outposts";
    public static final String CLAN_INITIATIVE = "clan-initiative";
    public static final String CIRCUIT = "circuit";
    public static final String NATAHGASA = "natahgasa";
    public static final String ACRITHIS = "acrithis";
    public static final String WEEKLY_REWARDS = "weekly-rewards";
    public static final String VAULT_TRADER = "vault-trader";
    public static final String CAVIA = "cavia";
    public static final String CYCLES = "cycles";
    public static final String DAILY_DEALS = "daily-deals";
    public static final String ENTRATI = "entrati";
    public static final String EVENTS = "events";
    public static final String FISSURES = "fissures";
    public static final String FORUM_LOADOUT = "forum-loadout";
    public static final String GOLD_TRASH = "gold-trash";
    public static final String GLOBAL_UPGRADES = "global-upgrades";
    public static final String INVASIONS = "invasions";
    public static final String MARKET = "market";
    public static final String MARKET_TREND = "market-trend";
    /** 普通物品的批量成交查价命令。 */
    public static final String MARKET_BATCH_PRICE = "market-batch-price";
    public static final String MARKET_RIVEN = "market-riven";
    public static final String MARKET_LICH = "market-lich";
    public static final String NIGHTWAVE = "nightwave";
    public static final String OSTRONS = "ostrons";
    public static final String RELICS = "relics";
    public static final String RIVEN_ANALYSE = "riven-analyse";
    public static final String RIVEN_MARKET_UPLOAD = "riven-market-upload";
    public static final String RIVEN_SPLICE = "riven-splice";
    public static final String RIVEN_PRICE_TREND = "riven-price-trend";
    public static final String RANKING = "warframe-ranking";
    public static final String SILVER_TRASH = "silver-trash";
    public static final String SOLARIS = "solaris";
    public static final String SORTIES = "sorties";
    public static final String STEEL_FISSURES = "steel-fissures";
    public static final String STEEL_PATH = "steel-path";
    public static final String SUBSCRIBE = "subscribe";
    public static final String WATCH_LIST = "watch-list";
    public static final String TRANSLATION = "translation";
    public static final String UNSUBSCRIBE = "unsubscribe";
    public static final String VOID_STORMS = "void-storms";
    public static final String VOID_TRADER = "void-trader";
    public static final String HOLDFASTS = "holdfasts";
    public static final String HEX_BOUNTIES = "hex-bounties";
    public static final String TAU_BOUNTIES = "tau-bounties";
    public static final String CATALOG = "catalog";
    public static final String WIKI = "wiki";

    public static final String IN_GAME_MARKET = "in-game-market";
    public static final String TEMPORARY_ACTIVITIES = "temporary-activities";
    public static final String KUVA_MISSIONS = "kuva-missions";
    public static final String STEEL_INCURSIONS = "steel-incursions";
    public static final String WEAPON_VENDORS = "weapon-vendors";
    public static final String PROPOSE_DESCENDIA = "propose-descendia-reward";
    public static final String PROPOSE_ACRITHIS = "propose-acrithis";
    public static final String PROPOSE_NATAHGASA = "propose-natahgasa";
    public static final String PROPOSE_WEAPON = "propose-weapon-bonus";

    /** 强类型命令定义，统一维护编码、中文名称与排序。 */
    @Getter
    @Accessors(fluent = true)
    public enum Definition implements CommandSpecification {
        MARKET(WarframeCommandCodes.MARKET, "市场", 20), MARKET_TREND(WarframeCommandCodes.MARKET_TREND, "商品走势", 21),
        MARKET_BATCH_PRICE(WarframeCommandCodes.MARKET_BATCH_PRICE, "查价", 20),
        CATALOG(WarframeCommandCodes.CATALOG, "资料", 22), WIKI(WarframeCommandCodes.WIKI, "Wiki", 20),
        FORUM_LOADOUT(WarframeCommandCodes.FORUM_LOADOUT, "wf配装", 21),
        ARBITRATION(WarframeCommandCodes.ARBITRATION, "仲裁", 30), ALERTS(WarframeCommandCodes.ALERTS, "警报", 40),
        SORTIES(WarframeCommandCodes.SORTIES, "突击", 41), ARCHON_HUNTS(WarframeCommandCodes.ARCHON_HUNTS, "执刑官猎杀", 42),
        VOID_TRADER(WarframeCommandCodes.VOID_TRADER, "奸商", 43),
        DAILY_DEALS(WarframeCommandCodes.DAILY_DEALS, "每日特惠", 46),
        EFFICIENT_ARBITRATION(WarframeCommandCodes.EFFICIENT_ARBITRATION, "高效仲裁", 47),
        INVASIONS(WarframeCommandCodes.INVASIONS, "入侵", 47), FISSURES(WarframeCommandCodes.FISSURES, "裂隙", 48),
        VOID_STORMS(WarframeCommandCodes.VOID_STORMS, "九重天裂隙", 49),
        STEEL_FISSURES(WarframeCommandCodes.STEEL_FISSURES, "钢铁裂隙", 50),
        STEEL_PATH(WarframeCommandCodes.STEEL_PATH, "钢铁奖励", 51), CYCLES(WarframeCommandCodes.CYCLES, "平原", 52),
        OSTRONS(WarframeCommandCodes.OSTRONS, "希图斯", 53), ENTRATI(WarframeCommandCodes.ENTRATI, "英择谛", 54),
        SOLARIS(WarframeCommandCodes.SOLARIS, "索拉里斯", 55), NIGHTWAVE(WarframeCommandCodes.NIGHTWAVE, "电波", 57),
        DEEP_ARCHIMEDEAS(WarframeCommandCodes.DEEP_ARCHIMEDEAS, "深层科研", 59),
        HEX_ARCHIMEDEAS(WarframeCommandCodes.HEX_ARCHIMEDEAS, "时光科研", 60),
        CAVIA(WarframeCommandCodes.CAVIA, "科维兽赏金", 61), DESCENTS(WarframeCommandCodes.DESCENTS, "沉沦之地", 61),
        HOLDFASTS(WarframeCommandCodes.HOLDFASTS, "扎里曼赏金", 62),
        HEX_BOUNTIES(WarframeCommandCodes.HEX_BOUNTIES, "1999赏金", 63),
        TAU_BOUNTIES(WarframeCommandCodes.TAU_BOUNTIES, "Tau 赏金", 63),
        RIVEN_PRICE_TREND(WarframeCommandCodes.RIVEN_PRICE_TREND, "紫卡价格走势", 63),
        RANKING(WarframeCommandCodes.RANKING, "排行", 64), TRANSLATION(WarframeCommandCodes.TRANSLATION, "翻译", 63),
        EVENTS(WarframeCommandCodes.EVENTS, "活动", 64), MARKET_RIVEN(WarframeCommandCodes.MARKET_RIVEN, "紫卡市场", 64),
        MARKET_LICH(WarframeCommandCodes.MARKET_LICH, "玄骸拍卖", 65),
        GLOBAL_UPGRADES(WarframeCommandCodes.GLOBAL_UPGRADES, "全局增益", 65), NEWS(WarframeCommandCodes.NEWS, "新闻", 65),
        TWITCH_DROPS(WarframeCommandCodes.TWITCH_DROPS, "Twitch 掉宝", 66),
        FLASH_SALES(WarframeCommandCodes.FLASH_SALES, "促销", 66),
        SYNDICATE_MISSIONS(WarframeCommandCodes.SYNDICATE_MISSIONS, "集团任务", 68),
        GOLD_TRASH(WarframeCommandCodes.GOLD_TRASH, "金垃圾", 69),
        SILVER_TRASH(WarframeCommandCodes.SILVER_TRASH, "银垃圾", 70), RELICS(WarframeCommandCodes.RELICS, "遗物", 71),
        RIVEN_ANALYSE(WarframeCommandCodes.RIVEN_ANALYSE, "紫卡分析", 73),
        RIVEN_MARKET_UPLOAD(WarframeCommandCodes.RIVEN_MARKET_UPLOAD, "紫卡热门词条上传", 74),
        RIVEN_SPLICE(WarframeCommandCodes.RIVEN_SPLICE, "紫卡融合", 73),
        CALENDAR_1999(WarframeCommandCodes.CALENDAR_1999, "1999日历", 74),
        SUBSCRIBE(WarframeCommandCodes.SUBSCRIBE, "订阅", 75), UNSUBSCRIBE(WarframeCommandCodes.UNSUBSCRIBE, "取消订阅", 76),
        WATCH_LIST(WarframeCommandCodes.WATCH_LIST, "蹲任务", 77),
        CONSTRUCTION_PROGRESS(WarframeCommandCodes.CONSTRUCTION_PROGRESS, "舰队建造", 80),
        SENTIENT_OUTPOSTS(WarframeCommandCodes.SENTIENT_OUTPOSTS, "先遣舰", 82),
        CLAN_INITIATIVE(WarframeCommandCodes.CLAN_INITIATIVE, "氏族周任务", 83),
        CIRCUIT(WarframeCommandCodes.CIRCUIT, "回廊", 84), ACRITHIS(WarframeCommandCodes.ACRITHIS, "言录使", 86),
        NATAHGASA(WarframeCommandCodes.NATAHGASA, "娜塔喀萨", 88),
        WEEKLY_REWARDS(WarframeCommandCodes.WEEKLY_REWARDS, "Tenno大学习", 85),
        VAULT_TRADER(WarframeCommandCodes.VAULT_TRADER, "宝库商人", 87),
        IN_GAME_MARKET(WarframeCommandCodes.IN_GAME_MARKET, "商城分类", 66),
        TEMPORARY_ACTIVITIES(WarframeCommandCodes.TEMPORARY_ACTIVITIES, "社区活动与寻呼机", 66),
        KUVA_MISSIONS(WarframeCommandCodes.KUVA_MISSIONS, "赤毒任务", 67),
        STEEL_INCURSIONS(WarframeCommandCodes.STEEL_INCURSIONS, "钢铁侵袭", 67),
        WEAPON_VENDORS(WarframeCommandCodes.WEAPON_VENDORS, "玄骸武器", 68),
        PROPOSE_DESCENDIA(WarframeCommandCodes.PROPOSE_DESCENDIA, "补录沉沦之地", 91),
        PROPOSE_ACRITHIS(WarframeCommandCodes.PROPOSE_ACRITHIS, "补录言录使", 92),
        PROPOSE_NATAHGASA(WarframeCommandCodes.PROPOSE_NATAHGASA, "补录娜塔喀萨", 94),
        PROPOSE_WEAPON(WarframeCommandCodes.PROPOSE_WEAPON, "补录玄骸武器", 93);

        private final String code;
        private final String displayName;
        private final int order;

        /**
         * 定义命令的稳定编码、中文名称和排序。
         *
         * @param code 稳定命令编码
         * @param displayName 默认中文名称
         * @param order 展示及匹配优先级
         */
        Definition(String code, String displayName, int order) {
            this.code = code;
            this.displayName = displayName;
            this.order = order;
        }

        /** {@inheritDoc} 修改的是所有群共享的轮换，不能仅凭群管理员身份写入。 */
        @Override
        public String maintenancePermission() {
            return switch (this) {
                case PROPOSE_DESCENDIA, PROPOSE_ACRITHIS, PROPOSE_NATAHGASA, PROPOSE_WEAPON ->
                    WarframePermissions.WORLD_REFRESH;
                default -> "";
            };
        }

        /** 按玩家查找命令的目的划分帮助菜单。 */
        @Override
        public String helpSection() {
            return switch (this) {
                case RIVEN_MARKET_UPLOAD, MARKET, MARKET_TREND, MARKET_BATCH_PRICE, MARKET_RIVEN, MARKET_LICH,
                    RIVEN_PRICE_TREND, GOLD_TRASH, SILVER_TRASH, VOID_TRADER, VAULT_TRADER, ACRITHIS, NATAHGASA,
                    DAILY_DEALS, IN_GAME_MARKET, FLASH_SALES -> "市场交易";
                case OSTRONS, ENTRATI, SOLARIS, CAVIA, HOLDFASTS, HEX_BOUNTIES, TAU_BOUNTIES, SYNDICATE_MISSIONS ->
                    "赏金任务";
                case SORTIES, ARCHON_HUNTS, NIGHTWAVE, DEEP_ARCHIMEDEAS, HEX_ARCHIMEDEAS, DESCENTS, CALENDAR_1999,
                    CLAN_INITIATIVE, CIRCUIT, WEEKLY_REWARDS, STEEL_PATH, STEEL_INCURSIONS -> "日常与周常";
                case CATALOG, WIKI, FORUM_LOADOUT, RELICS, RIVEN_ANALYSE, RIVEN_SPLICE, RANKING, TRANSLATION,
                    WEAPON_VENDORS -> "装备与资料";
                case SUBSCRIBE, UNSUBSCRIBE, WATCH_LIST -> "订阅提醒";
                case PROPOSE_DESCENDIA, PROPOSE_ACRITHIS, PROPOSE_NATAHGASA, PROPOSE_WEAPON -> "轮换维护";
                default -> "世界状态";
            };
        }

        /** {@inheritDoc} 补录仅用图片展示用法，预览和确认回执使用可复制的文字。 */
        @Override
        public List<CommandTemplateScene> templateScenes() {
            return switch (this) {
                case CATALOG, MARKET, MARKET_TREND, FORUM_LOADOUT, RIVEN_PRICE_TREND, RIVEN_SPLICE, MARKET_RIVEN,
                    MARKET_LICH, MARKET_BATCH_PRICE, RANKING, RIVEN_ANALYSE, TRANSLATION ->
                    List.of(Common.USAGE, Common.PRIMARY);
                case SUBSCRIBE -> List.of(Common.USAGE, SubscriptionTemplateScene.NOTIFICATION);
                case RIVEN_MARKET_UPLOAD, WIKI, UNSUBSCRIBE, PROPOSE_DESCENDIA, PROPOSE_ACRITHIS, PROPOSE_NATAHGASA,
                    PROPOSE_WEAPON -> List.of(Common.USAGE);
                default -> CommandSpecification.super.templateScenes();
            };
        }
    }

    /** 启动时构建一次不可变索引，禁止重复编码，不在每次匹配时遍历枚举。 */
    public static final Map<String, Definition> DEFINITIONS =
        Arrays.stream(Definition.values()).collect(Collectors.toUnmodifiableMap(Definition::code, Function.identity()));

    public static final Set<String> ALL = DEFINITIONS.keySet();

    /** 禁止实例化，仅使用本类的稳定定义。 */
    private WarframeCommandCodes() {}
}
