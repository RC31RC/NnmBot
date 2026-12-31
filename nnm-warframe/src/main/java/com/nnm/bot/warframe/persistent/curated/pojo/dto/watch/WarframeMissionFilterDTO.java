package com.nnm.bot.warframe.persistent.curated.pojo.dto.watch;

import com.nnm.bot.warframe.persistent.curated.constant.WarframeSubscriptionTopic;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeSubscriptionTopic.FissureMode;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeSubscriptionTopic.Mission;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** 一组裂缝或仲裁条件。任务取完整名称，地点只在同一节点的连续展示文字中匹配。 */
public record WarframeMissionFilterDTO(FissureMode mode, String tier, String mission, String location) {
    private static final List<String> MISSIONS = Arrays.stream(Mission.values()).map(Enum::name)
        .sorted(Comparator.comparingInt(String::length).reversed()).toList();

    /** 读取紧凑条件，支持地点在任务前后。优先识别移动防御等长词，防止只匹配末尾的防御。 */
    public static WarframeMissionFilterDTO parse(String group, boolean fissure) {
        String remaining = compact(group);
        FissureMode mode = null;
        String tier = "";
        if (fissure) {
            for (FissureMode option : FissureMode.values()) {
                if (remaining.startsWith(option.name())) {
                    mode = option;
                    remaining = remaining.substring(option.name().length());
                    break;
                }
            }
            for (String option : WarframeSubscriptionTopic.FISSURE_TIERS.keySet()) {
                if (remaining.contains(option)) {
                    tier = option;
                    remaining = remaining.replace(option, "");
                    break;
                }
            }
        }
        for (String mission : MISSIONS) {
            if (remaining.startsWith(mission))
                return new WarframeMissionFilterDTO(mode, tier, mission, remaining.substring(mission.length()));
            if (remaining.endsWith(mission))
                return new WarframeMissionFilterDTO(mode, tier, mission,
                    remaining.substring(0, remaining.length() - mission.length()));
        }
        return new WarframeMissionFilterDTO(mode, tier, "", remaining);
    }

    /** 创建时的星图和提醒时的实际事件使用相同的任务与位置判定。 */
    public boolean matchesNode(String missionType, String planet, String node) {
        String actual = compact(missionType);
        if (!mission.isEmpty() && !mission.equals(actual))
            return false;
        if (location.isEmpty() || mission.isEmpty() && location.equals(actual))
            return true;
        String system = compact(planet);
        String name = compact(node);
        return name.contains(location) || system.contains(location)
            || !system.isEmpty() && location.startsWith(system) && name.equals(location.substring(system.length()));
    }

    /** 中英文节点统一忽略排版空格和大小写。 */
    private static String compact(String value) {
        return Objects.toString(value, "").replace(" ", "").toLowerCase(Locale.ROOT);
    }
}
