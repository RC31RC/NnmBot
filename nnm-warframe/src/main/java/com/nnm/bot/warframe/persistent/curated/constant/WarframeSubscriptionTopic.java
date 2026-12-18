package com.nnm.bot.warframe.persistent.curated.constant;

import cn.hutool.core.util.StrUtil;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.Getter;

/** 管理端、订阅命令及通知共用的主题身份、入口和说明。 */
@Getter
public enum WarframeSubscriptionTopic {
    CETUS_NIGHT("cetus-night", "平原", "平原夜晚预告", false, false, null, "", "夜晚开始前提醒"),
    VOID_TRADER("void-trader", "奸商", "虚空商人", false, false, null, "", "虚空商人抵达时提醒"),
    DAILY_DEALS("daily-deals", "特惠", "每日特惠", false, false, null, "", "每日特惠商品更新时提醒", "每日特惠"),
    STEEL_PATH("steel-path", "钢精", "钢铁奖励", false, false, null, "", "钢铁商人每周轮换商品更新时提醒"),
    ALERTS("alerts", "警报", "警报", false, false, null, "", "新警报出现时提醒"),
    EVENTS("events", "活动", "活动", false, false, null, "", "新活动出现时提醒"),
    INVASIONS("invasions", "入侵", "入侵", true, false, null, "福马", "可筛选奖励，省略条件时提醒特殊奖励"),
    CODA("coda", "终幕", "终幕", true, false, "56", "", "按本轮实测加成筛选，可在百分比后填写武器名"),
    TENET("tenet", "信条", "信条", true, false, "52.8", "", "按本轮实测加成筛选，可在百分比后填写武器名"),
    OSTRONS("ostrons", "地球", "地球赏金", true, false, null, "", "可选希图斯赏金任务，默认全部", "希图斯"),
    SOLARIS("solaris", "金星", "金星赏金", true, false, null, "", "可选索拉里斯赏金任务，默认全部", "索拉里斯"),
    ENTRATI("entrati", "火卫", "火卫赏金", true, false, null, "", "可选英择谛赏金任务，默认全部", "英择谛"),
    CAVIA("cavia", "圣所", "圣所", true, false, null, "", "默认提醒最高档歼灭，可指定任务或节点"),
    HOLDFASTS("holdfasts", "扎里曼", "扎里曼", true, false, null, "", "默认提醒最高档歼灭，可指定任务或节点"),
    HEX_BOUNTIES("hex-bounties", "六人组", "六人组", true, false, null, "", "默认提醒最高档歼灭，可指定任务或节点"),
    HEX_CACHES("hex-caches", "六人组箱", "六人组箱", true, false, null, "生存", "只提醒补给箱任务，可分别订阅生存或歼灭"),
    ARBITRATION("arbitration", "仲裁", "仲裁", true, false, null, "B级及以上", "可填 B级或 B级及以上，也可按节点或星球与任务组合筛选，多个节点用空格分隔"),
    FISSURES("fissures", "裂缝", "裂缝", true, false, null, "钢铁虚空捕获", "可选普通、钢铁或九重天，再选纪元、任务、星球及节点，省略类别则包含三种"),

    STEEL_FISSURES("steel-fissures", "钢铁裂缝"), VOID_STORMS("void-storms", "虚空风暴", "九重天裂缝"), SORTIES("sorties", "突击"),
    ARCHON_HUNTS("archon-hunts", "执刑官猎杀"), CYCLES("cycles", "世界周期", "周期"), NIGHTWAVE("nightwave", "电波"),
    ARCHIMEDEAS("archimedeas", "科研"), DEEP_ARCHIMEDEAS("deep-archimedeas", "深层科研"),
    HEX_ARCHIMEDEAS("hex-archimedeas", "时光科研"), DESCENTS("descents", "沉沦之地"),
    GLOBAL_UPGRADES("global-upgrades", "全局增益"), FLASH_SALES("flash-sales", "限时促销"),
    PERSISTENT_ENEMIES("persistent-enemies", "持续追猎");

    /** 裂缝类别互斥，九重天不属于普通裂缝。 */
    public enum FissureMode {
        普通, 钢铁, 九重天;

        /** 可选任务按类别展示，实际通知仍以当次快照为准。 */
        public List<Mission> missions() {
            return this == 九重天
                ? List.of(Mission.前哨战, Mission.歼灭, Mission.生存, Mission.防御, Mission.间谍, Mission.爆发, Mission.奥影)
                : List.of(Mission.捕获, Mission.歼灭, Mission.生存, Mission.防御, Mission.移动防御, Mission.中断, Mission.挖掘,
                    Mission.拦截, Mission.救援, Mission.破坏, Mission.间谍);
        }

        /** 按条件中的类别词决定是否匹配。 */
        public boolean matches(WarframeSubscriptionTopic topic, boolean hard) {
            if (topic == VOID_STORMS)
                return this == 九重天;
            return this == (topic == STEEL_FISSURES || hard ? 钢铁 : 普通);
        }
    }

    /** 群聊常用任务选项，星球与节点从已采纳的星图读取。 */
    public enum Mission {
        生存, 歼灭, 捕获, 防御, 移动防御, 中断, 挖掘, 拦截, 救援, 破坏, 间谍, 前哨战, 爆发, 奥影, 虚空决战, 虚空覆涌, 虚空洪流, 传承种收割, 炼金术, 叛逃, 祈运坛防御;

        /** 判断单独的任务词，避免把多个完整条件合并。 */
        public static boolean known(String text) {
            return Arrays.stream(values()).anyMatch(mission -> mission.name().equals(text));
        }
    }

    private static final Map<String,
        WarframeSubscriptionTopic> BY_KEY = Arrays.stream(values())
            .flatMap(topic -> Stream.concat(Stream.of(topic.type, topic.label), topic.aliases.stream()).distinct()
                .map(key -> Map.entry(key, topic)))
            .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
    private static final List<WarframeSubscriptionTopic> CONFIGURABLE =
        Arrays.stream(values()).filter(WarframeSubscriptionTopic::isConfigurable).toList();

    /** 玩家可输入的裂缝纪元及其官方快照标识。 */
    public static final Map<String,
        List<String>> FISSURE_TIERS = Map.of("古纪",
            List.of("lith", "tier1", "voidt1", "古纪", "requiem", "安魂", "voidt5", "tier5", "omnia", "全能", "voidt6",
                "tier6"),
            "前纪", List.of("meso", "tier2", "voidt2", "前纪"), "中纪", List.of("neo", "tier3", "voidt3", "中纪"), "后纪",
            List.of("axi", "tier4", "voidt4", "后纪"), "安魂", List.of("requiem", "tier5", "voidt5", "安魂"), "全能",
            List.of("omnia", "tier6", "voidt6", "全能"));

    /** 菜单和提醒共用同一纪元规则，包括古纪订阅原有的安魂、全能兼容。 */
    public static boolean matchesTier(String tier, String actual) {
        String normalized = StrUtil.trimToEmpty(actual).toLowerCase(Locale.ROOT);
        return FISSURE_TIERS.getOrDefault(tier, List.of()).stream().anyMatch(normalized::contains);
    }

    private final String type;
    private final String label;
    private final String notificationLabel;
    private final boolean configurable;
    private final boolean filterable;
    private final boolean webOnly;
    /** 默认加成百分比，用于筛选本轮已有实测值的武器。 */
    private final String defaultBonus;
    private final String exampleArguments;
    private final String description;
    private final List<String> aliases;

    /**
     * 初始化Warframe订阅{@code Topic}持有的状态与依赖。
     *
     * @param type 类型
     * @param label 标签
     * @param notificationLabel 通知标签
     * @param filterable {@code filterable}
     * @param webOnly 网页仅
     * @param defaultBonus 默认加成
     * @param exampleArguments {@code example}参数
     * @param description 说明
     * @param aliases 别名集合
     */
    WarframeSubscriptionTopic(String type, String label, String notificationLabel, boolean filterable, boolean webOnly,
        String defaultBonus, String exampleArguments, String description, String... aliases) {
        this.type = type;
        this.label = label;
        this.notificationLabel = notificationLabel;
        this.configurable = true;
        this.filterable = filterable;
        this.webOnly = webOnly;
        this.defaultBonus = defaultBonus;
        this.exampleArguments = defaultBonus == null ? exampleArguments : defaultBonus;
        this.description = description;
        this.aliases = List.of(aliases);
    }

    /** 内部事件分类可解析历史编码和别名，创建规则仍走已开放的主题。 */
    WarframeSubscriptionTopic(String type, String label, String... aliases) {
        this.type = type;
        this.label = label;
        this.notificationLabel = label;
        this.configurable = false;
        this.filterable = false;
        this.webOnly = false;
        this.defaultBonus = null;
        this.exampleArguments = "";
        this.description = "";
        this.aliases = List.of(aliases);
    }

    /** @return 当前可以建立规则的主题，顺序用于管理端和说明图片。 */
    public static List<WarframeSubscriptionTopic> configurableTopics() {
        return CONFIGURABLE;
    }

    /**
     * 解析主题的稳定编码或已登记别名。
     *
     * @param value 类型编码或中文名称
     * @return 主题分类，未匹配时为空
     */
    public static WarframeSubscriptionTopic find(String value) {
        return BY_KEY.get(StrUtil.trimToEmpty(value).toLowerCase(Locale.ROOT));
    }

    /** @return 常规裂缝、钢铁裂缝和虚空风暴均为真。 */
    public boolean isFissure() {
        return this == FISSURES || this == STEEL_FISSURES || this == VOID_STORMS;
    }

    /** @return 按赏金任务名称、类型或节点筛选的主题为真。 */
    public boolean isBounty() {
        return switch (this) {
            case OSTRONS, SOLARIS, ENTRATI, CAVIA, HOLDFASTS, HEX_BOUNTIES, HEX_CACHES -> true;
            default -> false;
        };
    }
}
