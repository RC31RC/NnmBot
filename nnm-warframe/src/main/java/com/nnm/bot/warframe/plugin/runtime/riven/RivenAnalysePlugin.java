package com.nnm.bot.warframe.plugin.runtime.riven;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.common.ocr.OcrService;
import com.nnm.bot.common.ocr.OcrTextResult;
import com.nnm.bot.core.messaging.service.MessageInputService;
import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.runtime.constant.WarframeRivenAnalysisConstants.ReferenceRangeStatus;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenAnalysisVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO.DpsVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO.GuidanceVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO.RankedStatVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO;
import com.nnm.bot.warframe.runtime.service.riven.WarframeRivenAnalysisService;
import jakarta.annotation.Resource;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;

/** 分析紫卡截图或文本。 */
@Slf4j
@BotPluginCommand(code = WarframeCommandCodes.RIVEN_ANALYSE, matchType = MatchType.PREFIX)
public final class RivenAnalysePlugin extends BotPlugin<OcrTextResult> {

    /** 平台图片/引用读取由 core 适配，不依赖具体 SDK。 */
    @Resource
    private MessageInputService messageInputService;
    /** 图片识别入口；不在插件中重复实现下载与 OCR。 */
    @Resource
    private OcrService ocrService;
    /** 图片与文本共用的结构化分析服务。 */
    @Resource
    private WarframeRivenAnalysisService warframeRivenAnalysisService;

    /**
     * 提供命令的使用说明回复块。
     *
     * @param invocation 已经匹配的命令及其触发消息上下文
     * @return 命令的使用说明回复块
     */
    @Override
    public ReplyBlock.HtmlData<?> usage(CommandInvocation invocation) {
        return ReplyBlock.HtmlData.usage("发送「%s」并附上或引用紫卡截图，也可以在命令后输入卡面文字。".formatted(invocation.matchedAlias()));
    }

    /** {@inheritDoc} 结果模板展示当前触发词的简短示例。 */
    @Override
    public String resultUsage(CommandInvocation invocation) {
        return "「%1$s 伯斯顿 +99.7%% 多重射击 +105.2%% 火焰伤害」".formatted(invocation.matchedAlias());
    }

    /** {@inheritDoc} 允许无文本的紫卡截图和截图引用。 */
    @Override
    public boolean acceptsImageInput() {
        return true;
    }

    /**
     * 返回解析。
     *
     * @param invocation 已经匹配的命令及其触发消息上下文
     * @return Warframe紫卡输入
     */
    @Override
    public OcrTextResult parse(CommandInvocation invocation) {
        long started = System.nanoTime();
        Optional<byte[]> image = messageInputService.readFirstImage(invocation);
        if (image.isPresent()) {
            long downloaded = System.nanoTime();
            OcrTextResult recognition = ocrService.recognize(image.get(), warframeRivenAnalysisService.ocrProfile());
            log.info("紫卡图片预处理完成 trace={} 读取耗时ms={} OCR耗时ms={} 行数={}", invocation.context().traceId(),
                TimeUnit.NANOSECONDS.toMillis(downloaded - started),
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - downloaded), recognition.lines().size());
            return CharSequenceUtil.isBlank(recognition.text()) ? null : recognition;
        }
        return new OcrTextResult(invocation.arguments(), List.of());
    }

    /**
     * 执行紫卡分析插件命令，并组装可供回复层投递的数据。
     *
     * @param invocation 已经匹配的命令及其触发消息上下文
     * @param ocrTextResult Warframe紫卡输入
     * @return 包含业务状态和待回复内容的命令结果
     */
    @Override
    public CommandResult handle(CommandInvocation invocation, OcrTextResult ocrTextResult) {
        if (ocrTextResult == null || CharSequenceUtil.isBlank(ocrTextResult.text()))
            return null;
        WarframeRivenAnalysisVO warframeRivenAnalysis = warframeRivenAnalysisService.analyze(ocrTextResult);
        if (CharSequenceUtil.isBlank(warframeRivenAnalysis.weaponName())
            && warframeRivenAnalysis.weaponCandidates().isEmpty() && warframeRivenAnalysis.attributes().isEmpty()
            && !warframeRivenAnalysis.negativeAny())
            return null;
        return CommandResult.htmlWithFallback(warframeRivenAnalysis, formatTextFallback(warframeRivenAnalysis));
    }

    /**
     * 原始证据与参考项目区间分开展示，不把范围比较描述为现行合法性或品质评级。
     *
     * @param warframeRivenAnalysisVO 当前正在组装的业务结果。
     * @return 将业务数据格式化为展示文本对应的文本。
     */
    private static String formatTextFallback(WarframeRivenAnalysisVO warframeRivenAnalysisVO) {
        StringBuilder text = new StringBuilder("紫卡结构化分析");
        text.append("\n武器：").append(CharSequenceUtil.isBlank(warframeRivenAnalysisVO.weaponName()) ? "未确认"
            : warframeRivenAnalysisVO.weaponName());
        if (CollUtil.isNotEmpty(warframeRivenAnalysisVO.weaponCandidates())) {
            text.append("\n武器候选：").append(String.join("、", warframeRivenAnalysisVO.weaponCandidates()));
        }
        if (CharSequenceUtil.isNotBlank(warframeRivenAnalysisVO.weaponType())) {
            text.append("\n类型：").append(warframeRivenAnalysisVO.weaponType());
        }
        text.append("\n卡片等级：").append(warframeRivenAnalysisVO.rank() == null ? "未确认" : warframeRivenAnalysisVO.rank());
        if (CollUtil.isNotEmpty(warframeRivenAnalysisVO.rankCandidates()))
            text.append("，可能为 ").append(warframeRivenAnalysisVO.rankCandidates());
        text.append("\n紫卡段位需求：")
            .append(warframeRivenAnalysisVO.masteryRank() == null ? "未确认" : warframeRivenAnalysisVO.masteryRank());
        text.append("\n词条：");
        if (CollUtil.isEmpty(warframeRivenAnalysisVO.attributes()) && !warframeRivenAnalysisVO.negativeAny()) {
            text.append("未确认");
        } else {
            warframeRivenAnalysisVO.attributes()
                .forEach(attribute -> text.append("\n").append(attribute.negative() ? "负 " : "正 ")
                    .append(attribute.displayName())
                    .append(attribute.code() == null ? "" : " [" + attribute.code() + "]")
                    .append(attribute.value() == null ? "" : " = " + attribute.value()));
            if (warframeRivenAnalysisVO.negativeAny())
                text.append("\n负面：任意");
        }
        if (warframeRivenAnalysisVO.insights() == null && CollUtil.isNotEmpty(warframeRivenAnalysisVO.trends())) {
            text.append("\n官方属性原始参数：");
            warframeRivenAnalysisVO.trends().forEach(trend -> text.append("\n").append(trend.displayName()).append("（")
                .append(CollUtil.isEmpty(trend.parameters()) ? "未收录参数" : trend.parameters()).append("）"));
        }
        if (CollUtil.isNotEmpty(warframeRivenAnalysisVO.referenceRanges())) {
            text.append("\n满级词条及参考评级：");
            warframeRivenAnalysisVO.referenceRanges().forEach(range -> {
                text.append("\n").append(range.displayName()).append("：");
                if (range.status() == ReferenceRangeStatus.UNAVAILABLE) {
                    text.append("待确认 [").append(range.reason()).append("]");
                } else {
                    String unit = switch (range.units()) {
                        case "percent", "%" -> "%";
                        case "seconds" -> "秒";
                        case "multiplier" -> "×";
                        default -> "";
                    };
                    text.append(String.format(Locale.ROOT, "%.2f%s，满级范围 %.2f ~ %.2f%s，偏差 %+.2f%%", range.maxRankValue(),
                        unit, range.lower(), range.upper(), unit, range.deviationPercent()))
                        .append(range.status() == ReferenceRangeStatus.IN_RANGE ? "（参考范围内）" : "（参考范围外）");
                    if (range.grade() != null) {
                        text.append(" ").append(range.grade());
                    }
                }
            });
        }
        if (CollUtil.isNotEmpty(warframeRivenAnalysisVO.missingFields())) {
            text.append("\n待确认：").append(String.join("、", warframeRivenAnalysisVO.missingFields()));
        }
        appendInsights(text, warframeRivenAnalysisVO.insights());
        return text.toString();
    }

    /**
     * 追加洞察信息。
     *
     * @param text 文本
     * @param insights 洞察信息
     */
    private static void appendInsights(StringBuilder text, WarframeRivenInsightsVO insights) {
        if (insights == null)
            return;
        if (insights.disposition() != null) {
            text.append("\n倾向 ").append(insights.disposition());
        }
        if (insights.layout() != null) {
            text.append(" · ").append(insights.layout());
        }
        if (!insights.compatibleWeapons().isEmpty()) {
            text.append("\n可用武器：").append(String.join("、",
                insights.compatibleWeapons().stream().map(WarframeRivenInsightsVO.WeaponVO::name).toList()));
        }
        appendGuidance(text, insights.guidance());
        if (!insights.splices().isEmpty()) {
            text.append("\n融合预览（按卡面词条估算）：");
            insights.splices().stream().limit(6).forEach(row -> {
                text.append("\n").append(row.source()).append(" + ").append(row.partner()).append(" → ")
                    .append(row.target());
                if (row.estimate() != null)
                    text.append(String.format(Locale.ROOT, " %.2f", row.estimate()));
            });
        }
        DpsVO dps = insights.dps();
        if (dps != null) {
            text.append("\nWFSim 第一名：").append(dps.weapon()).append(" · ").append(dps.mode()).append(" · ")
                .append(dps.benchmark()).append(" · ").append(dps.score());
            text.append("\n正面：").append(String.join("、", dps.bonuses()));
            if (dps.malus() != null)
                text.append(" · 负面：").append(dps.malus());
            if (dps.sampleCount() > 1) {
                text.append("\n高分配装词条频次（").append(dps.sampleCount()).append(" 套样本）");
                dps.positive().forEach(stat -> text.append("\n+ ").append(stat.name()).append(" · ")
                    .append(stat.appearances()).append(" 次"));
                dps.negative().forEach(stat -> text.append("\n− ").append(stat.name()).append(" · ")
                    .append(stat.appearances()).append(" 次"));
            }
        }
    }

    /**
     * 追加推荐。
     *
     * @param text 文本
     * @param guidance 推荐
     */
    private static void appendGuidance(StringBuilder text, GuidanceVO guidance) {
        if (guidance == null)
            return;
        String source = guidance.source();
        appendRanking(text, source + " 正面推荐",
            guidance.positive().stream().map(RivenAnalysePlugin::rankedStatText).toList());
        appendRanking(text, source + " 负面推荐",
            guidance.negative().stream().map(RivenAnalysePlugin::rankedStatText).toList());
        if (CharSequenceUtil.isNotBlank(guidance.notice()))
            text.append("\n").append(guidance.notice());
    }

    /**
     * 返回排序后的属性文本。
     *
     * @param rankedStat 排序后的属性
     * @return 排序后的属性文本文本
     */
    private static String rankedStatText(RankedStatVO rankedStat) {
        return rankedStat.rank() + ". " + rankedStat.name();
    }

    /**
     * 追加排序。
     *
     * @param text 文本
     * @param label 标签
     * @param names 名称集合
     */
    private static void appendRanking(StringBuilder text, String label, List<String> names) {
        if (!names.isEmpty())
            text.append("\n").append(label).append("：").append(String.join("、", names));
    }
}
