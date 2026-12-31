package com.nnm.bot.warframe.plugin.runtime.riven;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.PagedCommand;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.constant.WarframeCommandInputConstants;
import com.nnm.bot.warframe.plugin.WarframeCommandChoices;
import com.nnm.bot.warframe.runtime.constant.WarframeRivenAnalysisConstants.SpliceLayout;
import com.nnm.bot.warframe.runtime.constant.WarframeRivenErrorCode;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionWeaponDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenSelectionDTO;
import com.nnm.bot.warframe.runtime.pojo.query.riven.WarframeRivenSpliceQuery;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO.DpsStatVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO.DpsVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO.GuidanceVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO.RankedStatVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenSpliceVO.DirectionVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenSpliceVO.StatVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenSpliceVO;
import com.nnm.bot.warframe.runtime.service.riven.WarframeRivenSpliceService;
import jakarta.annotation.Resource;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** 按武器名称展示适用的紫卡融合方向和已发布的词条推荐。 */
@BotPluginCommand(code = WarframeCommandCodes.RIVEN_SPLICE, matchType = MatchType.PREFIX)
public final class RivenSplicePlugin extends BotPlugin<WarframeRivenSpliceQuery> implements PagedCommand {
    private static final Pattern LAYOUT = Pattern.compile("(?U)\\d+\\s*\\+\\s*\\d+");

    /** 按已采纳的武器和词条定义查询配方。 */
    @Resource
    private WarframeRivenSpliceService warframeRivenSpliceService;

    /** {@inheritDoc} 卡型可放在武器名前后，避免错误参数进入武器名的模糊匹配。 */
    @Override
    public WarframeRivenSpliceQuery parse(CommandInvocation invocation) {
        String input = invocation.arguments().strip().replace('＋', '+');
        BusinessAssert.isTrue(input.length() <= WarframeCommandInputConstants.MAX_QUERY_LENGTH,
            WarframeRivenErrorCode.SPLICE_WEAPON_QUERY_INVALID);
        if (!input.contains("+"))
            return new WarframeRivenSpliceQuery(input, SpliceLayout.THREE_ONE);
        Matcher matcher = LAYOUT.matcher(input);
        BusinessAssert.isTrue(matcher.find() && (matcher.start() == 0 || matcher.end() == input.length()),
            WarframeRivenErrorCode.SPLICE_LAYOUT_INVALID);
        String weapon = (input.substring(0, matcher.start()) + input.substring(matcher.end())).strip();
        BusinessAssert.isTrue(!weapon.contains("+"), WarframeRivenErrorCode.SPLICE_LAYOUT_INVALID);
        String label = matcher.group().replaceAll("(?U)\\s+", "");
        SpliceLayout layout = Arrays.stream(SpliceLayout.values()).filter(value -> value.label().equals(label))
            .findFirst().orElseThrow(() -> new BusinessException(WarframeRivenErrorCode.SPLICE_LAYOUT_INVALID));
        return new WarframeRivenSpliceQuery(weapon, layout);
    }

    /** {@inheritDoc} 用当前触发词给出完整武器名示例。 */
    @Override
    public ReplyBlock.HtmlData<?> usage(CommandInvocation invocation) {
        return ReplyBlock.HtmlData.usage("「%s 武器名 [卡型]」默认 3+1，可选 3+0、2+1、2+0。".formatted(invocation.matchedAlias()));
    }

    /** {@inheritDoc} 结果页给出可直接复用的切换示例。 */
    @Override
    public String resultUsage(CommandInvocation invocation) {
        return "「%s 宝拉 2+1」可切换 3+1、3+0、2+1、2+0".formatted(invocation.matchedAlias());
    }

    /** {@inheritDoc} 先列出配方，再按来源展示推荐。 */
    @Override
    public CommandResult handle(CommandInvocation invocation, WarframeRivenSpliceQuery warframeRivenSpliceQuery) {
        WarframeRivenSelectionDTO<WarframeRivenSpliceVO> selection =
            warframeRivenSpliceService.find(warframeRivenSpliceQuery);
        if (!selection.choices().isEmpty())
            return WarframeCommandChoices.select(invocation, selection.choices(),
                WarframeMarketAuctionWeaponDTO::displayName,
                weapon -> weapon.slug() + " " + warframeRivenSpliceQuery.layout().label());
        WarframeRivenSpliceVO fusion = selection.value();
        String directions =
            fusion.directions().stream().map(RivenSplicePlugin::direction).collect(Collectors.joining("\n"));
        return CommandResult.htmlWithFallback(fusion,
            fusion.weaponName() + " · 紫卡融合 · " + fusion.layout() + " 满级正词条\n"
                + (directions.isEmpty() ? "暂无该武器类别的已收录配方" : directions) + "\n\n"
                + market(fusion.references().guidance()) + "\n\n" + dps(fusion.references().dps()));
    }

    /** 和图片使用同一组已解析的原料、结果和数值范围。 */
    private static String direction(DirectionVO direction) {
        String separator = direction.recipes().size() > 1 ? "\n  " : " ";
        return stat(direction.source()) + separator
            + direction.recipes().stream().map(recipe -> "+ " + stat(recipe.partner()) + " → " + stat(recipe.result()))
                .collect(Collectors.joining(separator));
    }

    /** 词条没有可核实的参考值时仅显示名称。 */
    private static String stat(StatVO stat) {
        return stat.rangeText() == null ? stat.name() : stat.name() + "（" + stat.rangeText() + "）";
    }

    /** 展示市场挂牌样本的正负词条排行，来源没有发布可用排行时给出状态。 */
    private static String market(GuidanceVO guidance) {
        String heading = "热门词条（Warframe Market）";
        if (guidance == null)
            return heading + "\n暂无该武器的市场推荐";
        if (guidance.positive().isEmpty() && guidance.negative().isEmpty())
            return heading + "\n" + CharSequenceUtil.blankToDefault(guidance.notice(), "暂无该武器的市场推荐");
        return heading + statLine("正", guidance.positive().stream().map(RankedStatVO::name).toList())
            + statLine("负", guidance.negative().stream().map(RankedStatVO::name).toList());
    }

    /** 展示 WFSim 榜首配装的实际正负词条，以及高分配装中的词条频次。 */
    private static String dps(DpsVO dps) {
        String heading = "DPS 词条（WFSim）";
        if (dps == null)
            return heading + "\n暂无该武器的 DPS 推荐";
        String winner = heading + "\n" + String.join(" · ", dps.weapon(), dps.benchmark(), dps.mode()) + "\n榜首 正："
            + String.join("、", dps.bonuses()) + " ｜ 负：" + CharSequenceUtil.blankToDefault(dps.malus(), "无");
        if (dps.positive().isEmpty() && dps.negative().isEmpty())
            return winner;
        return winner + "\n高分配装频次（" + dps.sampleCount() + " 套）"
            + statLine("正", dps.positive().stream().map(RivenSplicePlugin::frequency).toList())
            + statLine("负", dps.negative().stream().map(RivenSplicePlugin::frequency).toList());
    }

    /** 一行列出同方向的候选，榜单缺少该方向时省去空行。 */
    private static String statLine(String label, List<String> names) {
        return names.isEmpty() ? "" : "\n" + label + "：" + String.join("、", names);
    }

    /** 在词条名后标出它出现的配装数。 */
    private static String frequency(DpsStatVO stat) {
        return stat.name() + "×" + stat.appearances();
    }
}
