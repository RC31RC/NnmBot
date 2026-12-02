package com.nnm.bot.warframe.plugin.runtime.riven;

import com.nnm.bot.warframe.runtime.constant.WarframeRivenAnalysisConstants.ReferenceRangeStatus;
import cn.hutool.core.text.CharSequenceUtil;

import cn.hutool.core.collection.CollUtil;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.common.config.ocr.OcrProperties;
import com.nnm.bot.common.ocr.OcrService;
import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.messaging.service.MessageInputService;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenInputDTO;
import com.nnm.bot.warframe.runtime.constant.WarframeRivenErrorCode;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandInput;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandInputMode;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenAnalysisVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO.MarketVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO.HotStatVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO.DpsVO;
import com.nnm.bot.warframe.runtime.service.riven.WarframeRivenAnalysisService;
import jakarta.annotation.Resource;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Supplier;
import com.nnm.bot.common.ocr.OcrTextResult;

/** 分析紫卡截图或文本。 */
@BotPluginCommand(code = WarframeCommandCodes.RIVEN_ANALYSE, matchType = MatchType.PREFIX)
public final class RivenAnalysePlugin extends BotPlugin<WarframeRivenAnalysisVO, WarframeRivenInputDTO> {

    /** 平台图片/引用读取由 core 适配，不依赖具体 SDK。 */
    @Resource
    private MessageInputService messageInputs;
    /** 图片识别入口；不在插件中重复实现下载与 OCR。 */
    @Resource
    private OcrService ocrService;
    /** 按同一配置限制消息图片读取与 OCR 输入。 */
    @Resource
    private OcrProperties ocrProperties;
    /** 图片与文本共用的结构化分析服务。 */
    @Resource
    private WarframeRivenAnalysisService rivenAnalysisService;

    /**
     * 消息图片读取、OCR、本地解析和可选的外部资料读取均在写事务之前完成。
     *
     * @param invocation 当前命令调用
     * @param input 机器人文本或已经绑定的输入
     * @return 返回完整分析结果的准备任务
     * @throws BusinessException 准备任务收到空输入或图片无法识别时抛出
     */
    @Override
    public Optional<Supplier<WarframeRivenAnalysisVO>> preparation(CommandInvocation invocation,
        CommandInput<WarframeRivenInputDTO> input) {
        return Optional.of(() -> {
            WarframeRivenInputDTO source =
                input.mode() == CommandInputMode.TEXT ? prepareTextInput(invocation) : input.parameters();
            if (source == null || (source.recognition() == null && CharSequenceUtil.isBlank(source.text()))) {
                throw new BusinessException(WarframeRivenErrorCode.INPUT_REQUIRED);
            }
            return source.recognition() == null ? rivenAnalysisService.analyze(source.text())
                : rivenAnalysisService.analyze(source.recognition());
        });
    }

    private WarframeRivenInputDTO prepareTextInput(CommandInvocation invocation) {
        Optional<byte[]> image = messageInputs.readFirstImage(invocation, ocrProperties.getMaxInputBytes());
        if (image.isPresent()) {
            OcrTextResult recognition = ocrService.recognize(image.get());
            if (CharSequenceUtil.isBlank(recognition.text())) {
                throw new BusinessException(WarframeRivenErrorCode.INPUT_UNREADABLE);
            }
            return new WarframeRivenInputDTO(null, recognition);
        }
        return new WarframeRivenInputDTO(CharSequenceUtil.trim(invocation.arguments()), null);
    }

    @Override
    public CommandResult handle(CommandInvocation invocation, WarframeRivenAnalysisVO prepared,
        WarframeRivenInputDTO parsed) {
        return CommandResult.html(format(prepared), prepared);
    }

    /**
     * 原始证据与参考项目区间分开展示，不把范围比较描述为现行合法性或品质评级。
     *
     * @param result 当前正在组装的业务结果。
     * @return 将业务数据格式化为展示文本对应的文本。
     */
    private static String format(WarframeRivenAnalysisVO result) {
        StringBuilder text = new StringBuilder("紫卡结构化分析");
        text.append("\n武器：").append(CharSequenceUtil.isBlank(result.weaponName()) ? "未确认" : result.weaponName());
        if (CollUtil.isNotEmpty(result.weaponCandidates())) {
            text.append("\n武器候选：").append(String.join("、", result.weaponCandidates()));
        }
        if (CharSequenceUtil.isNotBlank(result.weaponType())) {
            text.append("\n类型：").append(result.weaponType());
        }
        text.append("\n卡片等级：").append(result.rank() == null ? "未确认" : result.rank());
        text.append("\n紫卡段位需求：").append(result.masteryRank() == null ? "未确认" : result.masteryRank());
        text.append("\n词条：");
        if (CollUtil.isEmpty(result.attributes()) && !result.negativeAny()) {
            text.append("未确认");
        } else {
            result.attributes()
                .forEach(attribute -> text.append("\n").append(attribute.negative() ? "负 " : "正 ")
                    .append(attribute.displayName()).append(" [").append(attribute.code()).append("]")
                    .append(attribute.value() == null ? "" : " = " + attribute.value()));
            if (result.negativeAny())
                text.append("\n负面：任意");
        }
        if (result.insights() == null && CollUtil.isNotEmpty(result.trends())) {
            text.append("\n官方属性原始参数：");
            result.trends().forEach(trend -> text.append("\n").append(trend.displayName()).append("（")
                .append(CollUtil.isEmpty(trend.parameters()) ? "未收录参数" : trend.parameters()).append("）"));
        }
        if (CollUtil.isNotEmpty(result.referenceRanges())) {
            text.append("\n词条范围及参考评级：");
            result.referenceRanges().forEach(range -> {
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
                    text.append(String.format(Locale.ROOT, "%.2f ~ %.2f%s，偏差 %+.2f%%", range.lower(), range.upper(),
                        unit, range.deviationPercent()))
                        .append(range.status() == ReferenceRangeStatus.IN_RANGE ? "（参考范围内）" : "（参考范围外）");
                    if (range.grade() != null) {
                        text.append(" ").append(range.grade());
                    }
                }
            });
        }
        if (CollUtil.isNotEmpty(result.missingFields())) {
            text.append("\n待确认：").append(String.join("、", result.missingFields()));
        }
        appendInsights(text, result.insights());
        return text.toString();
    }

    private static void appendInsights(StringBuilder text, WarframeRivenInsightsVO insights) {
        if (insights == null)
            return;
        if (insights.disposition() != null) {
            text.append("\n倾向 ").append(insights.disposition());
        }
        if (insights.layout() != null) {
            text.append(" · ").append(insights.layout());
        }
        if (insights.assumedRank()) {
            text.append(" · 按满级计算参考范围");
        }
        if (!insights.compatibleWeapons().isEmpty()) {
            text.append("\n可用武器：").append(String.join("、",
                insights.compatibleWeapons().stream().map(WarframeRivenInsightsVO.WeaponVO::name).toList()));
        }
        MarketVO market = insights.market();
        if (market != null) {
            text.append("\nWM 挂牌样本 ").append(market.sampleSize());
            if (!market.platforms().isEmpty())
                text.append(" 条 · ").append(String.join(" / ", market.platforms()));
            if (!market.positive().isEmpty()) {
                text.append("\n热门正面：").append(
                    String.join("、", market.positive().stream().map(RivenAnalysePlugin::marketStatText).toList()));
            }
            if (!market.negative().isEmpty()) {
                text.append("\n热门负面：").append(
                    String.join("、", market.negative().stream().map(RivenAnalysePlugin::marketStatText).toList()));
            }
            if (CharSequenceUtil.isNotBlank(market.notice())) {
                text.append("\n").append(market.notice());
            }
        }
        if (!insights.splices().isEmpty()) {
            text.append("\n融合预览（单词条估算）：");
            insights.splices().stream().limit(6).forEach(row -> {
                text.append("\n").append(row.source()).append(" + ").append(row.partner()).append(" → ")
                    .append(row.target());
                if (row.estimate() != null)
                    text.append(String.format(Locale.ROOT, " %.2f", row.estimate()));
            });
        }
        DpsVO dps = insights.dps();
        if (dps != null) {
            text.append("\nWFSim DPS / 配装参考：").append(dps.notice());
            appendRanking(text, "DPS 正面",
                dps.positive().stream().map(WarframeRivenInsightsVO.DpsStatVO::name).toList());
            appendRanking(text, "DPS 负面",
                dps.negative().stream().map(WarframeRivenInsightsVO.DpsStatVO::name).toList());
            if (dps.bestBuild() != null) {
                WarframeRivenInsightsVO.DpsBuildVO best = dps.bestBuild();
                text.append("\n榜单最佳组合：").append(String.join("、", best.bonuses()));
                if (!"none".equals(best.malus()))
                    text.append(" · 负 ").append(best.malus());
                text.append(String.format(Locale.ROOT, " · %s · %+.2f%%", best.benchmark(), best.gainPercent()));
            }
            dps.effects().forEach(row -> text.append(String.format(Locale.ROOT, "\n%s 对比 %s · 榜单最佳配装评分差 %+.2f%%",
                row.name(), row.replacement(), row.differencePercent())));
            dps.rows().forEach(row -> text.append(
                String.format(Locale.ROOT, "\n%s · %s · %+.2f%%", row.benchmark(), row.mode(), row.gainPercent())));
        }
    }

    private static String marketStatText(HotStatVO row) {
        if (row.premiumPlatinum() == null)
            return row.name();
        return row.name()
            + String.format(Locale.ROOT, "（配对价差 %+.1f 白金，%d 组）", row.premiumPlatinum(), row.matchedGroups());
    }

    private static void appendRanking(StringBuilder text, String label, List<String> names) {
        if (!names.isEmpty())
            text.append("\n").append(label).append("：").append(String.join("、", names));
    }
}
