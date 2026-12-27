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
import java.util.Arrays;
import java.util.List;

/** 补录本周言录使整组轮换商品。 */
@BotPluginCommand(code = WarframeCommandCodes.PROPOSE_ACRITHIS, matchType = MatchType.PREFIX, readOnly = false)
public final class AcrithisEntryPlugin extends RotationEntryPlugin {
    /** 使用当前有效候选和原补录校验。 */
    @Resource
    private WarframeVendorRotationService warframeVendorRotationService;

    /** {@inheritDoc} */
    @Override
    public ReplyBlock.HtmlData<?> usage(CommandInvocation invocation) {
        return ReplyBlock.HtmlData.usage("「%s 商品一、商品二」，或附一张含整组轮换商品名称的截图。".formatted(invocation.matchedAlias()));
    }

    /** {@inheritDoc} */
    @Override
    RotationProposalDTO<?> prepareProposal(String arguments, WarframeRotationScreenshot screenshot) {
        if (screenshot != null) {
            BusinessAssert.isTrue(arguments.isBlank(), WarframeWorldStateErrorCode.ROTATION_INPUT_INVALID);
            return warframeVendorRotationService.prepareAcrithisFromScreenshot(screenshot);
        }
        List<String> names = Arrays.stream(arguments.split("[,，、]", -1)).map(String::strip).toList();
        BusinessAssert.isTrue(
            names.size() <= 20 && names.stream().allMatch(name -> !name.isBlank() && name.length() <= 100),
            WarframeWorldStateErrorCode.ACRITHIS_INCOMPLETE);
        return warframeVendorRotationService.prepareAcrithis(names);
    }
}
