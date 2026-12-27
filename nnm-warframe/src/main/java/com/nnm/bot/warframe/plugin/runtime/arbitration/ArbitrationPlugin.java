package com.nnm.bot.warframe.plugin.runtime.arbitration;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.core.messaging.constant.BotMessageConstants.CommandDisplay;
import com.nnm.bot.core.messaging.model.RelatedCommand;
import com.nnm.bot.core.messaging.model.RelatedParameter;
import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.constant.CommandPresentationConstants.ParameterType;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.runtime.constant.WarframeArbitrationEfficiencyGrade;
import com.nnm.bot.warframe.runtime.constant.ArbitrationConstants.QueryType;
import com.nnm.bot.warframe.runtime.pojo.dto.arbitration.ArbitrationScheduleDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.arbitration.ArbitrationScheduleEntryDTO;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.nnm.bot.warframe.runtime.mapper.WarframeTimeDisplay.commandCountdown;

/** 按参数展示仲裁概览，或查询日期、评级、任务和地点的交集。 */
@BotPluginCommand(code = WarframeCommandCodes.ARBITRATION, matchType = MatchType.PREFIX)
public class ArbitrationPlugin extends AbstractArbitrationCommandPlugin {

    private static final Pattern GRADE = Pattern.compile("(?i)([A-FS])(?:级)?(及以上|[+＋])?");
    private static final Pattern SPACED_GRADE = Pattern.compile("(?iU)([A-FS])\\s*级\\s*(及以上)?");
    private static final Pattern FILTER_SEPARATOR = Pattern.compile("(?U)\\s+");
    private static final int MAX_UNDATED_MATCHES = 24;
    private static final RelatedParameter DAY = new RelatedParameter("day", ParameterType.TEXT, 2);

    /** {@inheritDoc} */
    @Override
    public String resultUsage(CommandInvocation invocation) {
        return filterUsage(invocation.matchedAlias());
    }

    /** 仲裁命令的筛选说明。 */
    public static String filterUsage(String alias) {
        return "「%1$s 今天 防御」「%1$s 明天 B+」".formatted(alias);
    }

    /** {@inheritDoc} 日期和评级按语法匹配，其他参数使用排期中已有的检索标签。 */
    @Override
    public boolean acceptsArguments(String arguments) {
        if (CharSequenceUtil.isBlank(arguments))
            return true;
        List<String> keywords = filterTerms(arguments).stream()
            .filter(term -> !"今天".equals(term) && !"明天".equals(term) && !GRADE.matcher(term).matches()).toList();
        return keywords.isEmpty() || warframeArbitrationService.recognizesFilterKeywords(keywords);
    }

    /** {@inheritDoc} 无参时直接处理概览，有参时在同一份快照中筛选。 */
    @Override
    public CommandResult handle(CommandInvocation invocation, Void parsed) {
        String arguments = CharSequenceUtil.trimToEmpty(invocation.arguments());
        if (arguments.isEmpty())
            return view();
        List<String> terms = new ArrayList<>(filterTerms(arguments));
        boolean today = terms.removeIf("今天"::equals);
        boolean tomorrow = terms.removeIf("明天"::equals);
        if (today && tomorrow)
            return null;
        QueryType query = today ? QueryType.TODAY : tomorrow ? QueryType.TOMORROW : QueryType.COMMAND_TIMELINE;
        ArbitrationScheduleDTO schedule = warframeArbitrationService.query(query);
        if (!schedule.ratingsAvailable() && !schedule.entries().isEmpty()
            && terms.stream().anyMatch(term -> GRADE.matcher(term).matches()))
            return result(schedule, List.of(), RATINGS_PENDING);
        List<Map<String, Object>> rows =
            schedule.entries().stream().filter(entry -> terms.stream().allMatch(term -> matches(entry, term)))
                .limit(today || tomorrow ? Long.MAX_VALUE : MAX_UNDATED_MATCHES)
                .map(entry -> row(entry, schedule.evaluatedAt(), null, null)).toList();
        return rows.isEmpty() && (schedule.fetchedAt() != null || CharSequenceUtil.isBlank(schedule.notice())) ? null
            : result(schedule, rows, "");
    }

    /**
     * @return 同一快照的当前、下一场、下一场高效任务
     */
    public CommandResult view() {
        ArbitrationScheduleDTO schedule = warframeArbitrationService.query(QueryType.COMMAND_TIMELINE);
        Instant now = schedule.evaluatedAt();
        List<ArbitrationScheduleEntryDTO> upcoming =
            schedule.entries().stream().filter(entry -> entry.activation().isAfter(now)).toList();
        ArbitrationScheduleEntryDTO current = schedule.entries().stream()
            .filter(entry -> !entry.activation().isAfter(now) && entry.expiry().isAfter(now)).findFirst().orElse(null);
        ArbitrationScheduleEntryDTO next = upcoming.isEmpty() ? null : upcoming.getFirst();
        ArbitrationScheduleEntryDTO efficient =
            upcoming.stream().filter(ArbitrationPlugin::isEfficient).findFirst().orElse(null);
        CommandResult overview = result(schedule,
            List.of(row(current, now, "当前仲裁", current == null ? null : "剩余 " + commandCountdown(now, current.expiry())),
                row(next, now, "下个仲裁", next == null ? null : commandCountdown(now, next.activation()) + "后开始"),
                !schedule.ratingsAvailable() && !upcoming.isEmpty() ? Map.of("label", "下个高效", "node", "等待评级")
                    : row(efficient, now, "下个高效",
                        efficient == null ? null : commandCountdown(now, efficient.activation()) + "后开始")),
            "");
        List<ReplyBlock> blocks = new ArrayList<>(overview.blocks());
        blocks.add(navigation(3,
            List.of(
                new RelatedCommand(WarframeCommandCodes.ARBITRATION, "今天", CommandDisplay.OPTIONAL,
                    List.of(new RelatedCommand.Argument(DAY, "今天"))),
                new RelatedCommand(WarframeCommandCodes.ARBITRATION, "明天", CommandDisplay.OPTIONAL,
                    List.of(new RelatedCommand.Argument(DAY, "明天"))),
                new RelatedCommand(WarframeCommandCodes.EFFICIENT_ARBITRATION, "高效仲裁", CommandDisplay.OPTIONAL,
                    List.of()))));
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
            WarframeArbitrationEfficiencyGrade actual =
                WarframeArbitrationEfficiencyGrade.find(entry.efficiencyGrade());
            return gradeFilter.group(2) == null ? actual == expected
                : actual != null && actual.stars() >= expected.stars();
        }
        return entry.filterLabels().anyMatch(label -> CharSequenceUtil.containsIgnoreCase(label, term));
    }

    /**
     * 拆分查询条件，并把有空格的评级条件整理为同一个词。
     *
     * @param arguments 非空参数文本
     * @return 筛选参数，按输入顺序返回
     */
    private static List<String> filterTerms(String arguments) {
        return List.of(FILTER_SEPARATOR.split(SPACED_GRADE.matcher(arguments).replaceAll("$1级$2 ").strip()));
    }
}
