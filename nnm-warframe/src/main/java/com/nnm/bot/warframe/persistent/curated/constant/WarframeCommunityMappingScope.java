package com.nnm.bot.warframe.persistent.curated.constant;

import cn.hutool.core.util.StrUtil;
import com.nnm.bot.core.resource.constant.TemplateAssetConstants;
import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import com.nnm.bot.warframe.runtime.constant.WarframeBountyCycleConstants.Syndicate;
import com.nnm.bot.warframe.runtime.constant.WarframeWorldCycle;
import com.nnm.bot.warframe.runtime.constant.WarframeWorldStateDisplayConstants;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/** 解析使用的字段作用域，按调用入口限定原值及目标的含义。 */
public enum WarframeCommunityMappingScope {
    BOUNTY_POOL("bounty-pool", "赏金奖励池", "官方关联", "集团代码", "官方 rewardPools/ 赏金键"),
    BOUNTY_FIXED("bounty-fixed", "熔城钢铁固定奖励", "官方关联", "熔城集团代码", "官方资源路径"),
    BOUNTY_ARCANE("bounty-arcane", "熔城钢铁随机赋能", "候选池", "熔城集团代码", "官方赋能路径，每个序号对应一个不同候选"),
    BOUNTY_LEVEL_OFFSET("bounty-level-offset", "钢铁等级增量", "业务规则", "集团代码", "普通等级上下限统一增加的正整数"),
    ISOLATION_VAULT_REWARD("vault-clear-pool", "隔离库完成奖励组", "业务规则", "隔离库奖池路径", "从 0 起的有效奖励组下标"),
    WORLD_STATE_IMAGE("worldstate-image", "世界状态配图", "展示资源", "配图用途，如 command:fissures", "官方图片路径或内置素材 URI"),
    ITEM_ICON("item-icon", "物品图标补充", "展示资源", "缺图物品路径", "提供图标的官方物品路径"),
    REWARD_IDENTITY("worldstate-reward", "同名奖励消歧", "官方关联", "奖励原名", "官方资源或内融核心包路径"),
    ARCHIMEDEA("archimedea", "科研说明", "展示文本", "科研原文", "中文说明"),
    BOUNTY_STAGE("bounty_stage", "赏金阶段", "展示文本", "阶段标识", "阶段名称"),
    BOUNTY_ALLY("bounty_ally", "赏金友军", "展示文本", "友军路径", "友军名称"),
    SORTIE_MODIFIER("sortie_modifier", "突击条件", "展示文本", "突击条件编码", "条件说明"),
    ISOLATION_VAULT_PHASE("isolation_vault_phase", "隔离库阶段", "展示文本", "阶段编码", "阶段说明"),
    TWITCH_DROP("twitch-drop", "Twitch 掉宝", "展示文本", "活动或奖励原名", "中文译名"),
    RIVEN_STAT_TYPE("riven-stat-type", "紫卡数值类别", "协议适配", "市场武器 slug", "官方 MOD 类别"),
    RIVEN_WFSIM("riven-wfsim", "WFSim 词条", "协议适配", "官方词条编码，可带 melee: 前缀", "WFSim 编码"),
    RIVEN_ATTRIBUTE_TAG("riven-attribute-tag", "紫卡官方标签", "协议适配", "官方词条编码", "武器属性标签");

    /** 单独使用的展示位没有前缀，新增时需同时核对模板消费入口。 */
    private static final Set<String> IMAGE_ROLES = Set.of("credit-bundle", "aya", "regal-aya", "frame-arcane-base",
        WarframeWorldStateDisplayConstants.PLATINUM_CURRENCY_KEY,
        WarframeWorldStateDisplayConstants.DUCATS_CURRENCY_KEY,
        WarframeWorldStateDisplayConstants.MARKET_REPUTATION_IMAGE);
    private static final Pattern IMAGE_SLOT =
        Pattern.compile("command:[a-z0-9-]+(?::[a-z0-9-]+)*|fissure-tier:VoidT[1-9][0-9]*|"
            + "frame-mod-(?:bronze|silver|gold|legendary|amalgam|galvanized|peculiar)-(?:top|bottom)");

    private final String code;
    private final String label;
    private final String category;
    private final String sourceHint;
    private final String targetHint;

    /** 同一份声明驱动导入校验和管理端表单。 */
    WarframeCommunityMappingScope(String code, String label, String category, String sourceHint, String targetHint) {
        this.code = code;
        this.label = label;
        this.category = category;
        this.sourceHint = sourceHint;
        this.targetHint = targetHint;
    }

    /** @return 管理端名称。 */
    public String label() {
        return label;
    }

    /** @return 按用途分组的名称。 */
    public String category() {
        return category;
    }

    /** @return 原值录入提示。 */
    public String sourceHint() {
        return sourceHint;
    }

    /** @return 目标录入提示。 */
    public String targetHint() {
        return targetHint;
    }

    /** @return 是否按稳定序号维护多条不同候选。 */
    public boolean multiple() {
        return this == BOUNTY_ARCANE;
    }

    /** 协议与展示短语保留标点；物品检索才允许折叠分隔符。 */
    private boolean phraseKey() {
        return switch (this) {
            case ARCHIMEDEA, BOUNTY_STAGE, BOUNTY_ALLY, SORTIE_MODIFIER, ISOLATION_VAULT_PHASE, TWITCH_DROP,
                RIVEN_STAT_TYPE, RIVEN_WFSIM, RIVEN_ATTRIBUTE_TAG -> true;
            default -> false;
        };
    }

    /** @return 解析映射表和管理端使用的稳定代码。 */
    public String code() {
        return code;
    }

    /** @param code 待查作用域；@return 对应作用域，未知时为空。 */
    public static Optional<WarframeCommunityMappingScope> fromCode(String code) {
        return Arrays.stream(values()).filter(scope -> scope.code.equals(code)).findFirst();
    }

    /** @param value 原始字段；@return 按作用域的协议或短语规则规范化后的键。 */
    public String normalize(String value) {
        // 科研同一修正项在上游可能是连写代码或带空格标题，其他短语保持整词匹配。
        if (this == ARCHIMEDEA)
            return WarframeNameNormalizer.phrase(value).replace(" ", "");
        return phraseKey() || StrUtil.startWith(value, "/") ? WarframeNameNormalizer.phrase(value)
            : WarframeNameNormalizer.item(value);
    }

    /** @param index 本轮读取的映射快照；@return 当前作用域的目标候选。 */
    public Map<String, List<String>> targets(Map<WarframeCommunityMappingScope, Map<String, List<String>>> index) {
        return index.getOrDefault(this, Map.of());
    }

    /**
     * 查找原值的唯一映射；存在多个目标时交由调用方保留原值或候选状态。
     *
     * @param index 本轮读取的映射快照。
     * @param source 来源字段或业务角色。
     * @return 可确认的唯一目标。
     */
    public Optional<String> target(Map<WarframeCommunityMappingScope, Map<String, List<String>>> index, String source) {
        if (StrUtil.isBlank(source))
            return Optional.empty();
        List<String> options = targets(index).getOrDefault(normalize(source), List.of());
        return options.size() == 1 ? Optional.of(options.getFirst()) : Optional.empty();
    }

    /** 仅为实际消费方有封闭选项的字段下发下拉列表。 */
    public List<String> sources() {
        return switch (this) {
            case BOUNTY_POOL -> Arrays.stream(Syndicate.values()).map(Syndicate::code).toList();
            case BOUNTY_LEVEL_OFFSET ->
                Arrays.stream(Syndicate.values()).map(Syndicate::code).filter(Syndicate::supportsOracleJobs).toList();
            case BOUNTY_FIXED, BOUNTY_ARCANE -> List.of(Syndicate.FORNAX.code());
            case ISOLATION_VAULT_PHASE -> List.of("BAIT", "TOXICITY", "GUARDIANS", "BONUS");
            default -> List.of();
        };
    }

    /** 单值按规范化来源唯一，候选池还要比较目标，避免同一赋能占多个序号。 */
    public String identity(String source, String target) {
        return code + ":" + normalize(source) + (multiple() ? ":" + target.toLowerCase(Locale.ROOT) : "");
    }

    /** 原值必须能被对应调用方消费，目标类型和记录键在预览、采纳两次核对。 */
    public boolean accepts(String source, String target, String key) {
        if (key == null || !plain(source) || !plain(target) || normalize(source).isBlank() || !acceptsTarget(target))
            return false;
        String identity = code + ":" + source;
        if (multiple() ? !key.matches(Pattern.quote(identity) + ":(?:0[1-9]|[1-9][0-9])") : !identity.equals(key))
            return false;
        return switch (this) {
            case BOUNTY_POOL, BOUNTY_LEVEL_OFFSET, BOUNTY_FIXED, BOUNTY_ARCANE, ISOLATION_VAULT_PHASE ->
                sources().contains(source);
            case ISOLATION_VAULT_REWARD -> source.startsWith("/Lotus/") && source.contains("/VaultBounty");
            // 动态场景允许命令子视图和商人商品名，不能把任意物品别名当作配图用途。
            case WORLD_STATE_IMAGE -> IMAGE_ROLES.contains(source) || IMAGE_SLOT.matcher(source).matches()
                || Arrays.stream(WarframeWorldCycle.values()).anyMatch(cycle -> cycle.code().equals(source))
                || source.matches("natahgasa:[^/:<>]+");
            case ITEM_ICON -> isAssetPath(source) && !source.equalsIgnoreCase(target);
            case SORTIE_MODIFIER -> source.matches("SORTIE_MODIFIER_[A-Z0-9_]+");
            case BOUNTY_ALLY -> source.startsWith("/Lotus/") && source.endsWith("AllyAgent");
            case RIVEN_STAT_TYPE -> source.matches("[a-z0-9_]+");
            case RIVEN_ATTRIBUTE_TAG -> source.matches("[a-z0-9_/]+");
            case RIVEN_WFSIM -> source.matches("(?:melee:)?[a-z0-9_/]+");
            default -> true;
        };
    }

    /** 非空单行文本，首尾空白和控制符会使记录键与查找键不一致。 */
    private static boolean plain(String value) {
        return StrUtil.isNotBlank(value) && value.equals(value.strip())
            && value.chars().noneMatch(Character::isISOControl);
    }

    /** @return 目标符合该解析入口的类型约束。官方记录存在性另按批次核对。 */
    public boolean acceptsTarget(String target) {
        return switch (this) {
            case BOUNTY_POOL -> target.startsWith("rewardPools/");
            case BOUNTY_LEVEL_OFFSET -> target.matches("[1-9][0-9]{0,2}");
            case WORLD_STATE_IMAGE -> (isAssetPath(target) && !target.contains("!"))
                || TemplateAssetConstants.BUILT_IN_ASSET_URI.matcher(target).matches();
            case ITEM_ICON, REWARD_IDENTITY, BOUNTY_FIXED, BOUNTY_ARCANE -> isAssetPath(target);
            case ISOLATION_VAULT_REWARD -> target.matches("0|[1-9][0-9]{0,2}");
            case RIVEN_STAT_TYPE -> target.matches("rifle|shotgun|pistol|melee|archgun|kitgun|zaw");
            case RIVEN_ATTRIBUTE_TAG -> target.matches("[A-Za-z][A-Za-z0-9_]*");
            case RIVEN_WFSIM -> target.matches("[a-z0-9_]+");
            case TWITCH_DROP, ARCHIMEDEA, BOUNTY_STAGE, BOUNTY_ALLY, SORTIE_MODIFIER, ISOLATION_VAULT_PHASE ->
                target.length() <= 240 && !target.startsWith("/") && !target.contains("://") && !target.contains("<")
                    && !target.contains(">");
        };
    }

    /** @return 官方资产业务键，排除网址、相对路径及查询串。 */
    private static boolean isAssetPath(String target) {
        return (target.startsWith("/Lotus/") || target.startsWith("/EE/")) && !target.contains("..")
            && !target.contains("?") && !target.contains("#");
    }

    /** @param group 术语分组；@return 分组属于解析映射时为真。 */
    public static boolean usesMappingGroup(String group) {
        return fromCode(StrUtil.trimToEmpty(group).toLowerCase(Locale.ROOT)).isPresent();
    }

    /** @param name 玩家搜索别名；@return 使用了专供解析的分组前缀时为真。 */
    public static boolean usesMappingPrefix(String name) {
        String normalized = WarframeNameNormalizer.item(name);
        return Arrays.stream(values())
            .anyMatch(scope -> normalized.startsWith(WarframeNameNormalizer.item(scope.code + ":")));
    }
}
