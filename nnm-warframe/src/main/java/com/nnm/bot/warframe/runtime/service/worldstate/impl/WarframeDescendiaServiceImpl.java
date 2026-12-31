package com.nnm.bot.warframe.runtime.service.worldstate.impl;

import static com.nnm.bot.warframe.runtime.service.worldstate.impl.WarframeWorldStateProjectionFields.toStringKeys;

import cn.hutool.core.util.StrUtil;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.worldstate.DescendiaRewardGroupDTO.RewardOptionDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.worldstate.DescendiaRewardGroupDTO;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeItemResolverService;
import com.nnm.bot.warframe.persistent.curated.service.worldstate.WarframeDescendiaRewardCatalogService;
import com.nnm.bot.warframe.runtime.cache.WarframeRotationConfirmationCache;
import com.nnm.bot.warframe.runtime.client.worldstate.WarframeRotationWikiSource;
import com.nnm.bot.warframe.runtime.constant.WarframeWorldStateErrorCode;
import com.nnm.bot.warframe.runtime.constant.WikiRefreshStatus;
import com.nnm.bot.warframe.runtime.mapper.worldstate.WarframeWorldStateProjector;
import com.nnm.bot.warframe.runtime.ocr.WarframeRotationScreenshot;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.DescendiaBatchDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.DescendiaEntryDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.DescendiaRefreshDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.DescendiaRewardSelectionDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.RotationProposalDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateCommandVO;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiRotationRawData.Reward;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiRotationRawData;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeDescendiaService;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeWorldStateService;
import jakarta.annotation.Resource;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/** 按官方周次读取共享的人工确认，并与当前有效挑战合并。 */
@Service
public class WarframeDescendiaServiceImpl implements WarframeDescendiaService {
    /** 楼层到官方掉落池的静态资料。 */
    @Resource
    private WarframeDescendiaRewardCatalogService warframeDescendiaRewardCatalogService;

    /** 保存前重新校验当前有效的周次。 */
    @Resource
    private WarframeWorldStateService warframeWorldStateService;

    /** 按周次读取和写入各实例共用的奖励确认。 */
    @Resource
    private WarframeRotationConfirmationCache warframeRotationConfirmationCache;

    /** 同周同难度的玩家上报，不能替换人工选择。 */
    @Resource
    private WarframeRotationWikiSource warframeRotationWikiSource;

    private static final String NORMAL = "normal";
    private static final String STEEL_PATH = "steelPath";

    /**
     * 返回投影。
     *
     * @param state 状态
     * @return Warframe世界状态命令
     */
    @Override
    public WarframeWorldStateCommandVO project(WorldStateDTO state) {
        WarframeWorldStateCommandVO projected = WarframeWorldStateProjector.descents(state);
        List<Map<?, ?>> weeks = rows(projected.data().get("items"));
        if (weeks.isEmpty())
            return projected;
        Map<String, Object> week = toStringKeys(weeks.getFirst());
        String weekKey = key(week);
        Map<String, String> confirmed = warframeRotationConfirmationCache.descendiaSelections(weekKey);
        Map<Integer,
            WikiRotationRawData.Floor> reports = weekKey == null ? Map.of()
                : warframeRotationWikiSource.descendia(Instant.parse(week.get("expiryInstant").toString()))
                    .map(WikiRotationRawData::floors).orElse(Map.of());
        Map<Floor, DescendiaRewardGroupDTO> groups = new LinkedHashMap<>();
        for (DescendiaRewardGroupDTO group : warframeDescendiaRewardCatalogService.findAll())
            groups.put(new Floor(group.floor(), group.difficulty()), group);
        week.put("weekKey", weekKey);
        week.put("rewardStatus", groups.isEmpty() ? "楼层奖池尚未入库" : "普通与钢铁分别确认，未勾选的候选不代表本周结果");
        groups.values().stream().map(DescendiaRewardGroupDTO::sourceUrl).filter(Objects::nonNull).findFirst()
            .ifPresent(source -> week.put("rewardSource", source));
        List<String> confirmedLines = new ArrayList<>();
        week.put("challenges", rows(week.get("challenges")).stream().map(challenge -> {
            Map<String, Object> entry = toStringKeys(challenge);
            if (challenge.get("index") instanceof Number index) {
                WikiRotationRawData.Floor report = reports.get(index.intValue());
                attach(entry, "normalReward", new Floor(index.intValue(), NORMAL), groups, confirmed,
                    report == null ? null : report.normal());
                attach(entry, "steelPathReward", new Floor(index.intValue(), STEEL_PATH), groups, confirmed,
                    report == null ? null : report.steelPath());
                addConfirmed(confirmedLines, index, "普通", entry.get("normalReward"));
                addConfirmed(confirmedLines, index, "钢铁", entry.get("steelPathReward"));
            }
            return entry;
        }).toList());
        Map<String, Object> output = toStringKeys(projected.data());
        output.put("items", List.of(week));
        String text =
            confirmedLines.isEmpty() ? projected.text() : projected.text() + "\n" + String.join("\n", confirmedLines);
        return new WarframeWorldStateCommandVO(text, output);
    }

    /**
     * 添加{@code Confirmed}。
     *
     * @param lines {@code lines}
     * @param floor 楼层
     * @param difficulty {@code difficulty}
     * @param reward 奖励
     */
    private static void addConfirmed(List<String> lines, Number floor, String difficulty, Object reward) {
        if (!(reward instanceof Map<?, ?> group))
            return;
        rows(group.get("options")).stream().filter(option -> Boolean.TRUE.equals(option.get("confirmed"))).findFirst()
            .ifPresent(option -> lines.add("第 %s 层 · %s · %s（已确认）".formatted(floor, difficulty, option.get("name"))));
    }

    /** 刷新共用的发布快照，只报告本周沉沦之地实际匹配的项，其他页面更新不算该页变化。 */
    @Override
    public DescendiaRefreshDTO refreshReports() {
        Map<?, ?> current = requireCurrentWeek();
        Instant expiry = Instant.parse((String)current.get("expiryInstant"));
        Optional<WikiRotationRawData> before = warframeRotationWikiSource.descendia(expiry);
        WikiRefreshStatus status = warframeRotationWikiSource.refresh();
        WorldStateDTO state = warframeWorldStateService.getCurrentState();
        BusinessAssert.isTrue(state != null, WarframeWorldStateErrorCode.DESCENDIA_WEEK_CHANGED);
        List<Map<?, ?>> weeks = rows(project(state).data().get("items"));
        BusinessAssert.isTrue(!weeks.isEmpty() && key(current).equals(weeks.getFirst().get("weekKey")),
            WarframeWorldStateErrorCode.DESCENDIA_WEEK_CHANGED);
        int reported = 0;
        int confirmed = 0;
        for (Map<?, ?> challenge : rows(weeks.getFirst().get("challenges"))) {
            for (String field : List.of("normalReward", "steelPathReward")) {
                if (challenge.get(field) instanceof Map<?, ?> reward) {
                    for (Map<?, ?> option : rows(reward.get("options"))) {
                        if (Boolean.TRUE.equals(option.get("reported")))
                            reported++;
                        if (Boolean.TRUE.equals(option.get("confirmed")))
                            confirmed++;
                    }
                }
            }
        }
        boolean changed =
            status == WikiRefreshStatus.UPDATED && !before.equals(warframeRotationWikiSource.descendia(expiry));
        return new DescendiaRefreshDTO(status, changed, reported, confirmed);
    }

    /** 仅展开受管别名，不启用模糊纠错。最终仍需在对应楼层唯一命中。 */
    @Resource
    private WarframeItemResolverService warframeItemResolverService;

    /** {@inheritDoc} 仅给出未填的可选位置，固定和已上报的条目不参与自动补录。 */
    @Override
    public Map<String, List<String>> missingRewardOptions() {
        WorldStateDTO state = warframeWorldStateService.getCurrentState();
        BusinessAssert.isTrue(state != null, WarframeWorldStateErrorCode.DESCENDIA_WEEK_CHANGED);
        Map<String, List<String>> missing = new LinkedHashMap<>();
        for (Map<?, ?> current : rows(project(state).data().get("items"))) {
            if (current.get("weekKey") == null)
                continue;
            for (Map<?, ?> challenge : rows(current.get("challenges"))) {
                for (String field : List.of("normalReward", "steelPathReward")) {
                    if (!(challenge.get(field) instanceof Map<?, ?> reward)
                        || Boolean.TRUE.equals(reward.get("guaranteed")))
                        continue;
                    List<Map<?, ?>> options = rows(reward.get("options"));
                    if (options.isEmpty()
                        || options.stream().anyMatch(option -> Boolean.TRUE.equals(option.get("confirmed"))
                            || Boolean.TRUE.equals(option.get("reported"))))
                        continue;
                    String label = ("normalReward".equals(field) ? "普通" : "钢铁") + challenge.get("index");
                    missing.put(label, options.stream().map(option -> Objects.toString(option.get("name"), "") + "×"
                        + Objects.toString(option.get("count"), "1")).toList());
                }
            }
        }
        return missing;
    }

    /** 展示、申请和确认按同一口径判断 GitHub 是否已经补齐该位置。 */
    private static List<RewardOptionDTO> reportedOptions(DescendiaRewardGroupDTO group, Reward report) {
        if (report == null || group.guaranteed())
            return List.of();
        return group.options().stream()
            .filter(option -> report.name().equalsIgnoreCase(option.nameEn()) && Objects
                .requireNonNullElse(option.count(), BigDecimal.ONE).compareTo(BigDecimal.valueOf(report.count())) == 0)
            .toList();
    }

    /** 批量申请和确认都以当前快照中存在的楼层为准，禁止把旧奖池直接带到下一周。 */
    private Map<Floor, DescendiaRewardGroupDTO> selectablePools(Map<?, ?> current) {
        Set<Integer> floors = rows(current.get("challenges")).stream().map(row -> row.get("index"))
            .filter(Number.class::isInstance).map(number -> ((Number)number).intValue()).collect(Collectors.toSet());
        Map<Floor, DescendiaRewardGroupDTO> pools = new LinkedHashMap<>();
        Map<Integer, WikiRotationRawData.Floor> reports =
            warframeRotationWikiSource.descendia(Instant.parse(current.get("expiryInstant").toString()))
                .map(WikiRotationRawData::floors).orElse(Map.of());
        for (DescendiaRewardGroupDTO group : warframeDescendiaRewardCatalogService.findAll()) {
            if (group.guaranteed() || !floors.contains(group.floor()))
                continue;
            WikiRotationRawData.Floor floor = reports.get(group.floor());
            Reward report =
                floor == null ? null : NORMAL.equals(group.difficulty()) ? floor.normal() : floor.steelPath();
            if (reportedOptions(group, report).size() != 1)
                pools.put(new Floor(group.floor(), group.difficulty()), group);
        }
        return pools;
    }

    /** {@inheritDoc} */
    @Override
    public RotationProposalDTO<DescendiaBatchDTO> prepareMissingRewards(String monday,
        List<DescendiaEntryDTO> entries) {
        Map<?, ?> current = requireCurrentWeek();
        String week = key(current);
        Instant expiry = Instant.parse((String)current.get("expiryInstant"));
        BusinessAssert.isTrue(expiry.atZone(ZoneOffset.UTC).toLocalDate().minusWeeks(1).toString().equals(monday),
            WarframeWorldStateErrorCode.DESCENDIA_WEEK_CHANGED);
        Map<Floor, DescendiaRewardGroupDTO> pools = selectablePools(current);
        Map<String, String> confirmed = warframeRotationConfirmationCache.descendiaSelections(week);
        Set<Floor> seen = new HashSet<>();
        List<DescendiaRewardSelectionDTO> selections = new ArrayList<>();
        List<String> preview = new ArrayList<>();
        BusinessAssert.isTrue(!entries.isEmpty() && entries.size() <= pools.size(),
            WarframeWorldStateErrorCode.DESCENDIA_BATCH_INVALID);
        for (DescendiaEntryDTO entry : entries) {
            Floor target = new Floor(entry.floor(), entry.difficulty());
            DescendiaRewardGroupDTO group = pools.get(target);
            BusinessAssert.isTrue(group != null && seen.add(target),
                WarframeWorldStateErrorCode.DESCENDIA_BATCH_INVALID);
            BusinessAssert.isTrue(
                !confirmed.containsKey(
                    WarframeRotationConfirmationCache.descendiaField(target.number(), target.difficulty())),
                WarframeWorldStateErrorCode.DESCENDIA_ALREADY_CONFIRMED);
            Predicate<RewardOptionDTO> matches = namedReward(entry.name());
            List<RewardOptionDTO> options = group.options().stream().filter(matches).toList();
            BusinessAssert.isTrue(options.size() == 1, WarframeWorldStateErrorCode.DESCENDIA_REWARD_INVALID);
            RewardOptionDTO option = options.getFirst();
            selections.add(new DescendiaRewardSelectionDTO(week, entry.floor(), entry.difficulty(), optionKey(option)));
            preview.add(
                "%s%d层 %s ×%s".formatted(NORMAL.equals(entry.difficulty()) ? "普通" : "钢铁", entry.floor(), option.name(),
                    Objects.requireNonNullElse(option.count(), BigDecimal.ONE).stripTrailingZeros().toPlainString()));
        }
        return new RotationProposalDTO<>(new DescendiaBatchDTO(week, selections),
            monday + " 沉沦之地 · " + preview.size() + " 项\n" + String.join("\n", preview));
    }

    /** {@inheritDoc} */
    @Override
    public void confirmMissingRewards(DescendiaBatchDTO batch) {
        Map<?, ?> current = requireCurrentWeek();
        BusinessAssert.isTrue(key(current).equals(batch.week()), WarframeWorldStateErrorCode.DESCENDIA_WEEK_CHANGED);
        Map<Floor, DescendiaRewardGroupDTO> pools = selectablePools(current);
        Set<Floor> seen = new HashSet<>();
        BusinessAssert.isTrue(!batch.selections().isEmpty(), WarframeWorldStateErrorCode.DESCENDIA_BATCH_INVALID);
        for (DescendiaRewardSelectionDTO selection : batch.selections()) {
            Floor target = new Floor(selection.floor(), selection.difficulty());
            DescendiaRewardGroupDTO group = pools.get(target);
            BusinessAssert.isTrue(
                batch.week().equals(selection.week()) && seen.add(target) && group != null && group.options().stream()
                    .filter(option -> optionKey(option).equals(selection.optionKey())).count() == 1,
                WarframeWorldStateErrorCode.DESCENDIA_BATCH_INVALID);
        }
        BusinessAssert.isTrue(
            warframeRotationConfirmationCache.saveMissingRewards(batch,
                Instant.parse((String)current.get("expiryInstant"))),
            WarframeWorldStateErrorCode.DESCENDIA_ALREADY_CONFIRMED);
    }

    /** 名称按完整中英文或已审核别名匹配，不依赖模型的物品编号和相似度。 */
    private Predicate<RewardOptionDTO> namedReward(String name) {
        Set<String> keys = new HashSet<>(warframeItemResolverService.resolveName(name).keys());
        keys.add(WarframeNameNormalizer.item(name));
        keys.remove("");
        return option -> keys.contains(WarframeNameNormalizer.item(option.name()))
            || keys.contains(WarframeNameNormalizer.item(option.nameEn()));
    }

    /** 人工补录只从本周奖池精确匹配，禁止按模型猜测的物品路径或候选序号写入。 */
    @Override
    public RotationProposalDTO<DescendiaRewardSelectionDTO> prepareMissingReward(int floor, String difficulty,
        String rewardName) {
        BusinessAssert.isTrue(StrUtil.isNotBlank(rewardName), WarframeWorldStateErrorCode.DESCENDIA_REWARD_INVALID);
        return matchCurrentReward(floor, difficulty, namedReward(rewardName));
    }

    /** {@inheritDoc} */
    @Override
    public RotationProposalDTO<DescendiaRewardSelectionDTO> prepareRewardFromScreenshot(int floor, String difficulty,
        WarframeRotationScreenshot screenshot) {
        return matchCurrentReward(floor, difficulty,
            option -> screenshot.containsName(option.name()) || screenshot.containsName(option.nameEn()));
    }

    /** 一次读取本周奖池，文字与截图都要求唯一命中且没有已有人工结果。 */
    private RotationProposalDTO<DescendiaRewardSelectionDTO> matchCurrentReward(int floor, String difficulty,
        Predicate<RewardOptionDTO> matches) {
        Map<?, ?> current = requireCurrentWeek();
        DescendiaRewardGroupDTO group = requireSelectableGroup(current, floor, difficulty);
        List<RewardOptionDTO> options = group.options().stream().filter(matches).toList();
        BusinessAssert.isTrue(options.size() == 1, WarframeWorldStateErrorCode.DESCENDIA_REWARD_INVALID);
        String week = key(current);
        BusinessAssert.isTrue(
            !warframeRotationConfirmationCache.descendiaSelections(week)
                .containsKey(WarframeRotationConfirmationCache.descendiaField(floor, difficulty)),
            WarframeWorldStateErrorCode.DESCENDIA_ALREADY_CONFIRMED);
        RewardOptionDTO option = options.getFirst();
        String description = "本周沉沦之地 · %s第 %d 层 · %s × %s".formatted(NORMAL.equals(difficulty) ? "普通" : "钢铁之路", floor,
            StrUtil.blankToDefault(option.name(), option.nameEn()),
            Objects.requireNonNullElse(option.count(), BigDecimal.ONE).stripTrailingZeros().toPlainString());
        return new RotationProposalDTO<>(new DescendiaRewardSelectionDTO(week, floor, difficulty, optionKey(option)),
            description);
    }

    /** {@inheritDoc} */
    @Override
    public void confirmMissingReward(DescendiaRewardSelectionDTO selection) {
        BusinessAssert.isTrue(selection != null && selection.optionKey() != null,
            WarframeWorldStateErrorCode.DESCENDIA_REWARD_INVALID);
        Instant expiry = validateSelection(selection);
        BusinessAssert.isTrue(warframeRotationConfirmationCache.saveMissingDescendiaSelection(selection, expiry),
            WarframeWorldStateErrorCode.DESCENDIA_ALREADY_CONFIRMED);
    }

    /** 后台仍可覆盖或清空原有人工确认。 */
    @Override
    public void confirm(DescendiaRewardSelectionDTO selection) {
        Instant expiry = validateSelection(selection);
        warframeRotationConfirmationCache.saveDescendiaSelection(selection, expiry);
    }

    /** 两种写入口共用校验，奖池读取期间如果切周，原选择失效。 */
    private Instant validateSelection(DescendiaRewardSelectionDTO selection) {
        BusinessAssert.isTrue(selection != null && selection.floor() != null,
            WarframeWorldStateErrorCode.DESCENDIA_REWARD_INVALID);
        Map<?, ?> current = requireCurrentWeek();
        BusinessAssert.isTrue(key(current).equals(selection.week()),
            WarframeWorldStateErrorCode.DESCENDIA_WEEK_CHANGED);
        DescendiaRewardGroupDTO group = requireSelectableGroup(current, selection.floor(), selection.difficulty());
        BusinessAssert.isTrue(selection.optionKey() == null
            || group.options().stream().filter(option -> optionKey(option).equals(selection.optionKey())).count() == 1,
            WarframeWorldStateErrorCode.DESCENDIA_REWARD_INVALID);
        Map<?, ?> latest = requireCurrentWeek();
        BusinessAssert.isTrue(selection.week().equals(key(latest)), WarframeWorldStateErrorCode.DESCENDIA_WEEK_CHANGED);
        return Instant.parse((String)latest.get("expiryInstant"));
    }

    /** 按官方挑战过滤可选的楼层与难度，固定奖励不接受人工改写。 */
    private DescendiaRewardGroupDTO requireSelectableGroup(Map<?, ?> current, int floor, String difficulty) {
        BusinessAssert.isTrue(
            (NORMAL.equals(difficulty) || STEEL_PATH.equals(difficulty)) && rows(current.get("challenges")).stream()
                .anyMatch(item -> item.get("index") instanceof Number index && index.intValue() == floor),
            WarframeWorldStateErrorCode.DESCENDIA_REWARD_INVALID);
        List<DescendiaRewardGroupDTO> groups = warframeDescendiaRewardCatalogService.findAll().stream()
            .filter(item -> item.floor() == floor && item.difficulty().equals(difficulty)).toList();
        BusinessAssert.isTrue(groups.size() == 1 && !groups.getFirst().guaranteed(),
            WarframeWorldStateErrorCode.DESCENDIA_REWARD_INVALID);
        return groups.getFirst();
    }

    /** 缺少有效期或种子时，不允许使用上一周的资料。 */
    private Map<?, ?> requireCurrentWeek() {
        WorldStateDTO state = warframeWorldStateService.getCurrentState();
        List<Map<?, ?>> weeks =
            state == null ? List.of() : rows(WarframeWorldStateProjector.descents(state).data().get("items"));
        BusinessAssert.isTrue(!weeks.isEmpty() && key(weeks.getFirst()) != null,
            WarframeWorldStateErrorCode.DESCENDIA_WEEK_CHANGED);
        return weeks.getFirst();
    }

    /**
     * 提供对象在相应命名空间下的键。
     *
     * @param week {@code week}
     * @return 对象在相应命名空间下的键
     */
    private static String key(Map<?, ?> week) {
        return week.get("expiryInstant") instanceof String expiry && StrUtil.isNotBlank(expiry)
            && week.get("seed") instanceof Number seed ? expiry + ":" + seed : null;
    }

    /**
     * 返回选项键。
     *
     * @param option 选项
     * @return 对应的选项键
     */
    private static String optionKey(RewardOptionDTO option) {
        String identity = Objects.toString(option.itemKey(), option.name()) + ":" + option.count();
        return UUID.nameUUIDFromBytes(identity.getBytes(StandardCharsets.UTF_8)).toString();
    }

    /**
     * 处理{@code attach}相关状态。
     *
     * @param challenge 挑战
     * @param field 字段
     * @param floor 楼层
     * @param groups 群组集合
     * @param confirmed 人工选择
     * @param report 英文站该层该难度的奖励
     */
    private static void attach(Map<String, Object> challenge, String field, Floor floor,
        Map<Floor, DescendiaRewardGroupDTO> groups, Map<String, String> confirmed, Reward report) {
        DescendiaRewardGroupDTO group = groups.get(floor);
        if (group == null)
            return;
        String selectedOption =
            confirmed.get(WarframeRotationConfirmationCache.descendiaField(floor.number(), floor.difficulty()));
        List<RewardOptionDTO> matched = selectedOption == null ? reportedOptions(group, report) : List.of();
        LinkedHashMap<String, Object> reward = new LinkedHashMap<String, Object>();
        reward.put("label", group.label());
        reward.put("guaranteed", group.guaranteed());
        reward.put("note", group.note());
        reward.put("options", group.options().stream().map(option -> {
            String identity = optionKey(option);
            LinkedHashMap<String, Object> linkedHashMap = new LinkedHashMap<String, Object>();
            linkedHashMap.put("optionKey", identity);
            linkedHashMap.put("itemKey", option.itemKey());
            linkedHashMap.put("name", option.name());
            linkedHashMap.put("displayName", option.name());
            linkedHashMap.put("imageUrl", option.imageUrl());
            linkedHashMap.put("count", option.count());
            linkedHashMap.put("chancePercent", option.chancePercent());
            linkedHashMap.put("reported", matched.size() == 1 && matched.getFirst().equals(option));
            linkedHashMap.put("confirmed", !group.guaranteed() && identity.equals(selectedOption));
            return linkedHashMap;
        }).toList());
        challenge.put(field, reward);
    }

    /**
     * 返回符合当前条件的数据行集合。
     *
     * @param data 数据
     * @return 匹配到的映射表列表
     */
    private static List<Map<?, ?>> rows(Object data) {
        if (!(data instanceof List<?> values))
            return List.of();
        return values.stream().filter(Map.class::isInstance).<Map<?, ?>>map(value -> (Map<?, ?>)value).toList();
    }

    /** 单周内的奖励选择由楼层和难度唯一标识。 */
    private record Floor(int number, String difficulty) {
    }
}
