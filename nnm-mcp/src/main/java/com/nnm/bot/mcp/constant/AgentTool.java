package com.nnm.bot.mcp.constant;

import com.nnm.bot.core.plugin.api.CommandTrigger;
import com.nnm.bot.core.plugin.registry.RuntimeCommand;
import com.nnm.bot.mcp.config.AgentProperties;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.constant.WarframeCommandInputConstants;
import com.nnm.bot.warframe.constant.WarframeWikiSection;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import java.util.Map;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 只允许已审核输入及输出的命令。仅开放特定的奖励维护操作，不开放任意命令或写库。 */
@Getter
@RequiredArgsConstructor
public enum AgentTool {
    MARKET(WarframeCommandCodes.MARKET, "单件物品当前挂单、最低卖价与最高收购价。直接传玩家原称或别名，无需预查。入手看 SELL，卖出看 BUY，成交参考用 market-trend。"),
    FISSURES(WarframeCommandCodes.FISSURES, "普通裂缝（开核桃）的节点、任务、遗物纪元和截止时间"),
    STEEL(WarframeCommandCodes.STEEL_FISSURES, "钢铁之路裂缝的节点、任务、遗物纪元和截止时间"),
    TAU(WarframeCommandCodes.TAU_BOUNTIES, "Tau 熔城赏金的路线、任务条件与奖励"),
    DESCENTS(WarframeCommandCodes.DESCENTS, "本周沉沦之地各层普通、钢铁挑战与已知奖励，未提供的奖励保持未知"),
    WEEKLY(WarframeCommandCodes.WEEKLY_REWARDS, "大学习，本周奖励总览"), ACRITHIS(WarframeCommandCodes.ACRITHIS, "本周言录使商品"),
    NATAHGASA(WarframeCommandCodes.NATAHGASA, "本周娜塔喀萨商品、份数及兑换材料"),
    WEAPONS(WarframeCommandCodes.WEAPON_VENDORS, "本轮终幕、信条玄骸武器的元素与加成"),
    CIRCUIT(WarframeCommandCodes.CIRCUIT, "本周回廊战甲和灵化武器"), ARCHON(WarframeCommandCodes.ARCHON_HUNTS, "本周执刑官猎杀"),
    SORTIES(WarframeCommandCodes.SORTIES, "今日突击任务"),
    ARBITRATION(WarframeCommandCodes.ARBITRATION,
        "仲裁排期与节点生息精华/小时。可按星球、任务、节点、日期和评级筛选。"
            + "essenceAmount 为中位数，upperQuartileAmount 为第 75 百分位，sampleCount 为样本场数。无参查看概览。"),
    INVASIONS(WarframeCommandCodes.INVASIONS, "当前入侵及奖励"), ALERTS(WarframeCommandCodes.ALERTS, "当前警报"),
    TRADER(WarframeCommandCodes.VOID_TRADER, "虚空商人（奸商）到访及商品"),
    CALENDAR_1999(WarframeCommandCodes.CALENDAR_1999, "1999日历及可选奖励"), CAVIA(WarframeCommandCodes.CAVIA, "科维兽赏金"),
    CLAN_INITIATIVE(WarframeCommandCodes.CLAN_INITIATIVE, "氏族周任务"),
    CONSTRUCTION_PROGRESS(WarframeCommandCodes.CONSTRUCTION_PROGRESS, "舰队建造进度"),
    CYCLES(WarframeCommandCodes.CYCLES, "各平原昼夜与天气周期"), DAILY_DEALS(WarframeCommandCodes.DAILY_DEALS, "每日特惠"),
    DEEP_ARCHIMEDEAS(WarframeCommandCodes.DEEP_ARCHIMEDEAS, "深层科研"),
    EFFICIENT_ARBITRATION(WarframeCommandCodes.EFFICIENT_ARBITRATION, "高效仲裁排期"),
    ENTRATI(WarframeCommandCodes.ENTRATI, "英择谛赏金"), EVENTS(WarframeCommandCodes.EVENTS, "当前活动"),
    FLASH_SALES(WarframeCommandCodes.FLASH_SALES, "限时促销"),
    GLOBAL_UPGRADES(WarframeCommandCodes.GLOBAL_UPGRADES, "全局增益"),
    HEX_ARCHIMEDEAS(WarframeCommandCodes.HEX_ARCHIMEDEAS, "时光科研"),
    HEX_BOUNTIES(WarframeCommandCodes.HEX_BOUNTIES, "1999六人组赏金"), HOLDFASTS(WarframeCommandCodes.HOLDFASTS, "扎里曼赏金"),
    IN_GAME_MARKET(WarframeCommandCodes.IN_GAME_MARKET, "游戏商城分类"),
    KUVA_MISSIONS(WarframeCommandCodes.KUVA_MISSIONS, "赤毒任务"), NEWS(WarframeCommandCodes.NEWS, "游戏新闻"),
    NIGHTWAVE(WarframeCommandCodes.NIGHTWAVE, "午夜电波"), OSTRONS(WarframeCommandCodes.OSTRONS, "希图斯地球赏金"),
    SENTIENT_OUTPOSTS(WarframeCommandCodes.SENTIENT_OUTPOSTS, "先遣舰"), SOLARIS(WarframeCommandCodes.SOLARIS, "索拉里斯金星赏金"),
    STEEL_INCURSIONS(WarframeCommandCodes.STEEL_INCURSIONS, "钢铁侵袭"),
    STEEL_PATH(WarframeCommandCodes.STEEL_PATH, "钢铁之路商店奖励"),
    SYNDICATE_MISSIONS(WarframeCommandCodes.SYNDICATE_MISSIONS, "集团任务"),
    TEMPORARY_ACTIVITIES(WarframeCommandCodes.TEMPORARY_ACTIVITIES, "社区活动与寻呼机"),
    TWITCH_DROPS(WarframeCommandCodes.TWITCH_DROPS, "Twitch掉宝"),
    VAULT_TRADER(WarframeCommandCodes.VAULT_TRADER, "宝库商人"),
    VOID_STORMS(WarframeCommandCodes.VOID_STORMS, "九重天虚空风暴裂缝的节点、任务、遗物纪元和截止时间"),
    FORUM_LOADOUT(WarframeCommandCodes.FORUM_LOADOUT, "配装搜索，关键词或分类:名称、标签:名称"),
    GOLD_TRASH(WarframeCommandCodes.GOLD_TRASH, "金垃圾杜卡德币排行，选填关键词和页码"),
    SILVER_TRASH(WarframeCommandCodes.SILVER_TRASH, "银垃圾杜卡德币排行，选填关键词和页码"),
    MARKET_BATCH_PRICE(WarframeCommandCodes.MARKET_BATCH_PRICE, "批量查询多件商品的成交参考价，实时买卖挂单请用 market"),
    MARKET_LICH(WarframeCommandCodes.MARKET_LICH, "玄骸拍卖，武器名和可选页码"),
    MARKET_RIVEN(WarframeCommandCodes.MARKET_RIVEN, "紫卡市场，武器名、词条和页码以空格分开，默认查在线或游戏中"),
    MARKET_TREND(WarframeCommandCodes.MARKET_TREND, "商品成交走势。返回近48小时和90天的成交量、均价与估算中位价，和 market 挂单对照判断是否划算。"),
    RELICS(WarframeCommandCodes.RELICS, "遗物查询，遗物或奖励名及可选页码"),
    RIVEN_ANALYSE(WarframeCommandCodes.RIVEN_ANALYSE, "紫卡分析，原样输入武器名和带正负号的卡面词条数值"),
    RIVEN_PRICE_TREND(WarframeCommandCodes.RIVEN_PRICE_TREND, "紫卡价格走势，输入武器名"),
    RIVEN_SPLICE(WarframeCommandCodes.RIVEN_SPLICE, "紫卡融合，武器名和可选卡型如3+1"),
    TRANSLATION(WarframeCommandCodes.TRANSLATION, "翻译中文名、英文名或语言键"),
    RANKING(WarframeCommandCodes.RANKING, "市场排行，输入分类及选填排序、周期、页码，如战甲"),
    WIKI(WarframeCommandCodes.WIKI, "用玩家原称查 Wiki 页名和链接，不含正文。仅 exact=true 且无歧义时可据此定位文章"),
    RESOLVE_ENTITY("resolve-entity", "用玩家原称精确查社区别名、已采纳的中英文名称与类别。未命中物品时查 Wiki 词条。多候选需澄清。"),
    SEARCH_ITEMS("search-items", "按中英文名称查物品候选及类别"), GET_WEAPON("get-weapon", "武器属性"),
    GET_WARFRAME("get-warframe", "战甲属性及技能"), GET_MOD("get-mod", "按原名查 MOD 双语名称和等级效果"),
    GET_ARCANE("get-arcane", "按玩家原名或部分名称查赋能的双语名称和等级效果，可用于核实译名"),
    GET_DROP_SOURCES("get-drop-sources", "按物品反查掉落来源、轮次和概率。来源说明可含敌人出没地点，未统计刷新数量。单杀概率见 perKillChancePercent"),
    GET_SOURCE_DROPS("get-source-drops", "按敌人或任务名查已采纳的掉落表。保留等级、轮次和概率，单杀看 perKillChancePercent，按 total 翻页核对"),
    GET_BLUEPRINT("get-blueprint", "蓝图配方及制作材料"), COMPARE_WEAPONS("compare-weapons", "比较两把武器的属性，需分别提供两个名称"),
    REFRESH_ACRITHIS("refresh-acrithis", "检查已发布的言录使快照"), REFRESH_WEAPONS("refresh-weapon-vendors", "检查已发布的玄骸武器快照"),
    PROPOSE_ACRITHIS(WarframeCommandCodes.PROPOSE_ACRITHIS, "申请补录本周完整言录使商品，需本人确认"),
    PROPOSE_WEAPON(WarframeCommandCodes.PROPOSE_WEAPON, "申请补录当期武器元素与加成，需本人确认"),
    REFRESH_DESCENDIA("refresh-descendia", "仅授权维护者检查本机已发布 Wiki 快照，不更改人工确认"),
    PROPOSE_DESCENDIA(WarframeCommandCodes.PROPOSE_DESCENDIA, "仅授权维护者按用户明确给出的楼层、难度和奖励名申请补录，须由本人确认"),
    LIST(WarframeCommandCodes.WATCH_LIST, "查询本人在本群的订阅"),
    SUBSCRIBE(WarframeCommandCodes.SUBSCRIBE, "申请新增本人订阅，须由用户确认。条件如 终幕 56、裂缝 钢铁虚空捕获"),
    CANCEL(WarframeCommandCodes.UNSUBSCRIBE, "申请取消本人订阅，须由用户确认。提供原主题和条件，如 终幕 56");

    private final String code;
    private final String description;
    public static final List<String> PLATFORMS = List.of("pc", "ps4", "xbox", "switch", "mobile");

    // 输入契约随代码发布，按工具构建一次。权限、价格、别名随命令快照变化，不能缓存到这里。
    private static final Map<AgentTool, Map<String, Object>> INPUT_SCHEMAS =
        Arrays.stream(values()).collect(Collectors.toUnmodifiableMap(tool -> tool, AgentTool::inputSchema));

    /** 补录需容纳整组轮换商品。工具声明和实际入口使用同一上限。 */
    public int queryLimit() {
        return rotationEntry() ? 1000 : WarframeCommandInputConstants.MAX_QUERY_LENGTH;
    }

    /** 只有这些命令可以将 query 交给原插件解析，不允许从参数切换目标命令。 */
    public boolean parsesQuery() {
        return rotationEntry() || acceptsEmptyQuery() || switch (this) {
            case FORUM_LOADOUT, MARKET_BATCH_PRICE, MARKET_LICH, MARKET_RIVEN, MARKET_TREND, RELICS, RIVEN_ANALYSE,
                RIVEN_PRICE_TREND, RIVEN_SPLICE, TRANSLATION, RANKING -> true;
            default -> false;
        };
    }

    /** 这些文字命令省略筛选时返回概览。目录与执行入口共用同一份可选参数声明。 */
    public boolean acceptsEmptyQuery() {
        return this == ARBITRATION || this == GOLD_TRASH || this == SILVER_TRASH;
    }

    /** 扩展的资料视图共用 Wiki 命令授权、冷却和计费。Wiki 也使用结构化关键词，保留页名末尾数字。 */
    public WarframeWikiSection section() {
        return switch (this) {
            case WIKI -> WarframeWikiSection.PAGE_CANDIDATES;
            case RESOLVE_ENTITY, SEARCH_ITEMS, GET_WEAPON, GET_WARFRAME, GET_MOD, GET_ARCANE, GET_DROP_SOURCES,
                GET_SOURCE_DROPS, GET_BLUEPRINT, COMPARE_WEAPONS -> WarframeWikiSection.valueOf(name());
            default -> null;
        };
    }

    /** 刷新已发布快照不涉及人工补录。 */
    public boolean refresh() {
        return this == REFRESH_DESCENDIA || this == REFRESH_ACRITHIS || this == REFRESH_WEAPONS;
    }

    /** 补录只接收原命令的文字参数，用户确认走独立控制入口。 */
    public boolean rotationEntry() {
        return this == PROPOSE_DESCENDIA || this == PROPOSE_ACRITHIS || this == PROPOSE_WEAPON;
    }

    /** 仅本人明确申请的订阅变更可进入待确认流程。 */
    public boolean subscriptionChange() {
        return this == SUBSCRIBE || this == CANCEL;
    }

    /** 将资料视图映射到真实命令，目录检查和执行必须使用相同授权对象。 */
    public String commandCode() {
        return section() == null ? code : WarframeCommandCodes.WIKI;
    }

    /** 入口授权按业务分组，新增工具须明确选择所属分组。 */
    public boolean enabled(AgentProperties.Tools tools) {
        return switch (this) {
            case REFRESH_DESCENDIA, REFRESH_ACRITHIS, REFRESH_WEAPONS, PROPOSE_DESCENDIA, PROPOSE_ACRITHIS,
                PROPOSE_WEAPON -> tools.isMaintenance();
            case LIST, SUBSCRIBE, CANCEL -> tools.isSubscription();
            case MARKET, GOLD_TRASH, SILVER_TRASH, MARKET_BATCH_PRICE, MARKET_LICH, MARKET_RIVEN, MARKET_TREND,
                RIVEN_PRICE_TREND, RANKING -> tools.isMarket();
            case FORUM_LOADOUT, RELICS, RIVEN_ANALYSE, RIVEN_SPLICE, TRANSLATION, WIKI, RESOLVE_ENTITY, SEARCH_ITEMS,
                GET_WEAPON, GET_WARFRAME, GET_MOD, GET_ARCANE, GET_DROP_SOURCES, GET_SOURCE_DROPS, GET_BLUEPRINT,
                COMPARE_WEAPONS -> tools.isWiki();
            case FISSURES, STEEL, TAU, DESCENTS, WEEKLY, ACRITHIS, NATAHGASA, WEAPONS, CIRCUIT, ARCHON, SORTIES,
                ARBITRATION, INVASIONS, ALERTS, TRADER, CALENDAR_1999, CAVIA, CLAN_INITIATIVE, CONSTRUCTION_PROGRESS,
                CYCLES, DAILY_DEALS, DEEP_ARCHIMEDEAS, EFFICIENT_ARBITRATION, ENTRATI, EVENTS, FLASH_SALES,
                GLOBAL_UPGRADES, HEX_ARCHIMEDEAS, HEX_BOUNTIES, HOLDFASTS, IN_GAME_MARKET, KUVA_MISSIONS, NEWS,
                NIGHTWAVE, OSTRONS, SENTIENT_OUTPOSTS, SOLARIS, STEEL_INCURSIONS, STEEL_PATH, SYNDICATE_MISSIONS,
                TEMPORARY_ACTIVITIES, TWITCH_DROPS, VAULT_TRADER, VOID_STORMS -> tools.isWorldState();
        };
    }

    /** 插件的指南索引只作检索和展示，独立于 enabled 的授权分组。 */
    private String skill() {
        return switch (this) {
            case MARKET, MARKET_TREND, MARKET_BATCH_PRICE, MARKET_LICH, GOLD_TRASH, SILVER_TRASH, RANKING -> "market";
            case MARKET_RIVEN, RIVEN_PRICE_TREND, RIVEN_ANALYSE, RIVEN_SPLICE -> "riven";
            case FISSURES, STEEL, VOID_STORMS, CYCLES -> "mission-planning";
            case GET_WEAPON, GET_WARFRAME, GET_MOD, GET_ARCANE, COMPARE_WEAPONS, FORUM_LOADOUT -> "equipment";
            case GET_DROP_SOURCES, GET_SOURCE_DROPS, GET_BLUEPRINT, RESOLVE_ENTITY, SEARCH_ITEMS, TRANSLATION, RELICS,
                WIKI -> "farming";
            case SUBSCRIBE, CANCEL, LIST -> "subscription";
            case REFRESH_DESCENDIA, REFRESH_ACRITHIS, REFRESH_WEAPONS, PROPOSE_DESCENDIA, PROPOSE_ACRITHIS,
                PROPOSE_WEAPON -> "maintenance";
            default -> "world-state";
        };
    }

    /** 只有已登记的公开查询可共享执行窗口。本人订阅、刷新与补录始终独占。 */
    public boolean publicQuery() {
        return !refresh() && !rotationEntry() && !subscriptionChange() && this != LIST;
    }

    /** 仅在目录预检通过后合并本轮命令元数据。发布版刷新没有对应的聊天命令。 */
    public Map<String, Object> definition(RuntimeCommand command, long costPoints, String usage) {
        List<String> triggers = command == null || !code.equals(commandCode()) ? List.of()
            : command.descriptor().lookupTriggers().stream().map(CommandTrigger::name).limit(12).toList();
        Map<String, Object> metadata =
            Map.of("skill", skill(), "command", commandCode(), "triggers", triggers, "usage", usage, "costPoints",
                costPoints, "cooldownSeconds", command == null ? 0L : command.configuration().cooldownSeconds(),
                "publicQuery", publicQuery(), "requiresConfirmation", subscriptionChange() || rotationEntry());
        return Map.of("name", code, "description", description, "inputSchema", INPUT_SCHEMAS.get(this), "_meta",
            Map.of("nnm", metadata));
    }

    /** 使用原插件实际接受的文字示例，避免模型在 query 内重复拼命令触发词。 */
    private String queryExample() {
        return switch (this) {
            case MARKET_TREND -> "刀哥 或 满级 次要·爆发 48H";
            case MARKET_BATCH_PRICE -> "传说核心，Saryn Prime 蓝图";
            case MARKET_LICH -> "赤毒布拉玛";
            case MARKET_RIVEN, RIVEN_PRICE_TREND -> "冰淞";
            case RIVEN_ANALYSE -> "伯斯顿 +99.7% 多重射击 +105.2% 火焰伤害";
            case RIVEN_SPLICE -> "伯斯顿 3+1";
            case RELICS -> "古纪";
            case TRANSLATION -> "Kullervo";
            case RANKING -> "战甲";
            case FORUM_LOADOUT -> "伯斯顿";
            case ARBITRATION -> "谷神星 防御 或 明天 B+。条件用空格分隔，查节点历史收益时不加日期";
            case GOLD_TRASH, SILVER_TRASH -> "可省略";
            case PROPOSE_DESCENDIA -> "普通 第2层 奖励为 物品全名";
            case PROPOSE_ACRITHIS -> "商品一、商品二";
            case PROPOSE_WEAPON -> "武器全名 火焰 52.8%";
            default -> throw new IllegalStateException("文字工具需登记参数示例");
        };
    }

    /** 只暴露业务参数，不接受群、成员、权限和扣费参数。 */
    private Map<String, Object> inputSchema() {
        Map<String, Object> properties = Map.of();
        List<String> required = List.of();
        Map<String, Object> name =
            Map.of("type", "string", "minLength", 1, "maxLength", 100, "description", "物品中英文名称或别名，保留变体");
        if (parsesQuery()) {
            properties = Map.of("query",
                Map.of("type", "string", "maxLength", queryLimit(), "description", "不含命令前缀，例如 " + queryExample()));
            if (!acceptsEmptyQuery())
                required = List.of("query");
        } else if (section() != null) {
            Map<String, Object> page = Map.of("type", "integer", "minimum", 1, "maximum", 20);
            properties = switch (this) {
                case GET_MOD, GET_ARCANE -> Map.of("keyword", name, "page", page, "rank",
                    Map.of("type", "integer", "minimum", 0, "maximum", 10));
                case GET_SOURCE_DROPS -> Map.of("keyword", Map.of("type", "string", "minLength", 1, "maxLength", 100,
                    "description", "敌人或任务的中英文名称，可用部分名称，查不到时换原文"), "page", page);
                case COMPARE_WEAPONS -> Map.of("keyword", name, "other", name);
                default -> Map.of("keyword", name, "page", page);
            };
            required = this == COMPARE_WEAPONS ? List.of("keyword", "other") : List.of("keyword");
        } else if (this == MARKET) {
            properties =
                Map.of("itemInput", name, "platform", Map.of("type", "string", "enum", PLATFORMS, "default", "pc"),
                    "filter", Map.of("type", "string", "enum", List.of("BUY", "SELL", "ALL")), "maxLevel",
                    Map.of("type", "boolean"), "page", Map.of("type", "integer", "minimum", 1, "maximum", 20));
            required = List.of("itemInput");
        } else if (this == SUBSCRIBE || this == CANCEL) {
            properties = Map.of("condition", Map.of("type", "string", "minLength", 1, "maxLength", 100));
            required = List.of("condition");
        }
        return Map.of("type", "object", "properties", properties, "required", required, "additionalProperties", false);
    }
}
