package com.nnm.bot.warframe.plugin.runtime.arbitration;

import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.runtime.constant.WarframeArbitrationEfficiencyGrade;
import com.nnm.bot.warframe.runtime.mapper.WarframeTimeDisplay;
import com.nnm.bot.warframe.runtime.mapper.worldstate.WarframeWorldStateDisplayMapper;
import com.nnm.bot.warframe.runtime.pojo.dto.arbitration.ArbitrationScheduleDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.arbitration.ArbitrationScheduleEntryDTO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO;
import com.nnm.bot.warframe.runtime.service.arbitration.WarframeArbitrationService;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeWorldStateRecordEnrichmentService;
import jakarta.annotation.Resource;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** 为两个仲裁插件提供同一套排期展示字段和图片回复。 */
public abstract class AbstractArbitrationCommandPlugin extends BotPlugin<Void> {
    /** 评级采集中，保留普通排期查询的可用性。 */
    protected static final String RATINGS_PENDING = "仲裁评级尚未就绪，仍可按日期、任务或地点查询排期。";

    /** 读取已解析的本地仲裁排期。 */
    @Resource
    protected WarframeArbitrationService warframeArbitrationService;

    /** 让仲裁查询与高效仲裁共用同一份受管标题素材。 */
    @Resource
    private WarframeWorldStateRecordEnrichmentService warframeWorldStateRecordEnrichmentService;

    /**
     * @param entry 有效排期中的一场仲裁
     * @return 是否已被评定为 C 级及以上
     */
    protected static boolean isEfficient(ArbitrationScheduleEntryDTO entry) {
        WarframeArbitrationEfficiencyGrade grade = WarframeArbitrationEfficiencyGrade.find(entry.efficiencyGrade());
        return grade != null && grade.stars() >= WarframeArbitrationEfficiencyGrade.C.stars();
    }

    /**
     * @param entry 仲裁排期，概览缺少此时段时允许为空
     * @param evaluatedAt 本次查询统一使用的评估时刻
     * @param label 概览时段名称，筛选结果允许为空
     * @param countdown 概览倒计时，筛选结果允许为空
     * @return 仲裁图片与文字共用的展示行
     */
    protected Map<String, Object> row(ArbitrationScheduleEntryDTO entry, Instant evaluatedAt, String label,
        String countdown) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("label", label);
        if (entry == null) {
            row.put("node", "排期暂缺");
            return row;
        }
        row.put("node", entry.node());
        row.put("planet", entry.planet());
        row.put("missionType", entry.missionType());
        row.put("faction", entry.enemy());
        row.put("essenceAmount", entry.essenceAmount());
        row.put("upperQuartileAmount", entry.upperQuartileAmount());
        row.put("sampleCount", entry.sampleCount());
        row.put("efficiencyGrade", entry.efficiencyGrade());
        row.put("status",
            !entry.activation().isAfter(evaluatedAt) && entry.expiry().isAfter(evaluatedAt) ? "进行中" : null);
        row.put("countdown", countdown);
        row.put("activation", WarframeTimeDisplay.format(entry.activation()));
        row.put("expiry", WarframeTimeDisplay.format(entry.expiry()));
        return row;
    }

    /**
     * @param schedule 排期来源和查询时刻
     * @param rows 由插件挑选并排列的任务
     * @param detail 本次筛选的附加说明
     * @return 主要图片场景及同内容的文字回退
     */
    protected CommandResult result(ArbitrationScheduleDTO schedule, List<Map<String, Object>> rows, String detail) {
        String notice = Stream.of(schedule.notice(), detail).filter(text -> text != null && !text.isBlank())
            .collect(Collectors.joining(" "));
        Map<String, Object> display = new LinkedHashMap<>();
        display.put("items", rows);
        display.put("notice", notice);
        WarframeWorldStateVO state = WarframeWorldStateDisplayMapper.from(WarframeCommandCodes.ARBITRATION, display);
        return CommandResult.htmlWithTemplate(state, this::arbitrationTemplate);
    }

    /** 标题和精华图标只在图片阶段查询。沿用同一批排期和采样，避免重查跨小时的仲裁数据。 */
    private WarframeWorldStateVO.TemplateVO arbitrationTemplate(WarframeWorldStateVO state) {
        String essence = state.rows().stream().anyMatch(row -> row.get("essenceAmount") != null)
            ? warframeWorldStateRecordEnrichmentService.vitusEssenceImage() : null;
        String header = warframeWorldStateRecordEnrichmentService.commandImage(WarframeCommandCodes.ARBITRATION);
        return WarframeWorldStateDisplayMapper.templateData(new WarframeWorldStateVO(state.command(), state.queriedAt(),
            state.rows(), state.notice(), state.steelPathBonus(), header, essence));
    }
}
