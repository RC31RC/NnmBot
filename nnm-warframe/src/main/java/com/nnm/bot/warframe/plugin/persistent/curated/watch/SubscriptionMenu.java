package com.nnm.bot.warframe.plugin.persistent.curated.watch;

import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.core.messaging.model.BotMarkdownMessage;
import com.nnm.bot.core.messaging.model.BotMarkdownMessage.Button;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.constant.CommandTemplateScene.Common;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeSubscriptionTopic;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeSubscriptionTopic.FissureMode;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeSubscriptionTopic.Mission;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeWatchErrorCode;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeGroupWatchRuleDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeSubscriptionCommandDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeSubscriptionNodeDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.vo.watch.WarframeSubscriptionUsageVO;
import com.nnm.bot.warframe.persistent.curated.pojo.vo.watch.WarframeSubscriptionUsageVO.ExampleVO;
import com.nnm.bot.warframe.persistent.curated.service.watch.WarframeSubscriptionNodeService;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeArbitrationEfficiencyGrade;
import java.util.LinkedHashSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/** 订阅图片和按钮共用同一份选项。翻页只读取数据，按钮命令仍经插件准入和成员校验。 */
final class SubscriptionMenu {
    private static final String ANY_TIER = "不限纪元";
    private static final List<String> TIERS = List.of("古纪", "前纪", "中纪", "后纪", "安魂", "全能", ANY_TIER);
    private static final int MAX_ROWS = 5;
    /** 子菜单仅在末尾加一个空格和右尖括号。 */
    private static final String SUBMENU_LABEL = "%s 〉";
    /** 按约 20 个汉字的可用宽度估算，半角为一个单位，按钮内边距和间隔另计。 */
    private static final int ROW_WIDTH = 40;
    private static final int BUTTON_PADDING = 4;
    private static final int MAX_LABEL_LENGTH = 80;

    /** 菜单不保留成员状态。 */
    private SubscriptionMenu() {}

    /** 生成主题、裂缝类别、任务和节点菜单。只有叶子按钮会提交订阅。 */
    static CommandResult choose(String alias, WarframeSubscriptionCommandDTO input,
        WarframeSubscriptionNodeService warframeSubscriptionNodeService,
        ReplyBlock.HtmlData<WarframeSubscriptionUsageVO> usage) {
        List<String> path = input.path();
        List<ExampleVO> choices = new ArrayList<>();
        String prefix = alias + " 选择";
        if (path.isEmpty()) {
            for (WarframeSubscriptionTopic topic : WarframeSubscriptionTopic.configurableTopics().stream()
                .sorted(Comparator.comparing(SubscriptionMenu::hasSubmenu).reversed()).toList()) {
                if (topic.isWebOnly() || topic == WarframeSubscriptionTopic.OSTRONS)
                    continue;
                boolean more = hasSubmenu(topic);
                choices.add(new ExampleVO(
                    more ? SUBMENU_LABEL.formatted(
                        topic == WarframeSubscriptionTopic.HEX_CACHES ? "补给箱" : topic.getLabel()) : topic.getLabel(),
                    (more ? prefix : alias) + " " + topic.getLabel(), topic.getDescription()));
            }
        } else if (path.equals(List.of("仲裁"))) {
            choices.add(new ExampleVO("全部仲裁", alias + " 仲裁", "不限评级"));
            for (WarframeArbitrationEfficiencyGrade grade : WarframeArbitrationEfficiencyGrade.values()) {
                String label = grade.code() + "级";
                choices.add(new ExampleVO(label, alias + " 仲裁 " + label, "仅提醒该评级"));
                if (grade != WarframeArbitrationEfficiencyGrade.A)
                    choices.add(new ExampleVO(label + "以上", alias + " 仲裁 " + label + "及以上", "包含该评级"));
            }
        } else if (path.equals(List.of("六人组箱"))) {
            for (String mission : List.of(Mission.生存.name(), Mission.歼灭.name(), "全部任务"))
                choices.add(new ExampleVO(mission, alias + " 六人组箱" + ("全部任务".equals(mission) ? "" : " " + mission),
                    "只匹配六人组补给箱赏金"));
        } else {
            BusinessAssert.isTrue(path.size() <= 5 && path.getFirst().equals("裂缝"),
                WarframeWatchErrorCode.SUBSCRIPTION_CONDITION_INVALID);
            fissures(alias, path, warframeSubscriptionNodeService, choices);
        }
        String section = String.join(" · ", path);
        String hint = path.isEmpty() ? "带 〉 的主题可继续筛选" : section + " · 请选择";
        if (path.size() >= 3 && !ANY_TIER.equals(path.get(2)))
            hint = section + " · " + (choices.size() == 1 && path.size() < 5 ? "本轮暂无可细分节点" : "本轮节点");
        WarframeSubscriptionUsageVO card = path.isEmpty() ? usage.data()
            : new WarframeSubscriptionUsageVO(section, "点击下方按钮，或发送对应命令。", choices, List.of(), "可选条件");
        return page(card, choices, input.page(), prefix + (path.isEmpty() ? "" : " " + String.join(" ", path)), hint,
            false, 5);
    }

    /** 可继续筛选的主题排在前面，直接订阅的主题保持目录顺序。 */
    private static boolean hasSubmenu(WarframeSubscriptionTopic topic) {
        return topic.isFilterable() || topic == WarframeSubscriptionTopic.CETUS_NIGHT;
    }

    /** 平原夜晚和地球赏金分开提交，其他集团保留各自的默认规则。 */
    static CommandResult bounties(String alias, WarframeSubscriptionCommandDTO input, WarframeSubscriptionTopic topic,
        List<String> filters) {
        List<ExampleVO> choices = new ArrayList<>();
        if (topic == WarframeSubscriptionTopic.OSTRONS)
            choices.add(new ExampleVO("夜晚预告", alias + " 平原", "夜灵平原入夜前提醒"));
        String submit = alias + " " + topic.getLabel();
        String defaultLabel = switch (topic) {
            case OSTRONS, SOLARIS, ENTRATI -> "全部赏金";
            default -> "最高档歼灭";
        };
        choices.add(new ExampleVO(defaultLabel, submit, topic.getDescription()));
        for (String filter : filters)
            choices.add(new ExampleVO(filter, submit + " " + filter, "匹配该条件时提醒"));
        String hint = filters.isEmpty() ? "当前暂无可选赏金条件，可手动输入任务名" : "可选本轮条件，后续轮次命中也会提醒";
        String title = input.path().getFirst() + " · 赏金";
        WarframeSubscriptionUsageVO card = new WarframeSubscriptionUsageVO(title, hint, choices, List.of(), "可选条件");
        return page(card, choices, input.page(), alias + " 选择 " + input.path().getFirst(), hint, false, 5);
    }

    /** 默认特殊奖励与单项奖励共用提醒配置，避免中英文重复按钮。 */
    static CommandResult invasions(String alias, WarframeSubscriptionCommandDTO input, List<String> rewards) {
        List<ExampleVO> choices = new ArrayList<>();
        choices.add(new ExampleVO("特殊奖励", alias + " 入侵", "匹配任一特殊奖励"));
        for (String reward : rewards.stream().distinct().toList()) {
            if (reward.codePoints().anyMatch(code -> Character.UnicodeScript.of(code) == Character.UnicodeScript.HAN))
                choices.add(new ExampleVO(reward, alias + " 入侵 " + reward, "匹配进攻方或防守方奖励"));
        }
        String hint = "也可发送「" + alias + " 入侵 物品名」";
        WarframeSubscriptionUsageVO card = new WarframeSubscriptionUsageVO("入侵", hint, choices, List.of(), "奖励");
        return page(card, choices, input.page(), alias + " 选择 入侵", hint, false, 5);
    }

    /** 先选达标百分比，再选任意武器或指定商品。 */
    static CommandResult weapons(String alias, WarframeSubscriptionCommandDTO input, WarframeSubscriptionTopic topic,
        List<String> weapons) {
        String prefix = alias + " 选择 " + topic.getLabel();
        String submit = alias + " " + topic.getLabel();
        List<ExampleVO> choices = new ArrayList<>();
        LinkedHashSet<String> thresholds =
            new LinkedHashSet<>(List.of(topic.getDefaultBonus(), "50", "55", "58", "60"));
        String hint;
        if (input.path().size() == 1) {
            for (String threshold : thresholds)
                choices.add(new ExampleVO(SUBMENU_LABEL.formatted(threshold + "%"), prefix + " " + threshold,
                    "加成达到 " + threshold + "% 时提醒"));
            hint = "选择最低加成，或发送「" + submit + " " + topic.getDefaultBonus() + " 武器名」";
        } else {
            String threshold = input.path().getLast();
            BusinessAssert.isTrue(input.path().size() == 2 && thresholds.contains(threshold),
                WarframeWatchErrorCode.SUBSCRIPTION_CONDITION_INVALID);
            prefix += " " + threshold;
            submit += " " + threshold;
            choices.add(new ExampleVO("任意武器", submit, "不限武器"));
            for (String weapon : weapons)
                choices.add(new ExampleVO(weapon, submit + " " + weapon, "仅提醒该武器"));
            hint = "加成 ≥ " + threshold + "% · " + (weapons.isEmpty() ? "暂无武器列表，可手输名称" : "选择武器");
        }
        WarframeSubscriptionUsageVO card =
            new WarframeSubscriptionUsageVO(topic.getLabel(), hint, choices, List.of(), "可选条件");
        return page(card, choices, input.page(), prefix, hint, false, 5);
    }

    /** 纪元限定当前可选节点，最终规则仍按后续每次世界状态匹配。 */
    private static void fissures(String alias, List<String> path,
        WarframeSubscriptionNodeService warframeSubscriptionNodeService, List<ExampleVO> choices) {
        String submit = alias + " 裂缝";
        String select = alias + " 选择 裂缝 ";
        if (path.size() == 1) {
            for (FissureMode mode : FissureMode.values())
                choices.add(new ExampleVO(SUBMENU_LABEL.formatted(mode.name()), select + mode, "继续选纪元"));
            choices.add(new ExampleVO("全部裂缝", submit, "包含普通、钢铁及九重天"));
            return;
        }
        String mode = path.get(1);
        FissureMode category = BusinessAssert.notNull(
            Arrays.stream(FissureMode.values()).filter(item -> item.name().equals(mode)).findFirst().orElse(null),
            WarframeWatchErrorCode.SUBSCRIPTION_CONDITION_INVALID);
        submit += " " + mode;
        select += mode + " ";
        if (path.size() == 2) {
            for (String tier : TIERS)
                choices.add(new ExampleVO(SUBMENU_LABEL.formatted(tier), select + tier,
                    ANY_TIER.equals(tier) ? "浏览完整星图" : "按本轮纪元筛选，古纪含安魂和全能"));
            return;
        }
        String tier = path.get(2);
        BusinessAssert.isTrue(TIERS.contains(tier), WarframeWatchErrorCode.SUBSCRIPTION_CONDITION_INVALID);
        boolean unrestricted = ANY_TIER.equals(tier);
        if (!unrestricted)
            submit += " " + tier;
        select += tier + " ";
        List<WarframeSubscriptionNodeDTO> nodes = unrestricted ? warframeSubscriptionNodeService.nodes()
            : warframeSubscriptionNodeService.activeNodes(category, tier);
        List<WarframeSubscriptionNodeDTO> matching =
            nodes.stream().filter(node -> node.railjack() == (category == FissureMode.九重天)).toList();
        List<String> missions = unrestricted ? category.missions().stream().map(Mission::name).toList()
            : matching.stream().map(WarframeSubscriptionNodeDTO::mission).distinct().toList();
        if (path.size() == 3) {
            for (String mission : missions)
                choices.add(new ExampleVO(SUBMENU_LABEL.formatted(mission), select + mission, "继续选星球"));
            choices.add(new ExampleVO("全部任务", submit, "不限任务、星球和节点"));
            return;
        }
        String mission = path.get(3);
        BusinessAssert.isTrue(missions.contains(mission), WarframeWatchErrorCode.SUBSCRIPTION_CONDITION_INVALID);
        select += mission + " ";
        submit += " " + mission;
        matching = matching.stream().filter(node -> mission.equals(node.mission())).toList();
        if (path.size() == 4) {
            choices.add(new ExampleVO("不限星球", submit, "该类别下的所有" + mission + "裂缝"));
            for (String planet : matching.stream().map(WarframeSubscriptionNodeDTO::planet).distinct().toList())
                choices.add(new ExampleVO(SUBMENU_LABEL.formatted(planet), select + planet.replace(" ", ""), "继续选择节点"));
            return;
        }
        String planet = path.getLast();
        matching = matching.stream().filter(node -> planet.equals(node.planet().replace(" ", ""))).toList();
        BusinessAssert.isTrue(!matching.isEmpty(), WarframeWatchErrorCode.SUBSCRIPTION_CONDITION_INVALID);
        choices.add(new ExampleVO("全星球", submit + " " + planet, "该星球所有对应任务"));
        for (WarframeSubscriptionNodeDTO node : matching)
            choices.add(new ExampleVO(node.name(), submit + " " + node.name().replace(" ", ""), "仅在该节点出现对应裂缝时提醒"));
    }

    /** 回执始终列出本群本人所有启用项，取消按钮按主键定位，避免按序号误删。 */
    static CommandResult current(String title, List<WarframeGroupWatchRuleDTO> rules, int page, String cancelAlias) {
        List<ExampleVO> rows = rules.stream().sorted(Comparator.comparing(WarframeGroupWatchRuleDTO::getId))
            .map(rule -> new ExampleVO(label(rule), cancelAlias + " #" + rule.getId(),
                rule.isNotifyEnabled() ? "提醒已开启" : "通知已暂停"))
            .toList();
        String hint = rows.isEmpty() ? "本群暂无启用的订阅。发送「订阅」添加，发送「取消订阅」查看并取消。"
            : "点击按钮只取消对应的一项，也可发送「" + cancelAlias + " 主题 [原条件]」，例如「" + cancelAlias + " 六人组箱 生存」。";
        WarframeSubscriptionUsageVO card =
            new WarframeSubscriptionUsageVO(title, hint, rows, List.of(), "本群我的订阅 · " + rows.size() + " 项");
        return page(card, rows, page, cancelAlias, "点击取消对应订阅", true, 2);
    }

    /** 将规则翻译为玩家可读条件，区分默认筛选、单级和最低评级。 */
    static String label(WarframeGroupWatchRuleDTO rule) {
        WarframeSubscriptionTopic topic = WarframeSubscriptionTopic.find(rule.getWatchType());
        String name = topic == null ? rule.getWatchType() : topic.getNotificationLabel();
        String condition = WarframeSubscriptionUsageVO.condition(rule);
        return condition.isBlank() ? name : name + " · " + condition;
    }

    /** 半角字符和分隔符按一个单位计算。 */
    private static int labelWidth(String label) {
        return label.codePoints().map(code -> code < 128 || code == '·' ? 1 : 2).sum();
    }

    /** 按同行最长标签估算等宽按钮，超过行宽或列数时换行。 */
    private static List<List<ExampleVO>> buttonRows(List<ExampleVO> choices, boolean cancel, int maxColumns) {
        List<List<ExampleVO>> rows = new ArrayList<>();
        List<ExampleVO> row = new ArrayList<>();
        int widest = 0;
        for (ExampleVO choice : choices) {
            String label = (cancel ? "取消 · " : "") + choice.label();
            if (label.length() > MAX_LABEL_LENGTH) {
                String suffix = cancel ? "… " + choice.example().substring(choice.example().lastIndexOf(' ') + 1) : "…";
                label = label.substring(0, MAX_LABEL_LENGTH - suffix.length()) + suffix;
            }
            int width = BUTTON_PADDING + labelWidth(label);
            if (!row.isEmpty()
                && (row.size() == maxColumns || Math.max(widest, width) * (row.size() + 1) > ROW_WIDTH)) {
                row = new ArrayList<>();
                widest = 0;
            }
            if (row.isEmpty())
                rows.add(row);
            widest = Math.max(widest, width);
            row.add(
                label.equals(choice.label()) ? choice : new ExampleVO(label, choice.example(), choice.description()));
        }
        return rows;
    }

    /** 长短混排导致翻页时尝试按宽度排列，行数减少才采用。取消列表始终按规则编号排序。 */
    private static CommandResult page(WarframeSubscriptionUsageVO card, List<ExampleVO> choices, int requested,
        String prefix, String hint, boolean cancel, int maxColumns) {
        List<List<ExampleVO>> rows = buttonRows(choices, cancel, maxColumns);
        if (!cancel && rows.size() > MAX_ROWS) {
            List<ExampleVO> ordered =
                choices.stream().sorted(Comparator.comparingInt(choice -> labelWidth(choice.label()))).toList();
            List<List<ExampleVO>> compact = buttonRows(ordered, false, maxColumns);
            if (compact.size() < rows.size())
                rows = compact;
        }
        int rowsPerPage = rows.size() <= MAX_ROWS ? MAX_ROWS : MAX_ROWS - 1;
        int pages = Math.max(1, Math.ceilDiv(rows.size(), rowsPerPage));
        int page = Math.min(requested, pages);
        int start = (page - 1) * rowsPerPage;
        List<List<ExampleVO>> visibleRows = rows.subList(start, Math.min(start + rowsPerPage, rows.size()));
        if (!cancel && !prefix.endsWith(" 选择")) {
            List<ExampleVO> visible = visibleRows.stream().flatMap(List::stream).toList();
            card = new WarframeSubscriptionUsageVO(card.title(), card.usage(), visible, List.of(), card.sectionTitle());
        }
        String fallback = card.title() + "\n" + card.usage() + card.chatExamples().stream()
            .map(option -> "\n" + option.label() + "  " + option.example()).collect(Collectors.joining());
        List<ReplyBlock> blocks = new ArrayList<>();
        blocks.add(new ReplyBlock.HtmlData<>(Common.USAGE, card, fallback));
        List<Button> buttons = new ArrayList<>();
        for (int index = 0; index < visibleRows.size(); index++) {
            for (ExampleVO choice : visibleRows.get(index))
                buttons.add(new Button(choice.label(), choice.example(), false, index));
        }
        int navigationRow = visibleRows.size();
        if (page > 1)
            buttons.add(new Button("上一页", prefix + " 第" + (page - 1) + "页", false, navigationRow));
        if (page < pages)
            buttons.add(new Button("下一页", prefix + " 第" + (page + 1) + "页", false, navigationRow));
        if (!buttons.isEmpty()) {
            String prompt = pages > 1 ? hint + "  " + page + "/" + pages : hint;
            blocks.add(new ReplyBlock.Markdown(BotMarkdownMessage.content(prompt).withButtons(buttons), prompt));
        }
        return CommandResult.of(blocks);
    }
}
