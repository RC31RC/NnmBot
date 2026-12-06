package com.nnm.bot.warframe.runtime.service.worldstate.impl;

import cn.hutool.core.util.StrUtil;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.worldstate.DescendiaRewardGroupDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.worldstate.DescendiaRewardGroupDTO.RewardOptionDTO;
import com.nnm.bot.warframe.persistent.curated.service.worldstate.WarframeDescendiaRewardCatalogService;
import com.nnm.bot.warframe.runtime.constant.WarframeWorldStateErrorCode;
import com.nnm.bot.warframe.runtime.event.WarframeRuntimeConfirmationPublisher;
import com.nnm.bot.warframe.runtime.mapper.worldstate.WarframeWorldStateProjector;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.DescendiaRewardSelectionDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateCommandVO;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeDescendiaService;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeWorldStateService;
import jakarta.annotation.Resource;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;
import org.springframework.stereotype.Service;

import static com.nnm.bot.warframe.runtime.service.worldstate.impl.WarframeWorldStateProjectionFields.toStringKeys;

/** 单 JVM 内按官方周次保存人工确认，与刷新快照独立更新并共用同一周次身份。 */
@Service
public class WarframeDescendiaServiceImpl implements WarframeDescendiaService {
    /** 楼层到官方掉落池的静态资料。 */
    @Resource
    private WarframeDescendiaRewardCatalogService warframeDescendiaRewardCatalogService;

    /** 保存前重新校验当前有效的周次。 */
    @Resource
    private WarframeWorldStateService worldState;

    /** 广播人工确认，使其他实例同步当前周的内存投影。 */
    @Resource
    private WarframeRuntimeConfirmationPublisher confirmationPublisher;

    private static final String NORMAL = "normal";
    private static final String STEEL_PATH = "steelPath";
    private final Map<Floor, String> selections = new LinkedHashMap<>();
    /** 保护本实例当前周次的人工确认快照。 */
    private final ReentrantLock selectionLock = new ReentrantLock();
    private String selectedWeek;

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
        Map<Floor, String> confirmed = confirmed(weekKey);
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
                attach(entry, "normalReward", new Floor(index.intValue(), NORMAL), groups, confirmed);
                attach(entry, "steelPathReward", new Floor(index.intValue(), STEEL_PATH), groups, confirmed);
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
        Map<?, ?> current = activeWeek(worldState.getCurrentState());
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
        save(week, new Floor(selection.floor(), selection.difficulty()), selection.optionKey());
        confirmationPublisher.publishDescendiaSelection(selection);
    }

    /**
     * 应用远端选项。
     *
     * @param selection 选项
     */
    @Override
    public void applyRemoteSelection(DescendiaRewardSelectionDTO selection) {
        if (selection == null || selection.floor() == null
            || !(NORMAL.equals(selection.difficulty()) || STEEL_PATH.equals(selection.difficulty())))
            return;
        Map<?, ?> current = activeWeek(worldState.getCurrentState());
        String week = current == null ? null : key(current);
        if (week == null || !week.equals(selection.week()))
            return;
        DescendiaRewardGroupDTO group = warframeDescendiaRewardCatalogService.findAll().stream()
            .filter(item -> item.floor() == selection.floor() && item.difficulty().equals(selection.difficulty()))
            .findFirst().orElse(null);
        boolean valid = rows(current.get("challenges")).stream()
            .anyMatch(item -> item.get("index") instanceof Number index && index.intValue() == selection.floor())
            && group != null && !group.guaranteed() && (selection.optionKey() == null
                || group.options().stream().anyMatch(option -> optionKey(option).equals(selection.optionKey())));
        if (valid)
            save(week, new Floor(selection.floor(), selection.difficulty()), selection.optionKey());
    }

    /**
     * 保存Warframe沉沦之地。
     *
     * @param week {@code week}
     * @param floor 楼层
     * @param option 选项
     */
    private void save(String week, Floor floor, String option) {
        selectionLock.lock();
        try {
            Map<?, ?> current = activeWeek(worldState.getCurrentState());
            BusinessAssert.isTrue(current != null && week.equals(key(current)),
                WarframeWorldStateErrorCode.DESCENDIA_WEEK_CHANGED);
            if (!week.equals(selectedWeek)) {
                selections.clear();
                selectedWeek = week;
            }
            if (option == null)
                selections.remove(floor);
            else
                selections.put(floor, option);
        } finally {
            selectionLock.unlock();
        }
    }

    /**
     * 返回{@code confirmed}。
     *
     * @param week {@code week}
     * @return 按键组织的字符串映射
     */
    private Map<Floor, String> confirmed(String week) {
        selectionLock.lock();
        try {
            return week != null && week.equals(selectedWeek) ? Map.copyOf(selections) : Map.of();
        } finally {
            selectionLock.unlock();
        }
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
     * @param confirmed {@code confirmed}
     */
    private static void attach(Map<String, Object> challenge, String field, Floor floor,
        Map<Floor, DescendiaRewardGroupDTO> groups, Map<Floor, String> confirmed) {
        DescendiaRewardGroupDTO group = groups.get(floor);
        if (group == null)
            return;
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
            linkedHashMap.put("confirmed", !group.guaranteed() && identity.equals(confirmed.get(floor)));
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
