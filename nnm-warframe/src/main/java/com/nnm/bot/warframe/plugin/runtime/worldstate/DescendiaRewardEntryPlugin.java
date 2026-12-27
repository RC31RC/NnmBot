package com.nnm.bot.warframe.plugin.runtime.worldstate;

import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.runtime.constant.WarframeWorldStateErrorCode;
import com.nnm.bot.warframe.runtime.ocr.WarframeRotationScreenshot;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.RotationProposalDTO;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeDescendiaService;
import jakarta.annotation.Resource;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 补录当前周次的一项沉沦之地奖励。难度和楼层始终取自文字。 */
@BotPluginCommand(code = WarframeCommandCodes.PROPOSE_DESCENDIA, matchType = MatchType.PREFIX, readOnly = false)
public final class DescendiaRewardEntryPlugin extends RotationEntryPlugin {
    private static final Pattern TARGET = Pattern
        .compile("(普通|钢铁(?:之路)?)\\s*第?([1-9]|1[0-9]|2[01])层(?:\\s*奖励)?(?:(?:\\s*(?:为|[:：])\\s*|\\s+)(.{1,100}))?");
    /** 使用当前有效候选和原补录校验。 */
    @Resource
    private WarframeDescendiaService warframeDescendiaService;

    /** {@inheritDoc} */
    @Override
    public ReplyBlock.HtmlData<?> usage(CommandInvocation invocation) {
        return ReplyBlock.HtmlData.usage("「%s 普通 第2层 奖励为 物品全名」，或写明难度和楼层并附一张奖励截图。".formatted(invocation.matchedAlias()));
    }

    /** {@inheritDoc} */
    @Override
    RotationProposalDTO<?> prepareProposal(String arguments, WarframeRotationScreenshot screenshot) {
        Matcher target = TARGET.matcher(arguments);
        BusinessAssert.isTrue(target.matches(), WarframeWorldStateErrorCode.ROTATION_INPUT_INVALID);
        String difficulty = "普通".equals(target.group(1)) ? "normal" : "steelPath";
        int floor = Integer.parseInt(target.group(2));
        String name = target.group(3);
        if (screenshot != null) {
            BusinessAssert.isTrue(name == null, WarframeWorldStateErrorCode.ROTATION_INPUT_INVALID);
            return warframeDescendiaService.prepareRewardFromScreenshot(floor, difficulty, screenshot);
        }
        BusinessAssert.isTrue(name != null && !name.isBlank(), WarframeWorldStateErrorCode.ROTATION_INPUT_INVALID);
        return warframeDescendiaService.prepareMissingReward(floor, difficulty, name.strip());
    }
}
