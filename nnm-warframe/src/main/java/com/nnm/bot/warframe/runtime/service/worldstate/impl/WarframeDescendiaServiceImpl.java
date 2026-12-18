package com.nnm.bot.warframe.runtime.service.worldstate.impl;

import java.math.BigDecimal;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiRotationRawData.Reward;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiRotationRawData;
import com.nnm.bot.warframe.runtime.client.worldstate.WarframeRotationWikiSource;
import cn.hutool.core.util.StrUtil;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.worldstate.DescendiaRewardGroupDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.worldstate.DescendiaRewardGroupDTO.RewardOptionDTO;
import com.nnm.bot.warframe.persistent.curated.service.worldstate.WarframeDescendiaRewardCatalogService;
import com.nnm.bot.warframe.runtime.constant.WarframeWorldStateErrorCode;
import com.nnm.bot.warframe.runtime.cache.WarframeRotationConfirmationCache;
import com.nnm.bot.warframe.runtime.mapper.worldstate.WarframeWorldStateProjector;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.DescendiaRewardSelectionDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateCommandVO;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeDescendiaService;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeWorldStateService;
import jakarta.annotation.Resource;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;

import static com.nnm.bot.warframe.runtime.service.worldstate.impl.WarframeWorldStateProjectionFields.toStringKeys;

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

    /**
     * 处理{@code confirm}相关状态。
     *
     * @param selection 选项
     */
    @Override
    public void confirm(DescendiaRewardSelectionDTO selection) {
        BusinessAssert.isTrue(
            selection != null && selection.floor() != null
                && (NORMAL.equals(selection.difficulty()) || STEEL_PATH.equals(selection.difficulty())),
            WarframeWorldStateErrorCode.DESCENDIA_REWARD_INVALID);
        Map<?, ?> current = activeWeek(warframeWorldStateService.getCurrentState());
        String week = current == null ? null : key(current);
        BusinessAssert.isTrue(week != null && week.equals(selection.week()),
            WarframeWorldStateErrorCode.DESCENDIA_WEEK_CHANGED);
        DescendiaRewardGroupDTO group = warframeDescendiaRewardCatalogService.findAll().stream()
            .filter(item -> item.floor() == selection.floor() && item.difficulty().equals(selection.difficulty()))
            .findFirst().orElse(null);
        BusinessAssert.isTrue(
            rows(current.get("challenges")).stream()
                .anyMatch(item -> item.get("index") instanceof Number index && index.intValue() == selection.floor())
                && group != null && !group.guaranteed()
                && (selection.optionKey() == null
                    || group.options().stream().anyMatch(option -> optionKey(option).equals(selection.optionKey()))),
            WarframeWorldStateErrorCode.DESCENDIA_REWARD_INVALID);
        Map<?, ?> latest = activeWeek(warframeWorldStateService.getCurrentState());
        BusinessAssert.isTrue(latest != null && week.equals(key(latest)),
            WarframeWorldStateErrorCode.DESCENDIA_WEEK_CHANGED);
        warframeRotationConfirmationCache.saveDescendiaSelection(selection,
            Instant.parse((String)latest.get("expiryInstant")));
    }

    /**
     * 返回有效{@code Week}。
     *
     * @param state 状态
     * @return 按键组织的映射
     */
    private static Map<?, ?> activeWeek(WorldStateDTO state) {
        if (state == null)
            return null;
        List<Map<?, ?>> weeks = rows(WarframeWorldStateProjector.descents(state).data().get("items"));
        return weeks.isEmpty() ? null : weeks.getFirst();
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
        List<RewardOptionDTO> matched = report == null || selectedOption != null || group.guaranteed() ? List.of()
            : group.options().stream().filter(option -> report.name().equalsIgnoreCase(option.nameEn()) && Objects
                .requireNonNullElse(option.count(), BigDecimal.ONE).compareTo(BigDecimal.valueOf(report.count())) == 0)
                .toList();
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
