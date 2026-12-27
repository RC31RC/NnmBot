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
import com.nnm.bot.warframe.runtime.service.vendor.WarframeVendorRotationService;
import jakarta.annotation.Resource;
import java.math.BigDecimal;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 补录当前终幕或信条武器的一项元素加成。 */
@BotPluginCommand(code = WarframeCommandCodes.PROPOSE_WEAPON, matchType = MatchType.PREFIX, readOnly = false)
public final class WeaponBonusEntryPlugin extends RotationEntryPlugin {
    private static final Pattern BONUS =
        Pattern.compile("(.{1,100}?)\\s+(\\S{1,16})\\s+([0-9]{2}(?:\\.[0-9]{1,2})?)[%％]");
    /** 使用当前有效候选和原补录校验。 */
    @Resource
    private WarframeVendorRotationService warframeVendorRotationService;

    /** {@inheritDoc} */
    @Override
    public ReplyBlock.HtmlData<?> usage(CommandInvocation invocation) {
        return ReplyBlock.HtmlData
            .usage("「%s 武器全名 火焰 52.8%%」，或附一张含武器全名、中文元素和百分比的截图。".formatted(invocation.matchedAlias()));
    }

    /** {@inheritDoc} */
    @Override
    RotationProposalDTO<?> prepareProposal(String arguments, WarframeRotationScreenshot screenshot) {
        if (screenshot != null) {
            BusinessAssert.isTrue(arguments.isBlank(), WarframeWorldStateErrorCode.ROTATION_INPUT_INVALID);
            return warframeVendorRotationService.prepareObservationFromScreenshot(screenshot);
        }
        Matcher bonus = BONUS.matcher(arguments);
        BusinessAssert.isTrue(bonus.matches(), WarframeWorldStateErrorCode.VENDOR_OBSERVATION_INVALID);
        return warframeVendorRotationService.prepareObservation(bonus.group(1).strip(), bonus.group(2),
            new BigDecimal(bonus.group(3)));
    }
}
