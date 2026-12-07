package com.nnm.bot.warframe.plugin.runtime.arbitration;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.RelatedCommand;
import com.nnm.bot.core.plugin.api.RelatedParameter;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.constant.CommandPresentationConstants.ParameterType;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeArbitrationEfficiencyGrade;
import com.nnm.bot.warframe.runtime.constant.ArbitrationConstants.QueryType;
import com.nnm.bot.warframe.runtime.constant.WarframeArbitrationErrorCode;
import com.nnm.bot.warframe.runtime.pojo.dto.arbitration.ArbitrationScheduleDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.arbitration.ArbitrationScheduleEntryDTO;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 按参数展示仲裁概览，或查询日期、评级、任务和地点的交集。 */
@BotPluginCommand(code = WarframeCommandCodes.ARBITRATION, matchType = MatchType.PREFIX)
public class ArbitrationPlugin extends AbstractArbitrationCommandPlugin {

    private static final Pattern GRADE = Pattern.compile("(?i)([A-F])(?:级)?(及以上|[+＋])?");
    private static final int MAX_UNDATED_MATCHES = 24;
    private static final RelatedParameter DAY = new RelatedParameter("day", ParameterType.TEXT, 2);

    /** {@inheritDoc} 无参时直接处理概览，有参时在同一份快照中筛选。 */
    @Override
    public CommandResult handle(CommandInvocation invocation, Void parsed) {
        String arguments = CharSequenceUtil.trimToEmpty(invocation.arguments());
        if (arguments.isEmpty())
            return view();
        List<String> terms = new ArrayList<>(List.of(arguments.replaceAll("(?i)([A-F])\\s*级\\s*(及以上)?",
            "$1级$2 ").strip().split("[\\s　]+")));
        boolean today = terms.removeIf("今天"::equals);
        boolean tomorrow = terms.removeIf("明天"::equals);
        BusinessAssert.isTrue(!(today && tomorrow), WarframeArbitrationErrorCode.COMMAND_DAY_CONFLICT);
        QueryType query = today ? QueryType.TODAY : tomorrow ? QueryType.TOMORROW : QueryType.COMMAND_TIMELINE;
        ArbitrationScheduleDTO schedule = arbitrationService.query(query);
        List<Map<String, Object>> rows = schedule.entries().stream()
            .filter(entry -> terms.stream().allMatch(term -> matches(entry, term)))
            .limit(today || tomorrow ? Long.MAX_VALUE : MAX_UNDATED_MATCHES)
            .map(entry -> row(entry, schedule.evaluatedAt(), null, null)).toList();
        String emptyNotice = rows.isEmpty() ? " 已收录排期中没有符合全部筛选条件的任务。" : "";
        return result(schedule, rows, " 筛选：" + arguments + "。" + emptyNotice);
    }

    /**
     * @return 同一快照的当前、下一场、下一场高效任务，也供图片预热调用
     */
    public CommandResult view() {
        ArbitrationScheduleDTO schedule = arbitrationService.query(QueryType.COMMAND_TIMELINE);
        Instant now = schedule.evaluatedAt();
        List<ArbitrationScheduleEntryDTO> upcoming = schedule.entries().stream()
            .filter(entry -> entry.activation().isAfter(now)).toList();
        ArbitrationScheduleEntryDTO current = schedule.entries().stream()
            .filter(entry -> !entry.activation().isAfter(now) && entry.expiry().isAfter(now)).findFirst().orElse(null);
        ArbitrationScheduleEntryDTO next = upcoming.isEmpty() ? null : upcoming.getFirst();
        ArbitrationScheduleEntryDTO efficient = upcoming.stream()
            .filter(ArbitrationPlugin::isEfficient).findFirst().orElse(null);
        CommandResult overview = result(schedule, List.of(
            row(current, now, "当前仲裁", current == null ? null : "剩余 " + duration(now, current.expiry())),
            row(next, now, "下个仲裁", next == null ? null : duration(now, next.activation()) + "后开始"),
            row(efficient, now, "下个高效", efficient == null ? null : duration(now, efficient.activation()) + "后开始")),
            "");
        List<ReplyBlock> blocks = new ArrayList<>(overview.blocks());
        blocks.add(navigation(List.of(
            new RelatedCommand(WarframeCommandCodes.ARBITRATION, "今天", List.of(new RelatedCommand.Argument(DAY, "今天"))),
            new RelatedCommand(WarframeCommandCodes.ARBITRATION, "明天", List.of(new RelatedCommand.Argument(DAY, "明天"))),
            new RelatedCommand(WarframeCommandCodes.EFFICIENT_ARBITRATION, "高效仲裁", List.of()))));
        return CommandResult.of(blocks);
    }

    /**
     * @param entry 已解析的仲裁任务
     * @param term 评级条件或任务、星球、节点关键词
     * @return 此任务是否满足一项条件
     */
    private boolean matches(ArbitrationScheduleEntryDTO entry, String term) {
        Matcher gradeFilter = GRADE.matcher(term);
        if (gradeFilter.matches()) {
            WarframeArbitrationEfficiencyGrade expected = WarframeArbitrationEfficiencyGrade.find(gradeFilter.group(1));
            WarframeArbitrationEfficiencyGrade actual = WarframeArbitrationEfficiencyGrade.find(entry.efficiencyGrade());
            return gradeFilter.group(2) == null ? actual == expected
                : actual != null && actual.stars() >= expected.stars();
        }
        return CharSequenceUtil.containsIgnoreCase(entry.missionType(), term)
            || CharSequenceUtil.containsIgnoreCase(entry.planet(), term)
            || CharSequenceUtil.containsIgnoreCase(entry.node(), term)
            || CharSequenceUtil.containsIgnoreCase(entry.enemy(), term);
    }

    /**
     * @param now 查询时刻
     * @param deadline 倒计时终点
     * @return 适合仲裁概览的倒计时
     */
    private String duration(Instant now, Instant deadline) {
        Duration duration = Duration.between(now, deadline);
        if (duration.toDays() > 0)
            return "%d天%d小时%d分".formatted(duration.toDays(), duration.toHoursPart(), duration.toMinutesPart());
        if (duration.toHours() > 0)
            return "%d小时%d分".formatted(duration.toHours(), duration.toMinutesPart());
        return "%d分%02d秒".formatted(duration.toMinutesPart(), duration.toSecondsPart());
    }
}
