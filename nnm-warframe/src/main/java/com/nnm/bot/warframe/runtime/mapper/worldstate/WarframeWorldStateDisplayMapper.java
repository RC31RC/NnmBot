package com.nnm.bot.warframe.runtime.mapper.worldstate;

import static com.nnm.bot.warframe.runtime.mapper.worldstate.WarframeWorldStateResolutionMapper.isProtocolLabel;

import cn.hutool.core.text.CharSequenceUtil;

import cn.hutool.core.collection.CollUtil;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.runtime.constant.WarframeTraderCategory;
import com.nnm.bot.warframe.runtime.constant.WarframeWorldStateDisplayConstants;
import com.nnm.bot.warframe.runtime.mapper.WarframeTimeDisplay;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateResolutionVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WarframeWorldStateUnresolvedReferenceDTO;
import com.nnm.bot.warframe.runtime.constant.WarframeBountySupplementStatus;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.AlertVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.ArbitrationMissionVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.ArchimedeaVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.ArchimedeaMissionVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.BountyVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.BountyRewardVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.SupplementalBountyVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.BountyRewardPoolVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.CalendarDayVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.CalendarEventVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.ChallengeVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.CircuitRewardVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.ClanInitiativeVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.ClanRewardVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.ConstructionVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.CycleVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.DealVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.FlashSaleVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldPriceVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.InvasionVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.JobVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.MissionVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.NewsVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.MarketCategoryVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.CommunityActivityVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.OfferingVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.OutpostVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.DescendiaFloorVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.DescendiaWeekVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.ProductVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.RewardVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.SortieVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.TraderVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.VariantVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.VaultProductVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.VaultTraderVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.WorldStateEntryVO;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Objects;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.ArrayList;

/**
 * 在引用解析完成后按命令选择展示字段；不改变管理端、订阅匹配使用的完整内部投影。
 */
public final class WarframeWorldStateDisplayMapper {
    private static final Pattern INTERNAL_REWARD_REFERENCE = Pattern.compile("/[^,，\\s]+");
    private static final Pattern BOUNTY_JOB_REWARD =
        Pattern.compile("items\\[\\d+\\]\\.jobs\\[\\d+\\]\\.rewards\\[\\d+\\]");
    private static final Set<String> TEMPLATE_FALLBACKS = Set.of("itemKey", "nodeKey", "missionTypeKey", "displayName");

    /**
     * 禁止实例化，仅通过本类的静态方法使用此能力。
     */
    private WarframeWorldStateDisplayMapper() {}

    /**
     * 将当前动态数据转换为玩家可见内容。
     *
     * @param command 命令。
     * @param data 已解析的当前动态数据。
     * @return 世界状态的玩家展示内容。
     */
    public static WarframeWorldStateVO from(String command, Map<String, Object> data) {
        return from(command, data, List.of());
    }

    /**
     * 使用字段级诊断隐藏原始协议代码，保留已经解析的其余内容。
     *
     * @param command 命令。
     * @param data 最终解析投影。
     * @param unresolved 静态引用解析保留的审核记录。
     * @return 世界状态的玩家展示内容。
     */
    public static WarframeWorldStateVO from(String command, Map<String, Object> data,
        List<WarframeWorldStateUnresolvedReferenceDTO> unresolved) {
        return from(command, data, unresolved, Instant.now());
    }

    /** 在拆分文字和模板字段前统一计算倒计时，嵌套任务和同一张卡片的两份数据共用查询时刻。 */
    public static WarframeWorldStateVO from(String command, Map<String, Object> data,
        List<WarframeWorldStateUnresolvedReferenceDTO> unresolved, Instant now) {
        Map<String, Object> playerData = playerFields(data == null ? Map.of() : data, unresolved, now);
        Map<String, Object> cleanData = sanitize(playerData);
        List<Map<?, ?>> rows = rows(cleanData.get("items"));
        if (WarframeCommandCodes.INVASIONS.equals(command))
            rows = rows.stream().filter(row -> !Boolean.TRUE.equals(row.get("completed"))).toList();
        List<?> items = switch (command) {
            case "alerts" -> map(rows,
                row -> new AlertVO(readable(text(row, "node"), "未知节点"), readable(text(row, "mission"), "未知任务"),
                    text(row, "faction"), level(row), reward(row, "reward", "rewardItems"), text(row, "expiry"),
                    text(row, "remaining")));
            case "sorties", "archon-hunts" -> map(rows,
                row -> new SortieVO(readable(text(row, "boss"), "未知目标"), text(row, "expiry"), text(row, "remaining"),
                    map(rows(row.get("variants")), variant -> new VariantVO(readable(text(variant, "node"), "未知节点"),
                        readable(text(variant, "missionType"), "未知任务"), readable(text(variant, "modifier"), "未知条件")))));
            case "arbitration", "efficient-arbitration" -> map(rows,
                row -> new ArbitrationMissionVO(readable(text(row, "node"), "未知节点"), text(row, "planet"),
                    text(row, "label"), text(row, "countdown"),
                    readable(first(text(row, "missionType"), text(row, "type")),
                        text(row, "label") != null && text(row, "activation") == null ? null : "未知任务"),
                    readable(text(row, "faction"), null), text(row, "essenceAmount"), text(row, "upperQuartileAmount"),
                    text(row, "sampleCount"), text(row, "efficiencyGrade"), text(cleanData, "essenceImageUrl"),
                    text(row, "status"), text(row, "activation"), text(row, "expiry")));
            case "fissures", "steel-fissures",
                "void-storms" -> map(rows,
                    row -> new MissionVO(readable(text(row, "node"), "未知节点"),
                        readable(first(text(row, "missionType"), text(row, "type")), "未知任务"),
                        readable(text(row, "tier"), "未知裂缝"), readable(text(row, "essence"), null), text(row, "expiry"),
                        text(row, "remaining")));
            case "cycles" -> map(rows, row -> {
                Map<?, ?> cycle = row.get("value") instanceof Map<?, ?> value ? value : Map.of();
                return new CycleVO(readable(text(row, "name"), "未知区域"),
                    readable(first(text(cycle, "value"), text(row, "value")), "未知状态"), text(cycle, "expiry"),
                    text(cycle, "remaining"));
            });
            case "void-trader" -> map(rows, row -> new TraderVO(readable(text(row, "location"), "未知地点"),
                Boolean.TRUE.equals(row.get("active")) ? "已到达" : "未到达", text(row, "activation"), text(row, "expiry"),
                map(rows(row.get("inventory")), product -> new ProductVO(readable(text(product, "item"), "未知物品"),
                    text(product, "ducats"), text(product, "credits")))));
            case "daily-deals" -> map(rows, row -> new DealVO(readable(text(row, "item"), "未知物品"),
                text(row, "discount"), prices(row), text(row, "stock"), text(row, "sold"), text(row, "remaining")));
            case "invasions" -> map(rows,
                row -> new InvasionVO(readable(text(row, "node"), "未知节点"),
                    row.get("completion") instanceof Number completion ? completion.floatValue() : null,
                    reward(row, "attackerReward", "attackerRewards"), reward(row, "defenderReward", "defenderRewards"),
                    String.join("、", values(row.get("attackerMissions")).stream().map(Object::toString).toList()),
                    String.join("、", values(row.get("defenderMissions")).stream().map(Object::toString).toList())));
            case "steel-path" -> map(rows, row -> new OfferingVO(text(row, "node"),
                readable(first(text(row, "reward"), text(row, "item")), "未知奖励"), text(row, "price"),
                text(row, "offeringStatus"), text(row, "expiry"), text(row, "remaining"), text(row, "nextAppearance")));
            case "ostrons", "solaris", "entrati", "cavia", "holdfasts", "hex-bounties",
                WarframeCommandCodes.TAU_BOUNTIES, "syndicate-missions" ->
                map(rows, row -> new BountyVO(readable(text(row, "syndicate"), "未知集团"), nodes(row), text(row, "expiry"),
                    text(row, "remaining"), map(rows(row.get("jobs")), WarframeWorldStateDisplayMapper::job),
                    map(rows(row.get("supplementalJobs")),
                        job -> new SupplementalBountyVO(readable(text(job, "nodeName"), "未收录节点"),
                            readable(text(job, "missionType"), "未收录任务"), readable(text(job, "challengeName"), "未收录条件"),
                            readable(text(job, "challengeDescription"), null), readable(text(job, "allyName"), null),
                            difficultyLevel(job.get("normal")), difficultyLevel(job.get("steelPath")))),
                    map(rows(row.get("staticRewardPools")), pool -> new BountyRewardPoolVO(
                        readable(text(pool, "name"), "静态赏金池"),
                        rows(pool.get("rewards")).stream()
                            .map(reward -> readable(text(reward, "displayName"), text(reward, "itemKey"))).toList())),
                    supplementNotice(text(row, "supplementStatus"))));
            case "nightwave" -> map(rows,
                row -> new ChallengeVO(readable(text(row, "title"), "未命名任务"),
                    readable(text(row, "description"), "暂无任务说明"), text(row, "reputation"),
                    Boolean.TRUE.equals(row.get("daily")) ? "每日" : "每周"));
            case "news" ->
                map(rows, row -> new NewsVO(text(row, "title"), text(row, "link"), text(row, "publishedAt")));
            case "construction-progress" ->
                map(rows, row -> new ConstructionVO(text(row, "name"), text(row, "progress")));
            case "sentient-outposts" -> map(rows,
                row -> new OutpostVO(readable(text(row, "node"), "未知节点"), text(row, "systemName"),
                    text(row, "baseMissionType"), text(row, "baseFaction"), text(row, "activation"),
                    text(row, "expiry"), text(row, "remaining"), text(row, "windowSource"), text(row, "description")));
            case "clan-initiative" -> map(rows,
                row -> new ClanInitiativeVO(text(row, "week"), readable(text(row, "location"), "未知区域"),
                    map(rows(row.get("rewards")), reward -> new ClanRewardVO(readable(text(reward, "item"), "未知奖励"),
                        text(reward, "count"), text(reward, "points"), text(reward, "claimed")))));
            case WarframeCommandCodes.CIRCUIT ->
                map(rows, row -> new CircuitRewardVO(readable(text(row, "item"), "未知选项"), circuitPeriod(row)));
            case WarframeCommandCodes.CALENDAR_1999 ->
                map(rows, row -> new CalendarDayVO(text(row, "date"), calendarEvents(row)));
            case "vault-trader" -> map(rows,
                row -> new VaultTraderVO(readable(text(row, "location"), "未知地点"), text(row, "activation"),
                    text(row, "expiry"),
                    map(rows(row.get("inventory")),
                        product -> new VaultProductVO(readable(text(product, "item"), "未知物品"),
                            text(product, "ayaPrice"), text(product, "regalAyaPrice")))));
            case "flash-sales" -> map(rows, row -> new FlashSaleVO(readable(text(row, "item"), "未知物品"),
                text(row, "discount"), prices(row), text(row, "expiry"), text(row, "remaining")));
            case "deep-archimedeas",
                "hex-archimedeas" -> map(rows,
                    row -> new ArchimedeaVO(readable(first(text(row, "type"), text(row, "typeKey")), "未知科研"),
                        text(row, "expiry"), text(row, "remaining"), text(row, "typeDescription"),
                        researchConditionText(row, "personalModifierDetails", "personalModifiers"),
                        map(rows(row.get("missions")),
                            mission -> new ArchimedeaMissionVO(text(mission, "faction"),
                                readable(first(text(mission, "missionType"), text(mission, "missionTypeKey")), "未知任务"),
                                first(text(mission, "missionTypeDescription"), text(mission, "description")),
                                readable(text(mission, "deviation"), "未知偏差"), text(mission, "deviationDescription"),
                                researchConditionText(mission, "riskDetails", "risks")))));
            case "descents" -> map(rows,
                row -> new DescendiaWeekVO(text(row, "expiry"), null,
                    map(rows(row.get("challenges")),
                        challenge -> new DescendiaFloorVO(text(challenge, "index"), text(challenge, "challenge"),
                            text(challenge, "type"), descendiaReward(challenge.get("normalReward")),
                            descendiaReward(challenge.get("steelPathReward"))))));
            case "events" ->
                map(rows,
                    row -> new WorldStateEntryVO(readable(text(row, "title"), "未命名活动"),
                        readable(text(row, "description"), null), readable(text(row, "node"), null),
                        text(row, "progress"), text(row, "goal"),
                        map(rows(row.get("rewards")), reward -> new RewardVO(readable(text(reward, "item"), "未知奖励"),
                            text(reward, "count"), null, null, null)),
                        null, text(row, "expiry"), text(row, "remaining")));
            case WarframeCommandCodes.IN_GAME_MARKET ->
                map(rows, row -> new MarketCategoryVO(first(text(row, "title"), text(row, "categoryCode")),
                    map(rows(row.get("inventory")), product -> text(product, "item"))));
            case WarframeCommandCodes.TEMPORARY_ACTIVITIES ->
                map(rows, row -> new CommunityActivityVO(text(row, "title"), text(row, "description"),
                    text(row, "item"), text(row, "current"), text(row, "goalCount"), text(row, "publishedAt")));
            case "global-upgrades" -> map(rows, row -> new WorldStateEntryVO(readable(text(row, "upgradeType"), "未知增益"),
                readable(text(row, "operationType"), null), null, null, null, List.of(),
                first(text(row, "formattedValue"), text(row, "value")), text(row, "expiry"), text(row, "remaining")));
            default -> throw new IllegalArgumentException("Missing world state display: " + command);
        };
        // 图片需要保留管理页面使用的时点、图层和嵌套奖励字段。
        List<? extends Map<?, ?>> visualItems =
            rows(WarframeWorldStateMarkupCleaner.cleanValue(playerData.get("items")));
        visualItems = switch (command) {
            case WarframeCommandCodes.STEEL_PATH ->
                visualItems.stream().map(WarframeWorldStateDisplayMapper::upcomingSteelRotation).toList();
            case WarframeCommandCodes.VOID_TRADER ->
                visualItems.stream().map(trader -> traderCard(trader, now)).toList();
            case WarframeCommandCodes.OSTRONS, WarframeCommandCodes.SOLARIS, WarframeCommandCodes.ENTRATI,
                WarframeCommandCodes.CAVIA, WarframeCommandCodes.HOLDFASTS, WarframeCommandCodes.HEX_BOUNTIES,
                WarframeCommandCodes.SYNDICATE_MISSIONS ->
                WarframeBountyRewardSummaryMapper.summarize((List<Map<?, ?>>)visualItems);
            case WarframeCommandCodes.TAU_BOUNTIES ->
                WarframeBountyRewardSummaryMapper.summarizeFornax((List<Map<?, ?>>)visualItems);
            default -> visualItems;
        };
        if (WarframeCommandCodes.INVASIONS.equals(command))
            visualItems = visualItems.stream().filter(row -> !Boolean.TRUE.equals(row.get("completed"))).toList();
        if (WarframeCommandCodes.DESCENTS.equals(command))
            visualItems = visualItems.stream().map(WarframeWorldStateDisplayMapper::confirmedDescentVisual).toList();
        return new WarframeWorldStateVO((List<?>)items,
            first(text(cleanData, "notice"), Boolean.TRUE.equals(cleanData.get("stale")) ? "上游刷新暂未成功，当前为缓存数据" : null),
            (List<Map<?, ?>>)visualItems, text(cleanData, "headerImageUrl"));
    }

    /** 卡片从下周开始展示完整轮换，管理端和原始诊断仍使用商人顺位。 */
    private static Map<?, ?> upcomingSteelRotation(Map<?, ?> current) {
        if (!(current.get("expiryInstant") instanceof String expiry) || expiry.isBlank())
            return current;
        List<Map<?, ?>> cycle = rows(current.get("rotation"));
        // 两个时刻均由商人服务以 Instant.toString() 输出。缺少唯一衔接的下期时不猜测。
        List<Map<?, ?>> next = cycle.stream().filter(item -> expiry.equals(item.get("nextAppearanceInstant"))).toList();
        if (next.size() != 1)
            return current;

        List<Map<?, ?>> upcoming = new ArrayList<>(cycle);
        Collections.rotate(upcoming, -cycle.indexOf(next.getFirst()));
        Map<Object, Object> first = new LinkedHashMap<>(upcoming.getFirst());
        first.put("nextWeek", true);
        upcoming.set(0, first);
        Map<Object, Object> visual = new LinkedHashMap<>(current);
        visual.put("rotation", upcoming);
        return visual;
    }

    /** 按查询时间计算到站倒计时并对商品分组，文字回复和管理端仍按上游顺序读取。 */
    private static Map<?, ?> traderCard(Map<?, ?> trader, Instant now) {
        Map<WarframeTraderCategory, List<Map<?, ?>>> categories = new EnumMap<>(WarframeTraderCategory.class);
        for (Map<?, ?> product : rows(trader.get("inventory"))) {
            String domain = text(product, WarframeWorldStateDisplayConstants.TRADER_ITEM_DOMAIN);
            categories.computeIfAbsent(WarframeTraderCategory.fromDomain(domain), ignored -> new ArrayList<>())
                .add(product);
        }
        Map<String, List<Map<?, ?>>> groups = new LinkedHashMap<>();
        categories.forEach((category, goods) -> groups.put(category.label(), goods));
        Map<Object, Object> visual = new LinkedHashMap<>(trader);
        // remaining 指向离站时刻。等待期间只使用上游明确给出的到站时间，避免多算停留期。
        if (Boolean.FALSE.equals(trader.get("active")) && trader.get("activationInstant") instanceof String activation
            && !activation.isBlank()) {
            try {
                Instant arrival = Instant.parse(activation);
                if (arrival.isAfter(now))
                    visual.put("arrivalRemaining", WarframeTimeDisplay.commandCountdown(now, arrival));
            } catch (DateTimeParseException ignored) {
                // 到站时刻无效时保留原有状态和时间文字。
            }
        }
        visual.remove("inventory");
        visual.put("inventoryGroups", groups);
        return visual;
    }

    /** 使用管理端同一批未完成引用精确定位字段，避免误删其他行的同名展示文本。 */
    private static Map<String, Object> playerFields(Map<String, Object> data,
        List<WarframeWorldStateUnresolvedReferenceDTO> unresolved, Instant now) {
        Map<String, List<WarframeWorldStateResolutionVO>> pending =
            WarframeWorldStateResolutionMapper.pending(data, unresolved).stream()
                .collect(Collectors.groupingBy(WarframeWorldStateResolutionVO::fieldPath));
        Map<String, Object> result = new LinkedHashMap<>(data);
        result.put("items", playerValue(data.get("items"), "items", pending, now));
        return result;
    }

    /** 按字段保留阵营诊断，其余模板沿用各自的协议值过滤规则。 */
    private static Object playerValue(Object value, String path,
        Map<String, List<WarframeWorldStateResolutionVO>> pending, Instant now) {
        if (value instanceof Map<?, ?> row) {
            Map<String, Object> result = new LinkedHashMap<>();
            row.forEach((key, field) -> {
                String name = String.valueOf(key);
                // 赏金摘要按物品原键去重并兜底显示，译名缺失时仍需保留本轮的物品身份。
                if ("itemKey".equals(name) && field instanceof String && BOUNTY_JOB_REWARD.matcher(path).matches()) {
                    result.put(name, field);
                    return;
                }
                if (TEMPLATE_FALLBACKS.contains(name) && field instanceof String label && isProtocolLabel(label)
                    && !("itemKey".equals(name) && readableItem(row)))
                    return;
                Object visible = playerValue(resolvedRewardSummary(row, name, field), path + "." + name, pending, now);
                if (visible != null)
                    result.put(name, visible);
            });
            if (result.get("expiryInstant") instanceof String expiry && !expiry.isBlank()) {
                try {
                    Instant end = Instant.parse(expiry);
                    // 仅移除列表中的限时条目，不破坏原始索引对应的诊断路径或嵌套的周期对象。
                    if (path.endsWith("]") && !end.isAfter(now))
                        return null;
                    if (result.get("remaining") instanceof String)
                        result.put("remaining", WarframeTimeDisplay.commandCountdown(now, end));
                    if (result.containsKey("endingSoon"))
                        result.put("endingSoon", !end.isAfter(now.plusSeconds(600)));
                } catch (DateTimeParseException ignored) {
                    // 缺少可验证的截止时刻时保留投影原文，不从本地化文本反推时间。
                }
            }
            return Collections.unmodifiableMap(result);
        }
        if (value instanceof List<?> entries) {
            List<Object> result = new ArrayList<>(entries.size());
            for (int index = 0; index < entries.size(); index++) {
                Object visible = playerValue(entries.get(index), path + "[" + index + "]", pending, now);
                if (visible != null)
                    result.add(visible);
            }
            return List.copyOf(result);
        }
        if (!(value instanceof String text) || !pending.containsKey(path))
            return value;
        List<WarframeWorldStateResolutionVO> issues = pending.get(path);
        if (path.endsWith(".faction") || path.endsWith(".attackerFaction") || path.endsWith(".defenderFaction"))
            return issues.stream().map(WarframeWorldStateDisplayMapper::factionDetail).collect(Collectors.joining("、"));
        Set<String> hiddenValues = issues.stream().map(WarframeWorldStateResolutionVO::reference)
            .filter(WarframeWorldStateResolutionMapper::isProtocolLabel).collect(Collectors.toSet());
        String cleaned = WarframeWorldStateMarkupCleaner.clean(text);
        if (hiddenValues.stream().noneMatch(cleaned::contains))
            return text;
        String visible = Arrays.stream(cleaned.split("[,，、]")).map(String::strip)
            .filter(part -> !part.isEmpty() && hiddenValues.stream().noneMatch(part::contains))
            .collect(Collectors.joining("、"));
        return CharSequenceUtil.blankToDefault(visible, null);
    }

    /** 将真实未命中或多候选的阵营原值和审核状态放回对应任务行。 */
    private static String factionDetail(WarframeWorldStateResolutionVO issue) {
        String resolved = CharSequenceUtil.isBlank(issue.resolvedValue()) ? "" : issue.resolvedValue() + " · ";
        String candidates = issue.candidates().isEmpty() ? "" : " · 候选 " + String.join("、", issue.candidates());
        return resolved + issue.reference() + "（" + issue.statusLabel() + candidates + "）";
    }

    /** 只把已知可读奖励的物品键用于卡片内去重。 */
    private static boolean readableItem(Map<?, ?> row) {
        return Stream.of(text(row, "displayName"), text(row, "item")).filter(Objects::nonNull)
            .anyMatch(name -> !isProtocolLabel(name));
    }

    /** 为文字降级补充奖励轮次及社区预计标记。 */
    private static String circuitPeriod(Map<?, ?> row) {
        String route = Boolean.TRUE.equals(row.get("incarnon")) ? "灵化武器" : "战甲";
        if (!Boolean.TRUE.equals(row.get("next")))
            return "本周" + route;
        return "下周" + route + (Boolean.TRUE.equals(row.get("estimated")) ? "（预计）" : "");
    }

    /** 在文字回复中也把每个科研条件和对应说明放在一起。 */
    private static List<String> researchConditionText(Map<?, ?> row, String detailsField, String namesField) {
        List<Map<?, ?>> details = rows(row.get(detailsField));
        if (details.isEmpty())
            return values(row.get(namesField)).stream().map(String::valueOf).toList();
        return map(details, condition -> {
            String name = text(condition, "name");
            String description = text(condition, "description");
            return description == null ? name : name + "（" + description + "）";
        });
    }

    /**
     * 返回符合当前条件的价格集合。
     *
     * @param row 数据行
     * @return 匹配到的Warframe世界价格VO列表
     */
    public static List<WarframeWorldPriceVO> prices(Map<?, ?> row) {
        return row.get("prices") instanceof List<?> prices
            ? prices.stream().map(WarframeWorldStateDisplayMapper::worldPrice).filter(Objects::nonNull).toList()
            : List.of();
    }

    /** 动态投影可直接携带计价对象，也可来自已序列化的快照。缺少金额时保留可读原文。 */
    private static WarframeWorldPriceVO worldPrice(Object raw) {
        if (raw instanceof WarframeWorldPriceVO price)
            return price;
        if (!(raw instanceof Map<?, ?> fields) || !(fields.get("displayText") instanceof String text) || text.isBlank())
            return null;
        BigDecimal amount = fields.get("amount") instanceof Number value ? new BigDecimal(value.toString()) : null;
        return new WarframeWorldPriceVO(Objects.toString(fields.get("currencyKey"), null), amount,
            Objects.toString(fields.get("iconUrl"), null), text, Objects.toString(fields.get("qualifier"), null));
    }

    /**
     * 将同日挑战与互斥奖励保留为同一个日历日的事件列表。
     *
     * @param day 已解析的游戏内日期。
     * @return 当日有效事件；没有原始内部物品键的假译名。
     */
    private static List<CalendarEventVO> calendarEvents(Map<?, ?> day) {
        List<CalendarEventVO> events = new ArrayList<>();
        for (Map<?, ?> challenge : rows(day.get("challenges"))) {
            String title = text(challenge, "title");
            if ("未收录数据".equals(title))
                title = null;
            events.add(new CalendarEventVO(readable(first(title, text(challenge, "challenge")), "未收录挑战"),
                text(challenge, "description"), null));
        }
        for (Map<?, ?> reward : rows(day.get("rewards")))
            events.add(
                new CalendarEventVO(null, text(reward, "description"), readable(text(reward, "item"), "奖励名称尚未收录")));
        return List.copyOf(events);
    }

    /**
     * 根据赏金补充状态生成中文提示，避免把未合并任务当作官方结果。
     *
     * @param status 状态。
     * @return 补充提示对应的文本。
     */
    private static String supplementNotice(String status) {
        return WarframeBountySupplementStatus.fromCode(status).notice();
    }

    /**
     * 返回沉沦之地奖励。
     *
     * @param value 本次操作接收的值
     * @return 沉沦之地奖励文本
     */
    private static String descendiaReward(Object value) {
        if (!(value instanceof Map<?, ?> group))
            return null;
        return confirmedDescentOptions(group).stream().map(option -> {
            String name = text(option, "name");
            String count = text(option, "count");
            return name + (count != null && !"1".equals(count) ? " × " + count : "")
                + (Boolean.TRUE.equals(option.get("reported")) ? "（社区上报）" : "");
        }).findFirst().orElse(null);
    }

    /**
     * 为命令保留已确认及确定的单项固定奖励。
     *
     * @param group 单层单难度的奖励组
     * @return 允许直接展示的奖励
     */
    private static List<Map<?, ?>> confirmedDescentOptions(Map<?, ?> group) {
        List<Map<?, ?>> options = rows(group.get("options"));
        if (Boolean.TRUE.equals(group.get("guaranteed")) && options.size() == 1)
            return options;
        return options.stream()
            .filter(
                option -> Boolean.TRUE.equals(option.get("confirmed")) || Boolean.TRUE.equals(option.get("reported")))
            .toList();
    }

    /**
     * 清理图片投影中的未确认奖励。
     *
     * @param week 当前周的完整展示字段
     * @return 仅含已确认奖励的命令图片投影
     */
    private static Map<?, ?> confirmedDescentVisual(Map<?, ?> week) {
        Map<Object, Object> confirmedWeek = new LinkedHashMap<>(week);
        confirmedWeek.remove("rewardStatus");
        confirmedWeek.put("challenges", rows(week.get("challenges")).stream().map(rawFloor -> {
            Map<Object, Object> floor = new LinkedHashMap<>(rawFloor);
            for (String difficulty : List.of("normalReward", "steelPathReward")) {
                if (!(floor.remove(difficulty) instanceof Map<?, ?> group))
                    continue;
                List<Map<?, ?>> options = confirmedDescentOptions(group);
                if (!options.isEmpty()) {
                    Map<Object, Object> confirmedGroup = new LinkedHashMap<>(group);
                    confirmedGroup.put("options", options);
                    confirmedGroup.remove("note");
                    floor.put(difficulty, confirmedGroup);
                }
            }
            return floor;
        }).toList());
        return confirmedWeek;
    }

    /**
     * 将已经组装的单条赏金展示字段转换为任务 VO。
     *
     * @param row 当前数据行。
     * @return 单条赏金任务的展示内容。
     */
    private static JobVO job(Map<?, ?> row) {
        List<BountyRewardVO> phaseRewards =
            rows(row.get("stages")).stream()
                .flatMap(stage -> rows(stage.get("rewards")).stream()
                    .map(reward -> bountyReward(reward, first(text(stage, "stageLabel"), text(stage, "stage")))))
                .toList();
        List<BountyRewardVO> rewards = phaseRewards.isEmpty()
            ? map(rows(row.get("rewards")), reward -> bountyReward(reward, text(reward, "stage"))) : phaseRewards;
        return new JobVO(readable(text(row, "type"), "赏金任务"), readable(text(row, "description"), null), level(row),
            text(row, "minMR"), values(row.get("standingStages")), readable(text(row, "locationTag"), "未知区域"),
            text(row, "remaining"), rewards, text(row, "rewardRotation"), readable(text(row, "rewardNotice"), null));
    }

    /**
     * 组装赏金的文字奖励行，保留对应阶段和数量。
     *
     * @param reward 已解析的奖励条目
     * @param phase 掉落阶段
     * @return 赏金命令的奖励信息
     */
    private static BountyRewardVO bountyReward(Map<?, ?> reward, String phase) {
        return new BountyRewardVO(first(text(reward, "displayName"), readable(text(reward, "item"), "未知奖励")),
            text(reward, "count"), phase, readable(text(reward, "rarity"), null));
    }

    /**
     * 从已组装的展示条目中提取节点名称列表。
     *
     * @param row 当前数据行。
     * @return 按当前条件筛选或转换后的数据集合。
     */
    private static List<String> nodes(Map<?, ?> row) {
        if (row.get("missions") instanceof List<?> missions && !missions.isEmpty()) {
            return rows(missions).stream().map(mission -> {
                String node = first(text(mission, "node"), text(mission, "nodeKey"));
                String system = text(mission, "systemName");
                String type = text(mission, "baseMissionType");
                return Stream.of(node, system, type == null ? null : type + "（星图）").filter(Objects::nonNull)
                    .collect(Collectors.joining(" · "));
            }).toList();
        }
        List<String> nodes = values(row.get("nodes")).stream().filter(Objects::nonNull).map(Object::toString)
            .map(value -> readable(value, null)).filter(Objects::nonNull).distinct().toList();
        String node = readable(text(row, "node"), null);
        return CollUtil.isEmpty(nodes) && node != null ? List.of(node) : nodes;
    }

    /**
     * 按奖励摘要与奖励条目生成统一的展示文本。
     *
     * @param row 当前数据行。
     * @param summary 摘要。
     * @param items 当前物品或成员列表。
     * @return 奖励对应的文本。
     */
    private static String reward(Map<?, ?> row, String summary, String items) {
        // 已解析的奖励摘要保留数量和现金，避免同时重复展示 reward 与 rewardItems。
        String summaryText = readable(text(row, summary), null);
        List<String> itemNames =
            (row.get(items) instanceof List<?> list ? list : List.of()).stream().filter(Objects::nonNull).map(value -> {
                if (value instanceof Map<?, ?> entry) {
                    String name = readable(text(entry, "item"), "未知奖励");
                    String count = text(entry, "count");
                    return name + (count == null ? "" : " x" + count);
                }
                return readable(value.toString(), "未知奖励");
            }).filter(Objects::nonNull).distinct().toList();
        // 部分物品仍是原始键时，不能按顺序把已解析名称错配给未解析奖励。
        if (summaryText != null && itemNames.size() == 1 && !isInternalReference(itemNames.getFirst())
            && INTERNAL_REWARD_REFERENCE.matcher(summaryText).results().count() == 1) {
            summaryText = WarframeRewardSummaryFormatter.replaceInternalReferences(summaryText, itemNames);
        }
        String itemText = String.join("、", itemNames);
        if (summaryText != null && INTERNAL_REWARD_REFERENCE.matcher(summaryText).find()) {
            String currentSummary = summaryText;
            List<String> parsedNames = itemNames.stream().filter(name -> !isInternalReference(name))
                .filter(name -> !currentSummary.contains(name.replaceFirst(" x\\d+$", ""))).toList();
            if (!parsedNames.isEmpty())
                return summaryText + "；已解析物品：" + String.join("、", parsedNames);
        }
        return first(summaryText, itemText);
    }

    /**
     * 将任务的最低与最高敌人等级格式化为展示范围。
     *
     * @param row 当前数据行。
     * @return 等级对应的文本。
     */
    private static String level(Map<?, ?> row) {
        String min = text(row, "minEnemyLevel");
        String max = text(row, "maxEnemyLevel");
        return min != null && max != null && !min.equals(max) ? min + "-" + max : first(min, max);
    }

    /** 将补充任务某种难度的等级区间转成文字，缺少难度时不生成字段。 */
    private static String difficultyLevel(Object difficulty) {
        return difficulty instanceof Map<?, ?> row ? level(row) : null;
    }

    /**
     * 按既定顺序取得首个有效值。
     *
     * @param first 优先使用的首个值。
     * @param second 首个值不可用时使用的后续值。
     * @return 按约定优先顺序取得的首个有效文本；均缺省时为空。
     */
    private static String first(String first, String second) {
        return CharSequenceUtil.isBlank(first) ? second : first;
    }

    /**
     * 生成当前数据对应的文本内容。
     *
     * @param row 当前数据行。
     * @param key 当前记录或字段的查找键。
     * @return 按当前对象字段组成的文本内容。
     */
    private static String text(Map<?, ?> row, String key) {
        Object value = row.get(key);
        return value == null || CharSequenceUtil.isBlank(value.toString()) ? null : value.toString();
    }

    /**
     * 将已解析数据转换为可读的展示内容。
     *
     * @param value 待校验或规范化的文本。
     * @param fallback 缺省。
     * @return 将已解析数据转换为可读的展示内容对应的文本。
     */
    private static String readable(String value, String fallback) {
        if (CharSequenceUtil.isBlank(value)) {
            return fallback;
        }
        return CharSequenceUtil.trim(value);
    }

    /**
     * 清理玩家展示数据的游戏颜色标记，并以已解析物品替换奖励摘要内的内部键。
     *
     * @param data 已解析的动态数据。
     * @return 清理后的展示数据。
     */
    private static Map<String, Object> sanitize(Map<String, Object> data) {
        if (CollUtil.isEmpty(data))
            return data == null ? Map.of() : data;
        Map<String, Object> result = new LinkedHashMap<>();
        data.forEach((key, value) -> result.put(key, sanitizeValue(value, key)));
        return result;
    }

    /**
     * 递归清除文字降级用不到的匹配字段与时间戳。
     *
     * @param value 展示字段值。
     * @param field 字段名。
     * @return 清理后的展示字段值。
     */
    private static Object sanitizeValue(Object value, String field) {
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> result = new LinkedHashMap<>();
            map.forEach((key, entry) -> {
                String name = String.valueOf(key);
                // 图片模板消费展示字段，内部匹配和快照时间仍由原始投影维护。
                if ("id".equals(name) || name.endsWith("Instant"))
                    return;
                result.put(name, sanitizeValue(resolvedRewardSummary(map, name, entry), name));
            });
            return Collections.unmodifiableMap(result);
        }
        if (value instanceof List<?> list)
            return list.stream().map(entry -> sanitizeValue(entry, field)).toList();
        return value instanceof String text ? WarframeWorldStateMarkupCleaner.clean(text) : value;
    }

    /**
     * 当奖励条目已有可读名称时，优先使用同条记录中已解析物品替换奖励摘要内的内部键。
     *
     * @param row 同一条任务的全部展示字段。
     * @param field 当前字段名。
     * @param value 当前字段值。
     * @return 已解析的摘要或原值。
     */
    private static Object resolvedRewardSummary(Map<?, ?> row, String field, Object value) {
        if (!(value instanceof String text) || !("reward".equals(field) || field.endsWith("Reward"))
            || !INTERNAL_REWARD_REFERENCE.matcher(text).find())
            return value;
        String itemsField = "reward".equals(field) ? "rewardItems" : field + "s";
        List<?> items = values(row.get(itemsField));
        List<String> names = items.stream().map(
            item -> item instanceof Map<?, ?> product ? text(product, "item") : item instanceof String raw ? raw : null)
            .toList();
        // 仅单个结构化物品与单个内部键一一对应时，才允许按顺序替换。
        if (names.size() != 1
            || names.stream().anyMatch(name -> CharSequenceUtil.isBlank(name) || isInternalReference(name))
            || INTERNAL_REWARD_REFERENCE.matcher(text).results().count() != 1)
            return value;
        return WarframeRewardSummaryFormatter.replaceInternalReferences(text, names);
    }

    /**
     * 判断输入是否为游戏内部资源引用。
     *
     * @param value 待校验或规范化的文本。
     * @return 满足输入是否为游戏内部资源引用时为真，否则为假。
     */
    private static boolean isInternalReference(String value) {
        String normalized = value == null ? "" : CharSequenceUtil.trim(value);
        return normalized.startsWith("/") || normalized.startsWith("MT_") || normalized.startsWith("SORTIE_")
            || normalized.startsWith("VoidT") || normalized.startsWith("OSTRONS_") || normalized.startsWith("SOLARIS_")
            || normalized.startsWith("ENTRATI_") || normalized.startsWith("Narmer") || normalized.startsWith("PVP")
            || normalized.endsWith("Reference") || normalized.matches("[A-Z][A-Z0-9_]+");
    }

    /**
     * 取得可安全遍历的数据集合。
     *
     * @param value 待处理的字段值。
     * @return 按当前条件筛选或转换后的数据集合。
     */
    private static List<?> values(Object value) {
        return value instanceof List<?> list ? list : List.of();
    }

    /**
     * 从已组装的展示值中提取可逐行转换的字段映射列表。
     *
     * @param value 待处理的字段值。
     * @return 按当前条件筛选或转换后的数据集合。
     */
    private static List<Map<?, ?>> rows(Object value) {
        return values(value).stream().filter(Map.class::isInstance).<Map<?, ?>>map(item -> (Map<?, ?>)item).toList();
    }

    /**
     * 将输入数据映射为当前业务所需的数据对象。
     *
     * @param rows 当前待处理的数据行。
     * @param mapper 组件已经配置的 Jackson 映射器。
     * @return 按当前条件筛选或转换后的数据集合。
     */
    private static <T> List<T> map(List<Map<?, ?>> rows, Function<Map<?, ?>, T> mapper) {
        return rows.stream().map(mapper).toList();
    }
}
