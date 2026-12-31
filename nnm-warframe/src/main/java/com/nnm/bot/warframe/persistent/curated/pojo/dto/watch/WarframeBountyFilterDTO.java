package com.nnm.bot.warframe.persistent.curated.pojo.dto.watch;

import com.nnm.bot.warframe.persistent.curated.constant.WarframeSubscriptionTopic;
import java.util.Arrays;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/** 同一档赏金可筛选的玩家可读字段。原始路径、奖励和整轮其他档位永不参与匹配。 */
public record WarframeBountyFilterDTO(String mission, String node, String title, String description) {
    private static final Pattern SPACES = Pattern.compile("(?U)\\s+");

    /** 统一目录与动态快照的数字间距和英文大小写。 */
    public WarframeBountyFilterDTO {
        mission = normalize(mission);
        node = normalize(node);
        title = normalize(title);
        description = normalize(description);
    }

    /** 一档赏金必须命中全部条件。 */
    public boolean matchesGroup(String group) {
        return Arrays.stream(group.split("&", -1)).allMatch(this::matchesTerm);
    }

    /** 完整类型词不匹配挑战说明中的同名词，例如移动防御不能触发防御。 */
    public boolean matchesTerm(String term) {
        if (term.isBlank())
            return false;
        String keyword = normalize(term);
        if (keyword.isEmpty())
            return false;
        if (!mission.isEmpty() && isMission(keyword))
            return mission.equals(keyword);
        return mission.equals(keyword) || node.contains(keyword) || matchesText(title, keyword)
            || matchesText(description, keyword);
    }

    /** 允许玩家略写量词和助词，例如“唤醒休眠天使”。只压缩原文，不删用户指定的数字和动词。 */
    private static boolean matchesText(String text, String keyword) {
        if (text.contains(keyword))
            return true;
        return text.replace("一个", "").contains(keyword) || text.replace("的", "").contains(keyword)
            || text.replace("一个", "").replace("的", "").contains(keyword);
    }

    /** 赏金还有裂缝菜单以外的任务类型。 */
    public static boolean isMission(String term) {
        return WarframeSubscriptionTopic.Mission.known(term) || "刺杀".equals(term) || "元素转换".equals(term);
    }

    /** 保留官方展示用词，忽略排版空白。 */
    private static String normalize(String text) {
        String label = Objects.toString(text, "").strip();
        return label.startsWith("/") ? "" : SPACES.matcher(label).replaceAll("").toLowerCase(Locale.ROOT);
    }
}
