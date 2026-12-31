package com.nnm.bot.warframe.plugin.persistent.curated.watch;

import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.core.messaging.constant.BotMessageConstants.CommandDisplay;
import com.nnm.bot.core.messaging.constant.BotMessageConstants;
import com.nnm.bot.core.messaging.model.RelatedCommand;
import com.nnm.bot.core.messaging.render.ButtonLayout;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandPage;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandResultStatus;
import com.nnm.bot.core.plugin.constant.CommandTemplateScene.Common;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeBountyFilterDTO;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeSubscriptionTopic.FissureMode;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeSubscriptionTopic.Mission;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeSubscriptionTopic;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeWatchErrorCode;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeGroupWatchRuleDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeSubscriptionCommandDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeSubscriptionNodeDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.vo.watch.WarframeSubscriptionUsageVO.ExampleVO;
import com.nnm.bot.warframe.persistent.curated.pojo.vo.watch.WarframeSubscriptionUsageVO;
import com.nnm.bot.warframe.persistent.curated.service.watch.WarframeSubscriptionNodeService;
import com.nnm.bot.warframe.runtime.constant.WarframeArbitrationEfficiencyGrade;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.stream.Collectors;

/** 订阅图片和按钮共用同一份选项。翻页只读取数据，按钮命令仍经插件准入和成员校验。 */
final class SubscriptionMenu {
    private static final String ANY_MISSION = "不限任务";
    private static final String ANY_GRADE = "不限评级";
    private static final String ANY_MODE = "不限模式";
    private static final String ANY_TIER = "不限纪元";
    private static final List<String> TIERS = List.of("古纪", "前纪", "中纪", "后纪", "安魂", "全能", ANY_TIER);
    /** 子菜单仅在末尾加一个空格和右尖括号。 */
    private static final String SUBMENU_LABEL = "%s 〉";

    /** 菜单不保留成员状态。 */
    private SubscriptionMenu() {}

    /** 生成主题、裂缝类别、任务和节点菜单。只有叶子按钮会提交订阅。 */
    static CommandResult choose(String alias, WarframeSubscriptionCommandDTO input,
        WarframeSubscriptionNodeService warframeSubscriptionNodeService,
        ReplyBlock.HtmlData<WarframeSubscriptionUsageVO> usage) {
        List<String> path = input.path();
        List<Choice> choices = new ArrayList<>();
        String prefix = "选择";
        if (path.isEmpty()) {
            for (WarframeSubscriptionTopic topic : WarframeSubscriptionTopic.configurableTopics().stream()
                .sorted(Comparator.comparing(SubscriptionMenu::hasSubmenu).reversed()).toList()) {
                if (topic.isWebOnly() || topic == WarframeSubscriptionTopic.OSTRONS)
                    continue;
                boolean more = hasSubmenu(topic);
                String label = topic == WarframeSubscriptionTopic.HEX_CACHES ? "补给箱" : topic.getLabel();
                String arguments = topic.getLabel();
                choices
                    .add(more ? Choice.browse(label, arguments, prefix + " " + topic.getLabel(), topic.getDescription())
                        : Choice.submit(label, arguments, topic.getDescription()));
            }
        } else if ("仲裁".equals(path.getFirst())) {
            arbitration(path, warframeSubscriptionNodeService, choices);
        } else if (path.equals(List.of("六人组箱"))) {
            for (String mission : List.of(Mission.生存.name(), Mission.歼灭.name(), "全部任务"))
                choices
                    .add(Choice.submit(mission, "六人组箱" + ("全部任务".equals(mission) ? "" : " " + mission), "只匹配六人组补给箱赏金"));
        } else {
            BusinessAssert.isTrue(
                path.size() <= 5 && path.getFirst().equals(WarframeSubscriptionTopic.FISSURES.getLabel()),
                WarframeWatchErrorCode.SUBSCRIPTION_CONDITION_INVALID);
            fissures(path, warframeSubscriptionNodeService, choices);
        }
        String section = String.join(" · ", path);
        String hint = "同一条订阅须满足全部条件。不同目标请分别订阅。";
        if (path.equals(List.of("仲裁")))
            hint = "+ 表示该级及以上。可继续选任务和地点，如「" + alias + " 仲裁 B级及以上 拦截」。";
        if (path.equals(List.of(WarframeSubscriptionTopic.FISSURES.getLabel())))
            hint =
                "完整示例「" + alias + " 裂缝 " + WarframeSubscriptionTopic.FISSURES.getExampleArguments() + "」。同一任务须满足全部条件。";
        WarframeSubscriptionUsageVO card = path.isEmpty() ? usage.data()
            : new WarframeSubscriptionUsageVO(section, hint, List.of(), List.of(), "订阅命令", "");
        return page(CommandResultStatus.INTERACTION, card, choices, input.page(), alias,
            prefix + (path.isEmpty() ? "" : " " + String.join(" ", path)), null);
    }

    /** 可继续筛选的主题排在前面，直接订阅的主题保持目录顺序。 */
    private static boolean hasSubmenu(WarframeSubscriptionTopic topic) {
        return topic.isFilterable() || topic == WarframeSubscriptionTopic.CETUS_NIGHT;
    }

    /** 同一任务可以继续选挑战或节点。已出现的组合排在前面，其他轮次只展示为候选。 */
    static CommandResult bounties(String alias, WarframeSubscriptionCommandDTO input, WarframeSubscriptionTopic topic,
        List<String> filters, List<WarframeSubscriptionNodeDTO> nodes, List<String> titles) {
        List<Choice> choices = new ArrayList<>();
        List<String> path = input.path();
        String select = "选择 " + String.join(" ", path);
        String submit = topic.getLabel();
        boolean plain = switch (topic) {
            case OSTRONS, SOLARIS, ENTRATI -> true;
            default -> false;
        };
        BusinessAssert.isTrue(path.size() <= (plain ? 1 : 3), WarframeWatchErrorCode.SUBSCRIPTION_CONDITION_INVALID);
        LinkedHashSet<String> missions = new LinkedHashSet<>();
        for (String filter : filters) {
            if (filter.contains("&"))
                missions.add(filter.substring(0, filter.indexOf('&')));
            else if (WarframeBountyFilterDTO.isMission(filter))
                missions.add(filter);
        }
        nodes.forEach(node -> missions.add(node.mission()));
        LinkedHashSet<String> objectives = new LinkedHashSet<>();
        if (path.size() == 1) {
            if (topic == WarframeSubscriptionTopic.OSTRONS)
                choices.add(Choice.submit("夜晚预告", "平原", "夜灵平原入夜前提醒"));
            choices.add(Choice.submit(plain ? "全部赏金" : "最高档歼灭", submit, topic.getDescription()));
            if (!plain) {
                for (String mission : missions)
                    choices.add(Choice.browse(mission, submit + " " + mission, select + " " + mission, "继续选目标或节点"));
                choices.add(Choice.browse(ANY_MISSION, submit, select + " " + ANY_MISSION, "只按目标或节点提醒"));
            } else {
                filters.stream().filter(filter -> !filter.contains("&")).forEach(objectives::add);
            }
        } else {
            String mission = path.get(1);
            boolean any = ANY_MISSION.equals(mission);
            BusinessAssert.isTrue(any || missions.contains(mission),
                WarframeWatchErrorCode.SUBSCRIPTION_CONDITION_INVALID);
            if (!any)
                submit += " " + mission;
            List<String> places = nodes.stream().filter(node -> any || mission.equals(node.mission()))
                .map(node -> node.name().replace(" ", "")).distinct().toList();
            if (path.size() == 3) {
                String place = path.getLast();
                BusinessAssert.isTrue(places.contains(place), WarframeWatchErrorCode.SUBSCRIPTION_CONDITION_INVALID);
                submit += " " + place;
                choices.add(Choice.submit("不限挑战", submit, "仅按已选任务和节点提醒"));
            } else {
                if (!any)
                    choices.add(Choice.submit("不限挑战", submit, "任意节点的该类任务"));
                for (String place : places)
                    choices.add(Choice.browse(place, submit + " " + place, select + " " + place, "可继续选挑战"));
            }
            for (String filter : filters) {
                int split = filter.indexOf('&');
                if (split > 0 && (any || filter.substring(0, split).equals(mission)))
                    objectives.add(filter.substring(split + 1));
                else if (any && split < 0 && !missions.contains(filter) && !places.contains(filter))
                    objectives.add(filter);
            }
        }
        if (plain || path.size() > 1)
            objectives.addAll(titles);
        for (String objective : objectives)
            choices.add(Choice.submit(objective, submit + " " + objective, "仅同一档满足所选条件时提醒"));
        String hint = "带 〉 的可继续选。选项含其他轮次的候选，也可手输目标关键词。同一档须满足全部条件。";
        WarframeSubscriptionUsageVO card =
            new WarframeSubscriptionUsageVO(String.join(" · ", path) + " · 赏金", hint, List.of(), List.of(), "可选条件", "");
        return page(CommandResultStatus.INTERACTION, card, choices, input.page(), alias, select, null);
    }

    /** 等级、任务、地点互相独立。忽略某段时只在菜单路径保留标记，不把标记写入订阅。 */
    private static void arbitration(List<String> path, WarframeSubscriptionNodeService nodeService,
        List<Choice> choices) {
        BusinessAssert.isTrue(path.size() <= 4, WarframeWatchErrorCode.SUBSCRIPTION_CONDITION_INVALID);
        String submit = "仲裁";
        String select = "选择 " + String.join(" ", path) + " ";
        List<String> grades = new ArrayList<>(List.of(ANY_GRADE));
        for (WarframeArbitrationEfficiencyGrade grade : WarframeArbitrationEfficiencyGrade.values()) {
            grades.add(grade.code() + "级");
            if (grade != WarframeArbitrationEfficiencyGrade.S)
                grades.add(grade.code() + "级及以上");
        }
        if (path.size() == 1) {
            choices.add(Choice.submit("全部仲裁", submit, "不限评级、任务与地点"));
            for (String grade : grades) {
                String label = grade.replace("级及以上", "+");
                choices.add(Choice.browse(label, ANY_GRADE.equals(grade) ? submit : submit + " " + grade,
                    select + grade, "继续选任务与地点"));
            }
            return;
        }
        String grade = path.get(1);
        BusinessAssert.isTrue(grades.contains(grade), WarframeWatchErrorCode.SUBSCRIPTION_CONDITION_INVALID);
        if (!ANY_GRADE.equals(grade))
            submit += " " + grade;
        List<WarframeSubscriptionNodeDTO> nodes =
            nodeService.nodes().stream().filter(node -> !node.railjack() && Mission.known(node.mission())).toList();
        if (path.size() == 2) {
            choices.add(Choice.submit("全部任务", submit, "不限任务和地点"));
            choices.add(Choice.browse(ANY_MISSION, submit, select + ANY_MISSION, "只选地点"));
            for (String mission : nodes.stream().map(WarframeSubscriptionNodeDTO::mission).distinct().toList())
                choices.add(Choice.browse(mission, submit + " " + mission, select + mission, "可继续选地点"));
            return;
        }
        String mission = path.get(2);
        if (!ANY_MISSION.equals(mission)) {
            submit += " " + mission;
            nodes = nodes.stream().filter(node -> mission.equals(node.mission())).toList();
            BusinessAssert.isTrue(!nodes.isEmpty(), WarframeWatchErrorCode.SUBSCRIPTION_CONDITION_INVALID);
        }
        locations(path, 3, nodes, submit, select, choices);
    }

    /** 默认特殊奖励与单项奖励共用提醒配置，保留只有英文名的奖励。 */
    static CommandResult invasions(String alias, WarframeSubscriptionCommandDTO input, List<String> rewards) {
        List<Choice> choices = new ArrayList<>();
        choices.add(Choice.submit("特殊奖励", "入侵", "匹配任一特殊奖励"));
        BusinessAssert.isTrue(input.path().size() <= 2, WarframeWatchErrorCode.SUBSCRIPTION_CONDITION_INVALID);
        List<String> names = rewards.stream().distinct().filter(name -> !name.isBlank()).toList();
        String first = input.path().size() == 2 ? input.path().getLast() : "";
        if (!first.isEmpty()) {
            BusinessAssert.isTrue(names.contains(first), WarframeWatchErrorCode.SUBSCRIPTION_CONDITION_INVALID);
            choices.clear();
            choices.add(Choice.submit("仅此奖励", "入侵 " + first, "任意一方奖励匹配"));
        }
        for (String reward : names) {
            if (first.isEmpty())
                choices.add(Choice.browse(reward, "入侵 " + reward, "选择 入侵 " + reward, "可继续指定另一项奖励"));
            else if (!reward.equals(first))
                choices.add(Choice.submit(reward, "入侵 " + first + " " + reward, "同一次入侵同时出现两项奖励"));
        }
        String hint = "也可发送「" + alias + " 入侵 物品名」。多个关键词须在同一次入侵中全部命中。";
        WarframeSubscriptionUsageVO card = new WarframeSubscriptionUsageVO("入侵", hint, List.of(), List.of(), "奖励", "");
        return page(CommandResultStatus.INTERACTION, card, choices, input.page(), alias,
            "选择 " + String.join(" ", input.path()), null);
    }

    /** 先选达标百分比，再选任意武器或指定商品。 */
    static CommandResult weapons(String alias, WarframeSubscriptionCommandDTO input, WarframeSubscriptionTopic topic,
        List<String> weapons) {
        String prefix = "选择 " + topic.getLabel();
        String submit = topic.getLabel();
        List<Choice> choices = new ArrayList<>();
        LinkedHashSet<String> thresholds =
            new LinkedHashSet<>(List.of(topic.getDefaultBonus(), "0", "50", "55", "58", "60"));
        String hint;
        if (input.path().size() == 1) {
            for (String threshold : thresholds)
                choices.add(Choice.browse("0".equals(threshold) ? "不限加成" : threshold + "%", submit + " " + threshold,
                    prefix + " " + threshold, "加成达到 " + threshold + "% 时提醒"));
            hint = "选择最低加成，或发送「" + alias + " " + submit + " " + topic.getDefaultBonus() + " 武器名」";
        } else {
            String threshold = input.path().getLast();
            BusinessAssert.isTrue(input.path().size() == 2 && thresholds.contains(threshold),
                WarframeWatchErrorCode.SUBSCRIPTION_CONDITION_INVALID);
            prefix += " " + threshold;
            submit += " " + threshold;
            choices.add(Choice.submit("任意武器", submit, "不限武器"));
            for (String weapon : weapons)
                choices.add(Choice.submit(weapon, submit + " " + weapon, "仅提醒该武器"));
            hint = "加成 ≥ " + threshold + "% · " + (weapons.isEmpty() ? "暂无武器列表，可手输名称" : "选择武器");
        }
        WarframeSubscriptionUsageVO card =
            new WarframeSubscriptionUsageVO(topic.getLabel(), hint, List.of(), List.of(), "可选条件", "");
        return page(CommandResultStatus.INTERACTION, card, choices, input.page(), alias, prefix, null);
    }

    /** 纪元只参与匹配，不限制未来可选节点。 */
    private static void fissures(List<String> path, WarframeSubscriptionNodeService warframeSubscriptionNodeService,
        List<Choice> choices) {
        String submit = "裂缝";
        String select = "选择 裂缝 ";
        if (path.size() == 1) {
            for (FissureMode mode : FissureMode.values())
                choices.add(Choice.browse(mode.name(), submit + " " + mode, select + mode, "不限纪元、任务和地点"));
            choices.add(Choice.browse(ANY_MODE, submit, select + ANY_MODE, "按纪元、任务或地点筛选"));
            choices.add(Choice.submit("全部裂缝", submit, "包含普通、钢铁及九重天"));
            return;
        }
        String mode = path.get(1);
        FissureMode category =
            Arrays.stream(FissureMode.values()).filter(item -> item.name().equals(mode)).findFirst().orElse(null);
        BusinessAssert.isTrue(category != null || ANY_MODE.equals(mode),
            WarframeWatchErrorCode.SUBSCRIPTION_CONDITION_INVALID);
        if (category != null)
            submit += " " + mode;
        select += mode + " ";
        if (path.size() == 2) {
            for (String tier : TIERS) {
                String description = ANY_TIER.equals(tier) ? "该模式全部任务" : "仅匹配" + tier + "裂缝";
                choices.add(Choice.browse(tier, ANY_TIER.equals(tier) ? submit : submit + " " + tier, select + tier,
                    description));
            }
            return;
        }
        String tier = path.get(2);
        BusinessAssert.isTrue(TIERS.contains(tier), WarframeWatchErrorCode.SUBSCRIPTION_CONDITION_INVALID);
        boolean unrestricted = ANY_TIER.equals(tier);
        if (!unrestricted)
            submit += " " + tier;
        select += tier + " ";
        List<String> missions = Arrays.stream(FissureMode.values()).filter(item -> category == null || category == item)
            .flatMap(item -> item.missions().stream()).map(Mission::name).distinct().toList();
        if (path.size() == 3) {
            for (String name : missions)
                choices.add(Choice.browse(name, submit + " " + name, select + name, "可继续选地点"));
            choices.add(Choice.browse(ANY_MISSION, submit, select + ANY_MISSION, "只选地点"));
            choices.add(Choice.submit("全部任务", submit, "不限任务、星球和节点"));
            return;
        }
        // 当前开放的节点优先，其他节点仍可订阅下一轮。只有进入地点选择时才需要展开星图。
        LinkedHashSet<WarframeSubscriptionNodeDTO> available = new LinkedHashSet<>();
        if (category != null && !unrestricted)
            available.addAll(warframeSubscriptionNodeService.activeNodes(category, tier));
        available.addAll(warframeSubscriptionNodeService.nodes());
        List<WarframeSubscriptionNodeDTO> nodes = available.stream()
            .filter(node -> category == null || node.railjack() == (category == FissureMode.九重天)).toList();
        String mission = path.get(3);
        if (!ANY_MISSION.equals(mission)) {
            BusinessAssert.isTrue(missions.contains(mission), WarframeWatchErrorCode.SUBSCRIPTION_CONDITION_INVALID);
            submit += " " + mission;
            nodes = nodes.stream().filter(node -> mission.equals(node.mission())).toList();
        }
        locations(path, 4, nodes, submit, select + mission + " ", choices);
    }

    /** 同一层选择星球或精确节点。提交节点时只使用节点名，避免把星球和节点拼成不存在的地点。 */
    private static void locations(List<String> path, int depth, List<WarframeSubscriptionNodeDTO> nodes, String submit,
        String select, List<Choice> choices) {
        if (path.size() == depth) {
            choices.add(Choice.submit("不限星球", submit, "按已选条件提醒"));
            for (String planet : nodes.stream().map(WarframeSubscriptionNodeDTO::planet).distinct().toList()) {
                String name = planet.replace(" ", "");
                choices.add(Choice.browse(planet, submit + " " + name, select + name, "该星球全部对应节点"));
            }
            return;
        }
        String planet = path.getLast();
        List<String> names = nodes.stream().filter(node -> planet.equals(node.planet().replace(" ", "")))
            .map(WarframeSubscriptionNodeDTO::name).distinct().toList();
        BusinessAssert.isTrue(!names.isEmpty(), WarframeWatchErrorCode.SUBSCRIPTION_CONDITION_INVALID);
        choices.add(Choice.submit("全部节点", submit + " " + planet, "该星球所有对应任务"));
        for (String name : names)
            choices.add(Choice.submit(name, submit + " " + name.replace(" ", ""), "仅提醒对应节点"));
    }

    /** 三种入口共用同一份列表。按钮只带可精确还原的条件，成员身份由点击时的上下文决定。 */
    static CommandResult current(CommandResultStatus status, Common scene, String title, String subject,
        List<WarframeGroupWatchRuleDTO> rules, int page, String cancelAlias) {
        List<ExampleVO> rows = new ArrayList<>();
        List<Choice> choices = new ArrayList<>();
        for (WarframeGroupWatchRuleDTO rule : rules.stream()
            .sorted(Comparator.comparing(WarframeGroupWatchRuleDTO::getId)).toList()) {
            String label = WarframeSubscriptionUsageVO.ruleLabel(rule);
            String arguments = WarframeSubscriptionCommandDTO.commandArguments(rule);
            // 卡片展示可直接输入的短命令。群内共享按钮仍按完整条件操作，点击者不能借用别人的编号。
            String example = cancelAlias.isBlank() ? "" : cancelAlias + " #" + rule.getId();
            ExampleVO row =
                new ExampleVO(label, example, rule.isNotifyEnabled() ? "提醒已开启" : "通知已暂停", rule.isNotifyEnabled());
            rows.add(row);
            if (!cancelAlias.isBlank() && arguments != null)
                choices.add(Choice.submit(label, arguments, row.description()));
        }
        String hint =
            rows.isEmpty() ? "你在本群暂无订阅。" : cancelAlias.isBlank() ? "当前未开放群聊取消命令。" : "按 #编号 或完整条件取消，仅限自己在本群的订阅。";
        WarframeSubscriptionUsageVO card =
            new WarframeSubscriptionUsageVO(title, hint, rows, List.of(), "本群订阅 · " + rows.size() + " 项", subject);
        return page(status, card, choices, page, cancelAlias, "", scene);
    }

    /** 按同行最长标签估算等宽按钮，超过行宽或列数时换行。 */
    private static List<List<Choice>> buttonRows(List<Choice> choices, int maxColumns) {
        List<List<Choice>> rows = new ArrayList<>();
        List<Choice> row = new ArrayList<>();
        int widest = 0;
        for (Choice choice : choices) {
            int width = ButtonLayout.width(choice.buttonLabel());
            if (!row.isEmpty()
                && (row.size() == maxColumns || Math.max(widest, width) * (row.size() + 1) > ButtonLayout.ROW_WIDTH)) {
                row = new ArrayList<>();
                widest = 0;
            }
            if (row.isEmpty())
                rows.add(row);
            widest = Math.max(widest, width);
            row.add(choice);
        }
        return rows;
    }

    /** 直达参数供卡片示例使用，浏览路径只进入菜单。两者都不保存触发词或成员身份。 */
    private record Choice(String label, String arguments, String description, String path) {
        /** 直接提交当前条件。 */
        static Choice submit(String label, String arguments, String description) {
            return new Choice(label, arguments, description, null);
        }

        /** 点击继续筛选，直接发送示例可立即订阅。 */
        static Choice browse(String label, String arguments, String path, String description) {
            return new Choice(label, arguments, description, path);
        }

        /** 装饰符仅供用户区分子菜单，不进入命令参数。 */
        String buttonLabel() {
            return path == null ? label : SUBMENU_LABEL.formatted(label);
        }

        /** 只有人读的卡片示例需要当前入口，真正的命令由核心在出站时组装。 */
        ExampleVO example(String alias) {
            return new ExampleVO(buttonLabel(), alias + " " + arguments, description, null);
        }
    }

    /** 长短混排导致翻页时尝试按宽度排列，行数减少才采用。取消列表始终按规则编号排序。 */
    private static CommandResult page(CommandResultStatus status, WarframeSubscriptionUsageVO card,
        List<Choice> choices, int requested, String alias, String pageArguments, Common receiptScene) {
        boolean cancel = receiptScene != null;
        int maxColumns = cancel ? 1 : BotMessageConstants.MAX_KEYBOARD_COLUMNS;
        List<List<Choice>> rows = buttonRows(choices, maxColumns);
        if (!cancel && rows.size() > BotMessageConstants.MAX_KEYBOARD_ROWS) {
            List<Choice> ordered = choices.stream()
                .sorted(Comparator.comparingInt(choice -> ButtonLayout.width(choice.buttonLabel()))).toList();
            List<List<Choice>> compact = buttonRows(ordered, maxColumns);
            if (compact.size() < rows.size())
                rows = compact;
        }
        int rowLimit = BotMessageConstants.MAX_KEYBOARD_ROWS;
        int rowsPerPage = rows.size() <= rowLimit ? rowLimit : rowLimit - 1;
        int pages = Math.max(1, Math.ceilDiv(rows.size(), rowsPerPage));
        int page = Math.min(requested, pages);
        int start = (page - 1) * rowsPerPage;
        List<List<Choice>> visibleRows = rows.subList(start, Math.min(start + rowsPerPage, rows.size()));
        // 首页展示所有主题的示例，回执保留所有个人规则，筛选页仅展示当前可选项。
        List<ExampleVO> examples = card.chatExamples().isEmpty()
            ? visibleRows.stream().flatMap(List::stream).map(choice -> choice.example(alias)).toList()
            : card.chatExamples();
        String section = pages > 1 ? card.sectionTitle() + " · " + page + "/" + pages + " 页" : card.sectionTitle();
        card = new WarframeSubscriptionUsageVO(card.title(), card.usage(), examples, card.webExamples(), section,
            card.subject());
        String fallback = card.title() + (card.subject().isBlank() ? "" : "\n" + card.subject()) + "\n" + card.usage()
            + card.chatExamples().stream().map(
                option -> "\n" + option.label() + (cancel ? "  " + option.description() : "") + "  " + option.example())
                .collect(Collectors.joining());
        List<ReplyBlock> blocks = new ArrayList<>();
        blocks.add(new ReplyBlock.HtmlData<>(cancel ? receiptScene : Common.USAGE, card, fallback));
        // 查看和回执都通过取消命令翻页，避免翻页时再次执行原来的订阅写操作。
        String target = cancel ? WarframeCommandCodes.UNSUBSCRIBE : WarframeCommandCodes.SUBSCRIBE;
        CommandDisplay display = cancel ? CommandDisplay.MENU_WITH_TRIGGER : CommandDisplay.MENU;
        for (List<Choice> row : visibleRows) {
            List<RelatedCommand> commands = new ArrayList<>(row.size());
            for (Choice choice : row) {
                String arguments = choice.path() == null ? choice.arguments() : choice.path();
                RelatedCommand.query(target, choice.buttonLabel(), display, arguments).ifPresent(commands::add);
            }
            if (!commands.isEmpty())
                blocks.add(BotPlugin.navigation(commands.size(), commands));
        }
        List<RelatedCommand> navigation = CommandPage.navigation(target, pageArguments, page, pages);
        if (!navigation.isEmpty())
            blocks.add(BotPlugin.navigation(navigation.size(), navigation));
        // 导航只占空闲行，翻页优先。由统一回复链从配置解析触发词并交给渠道呈现。
        if (navigation.isEmpty() && visibleRows.size() < BotMessageConstants.MAX_KEYBOARD_ROWS) {
            RelatedCommand related =
                cancel ? new RelatedCommand(WarframeCommandCodes.SUBSCRIBE, "添加订阅", CommandDisplay.OPTIONAL, List.of())
                    : new RelatedCommand(WarframeCommandCodes.WATCH_LIST, "我的订阅", CommandDisplay.OPTIONAL, List.of());
            blocks.add(BotPlugin.navigation(1, List.of(related)));
        }
        return new CommandResult(status, blocks, false);
    }
}
