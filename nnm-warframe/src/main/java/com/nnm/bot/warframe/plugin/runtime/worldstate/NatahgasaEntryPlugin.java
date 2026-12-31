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
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiRotationRawData.Reward;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiSnapshotRawData.Ware;
import com.nnm.bot.warframe.runtime.service.vendor.WarframeVendorRotationService;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 只接收结构化兑换清单，避免把截图里的价格、堆叠数和份数混为一谈。 */
@BotPluginCommand(code = WarframeCommandCodes.PROPOSE_NATAHGASA, matchType = MatchType.PREFIX, readOnly = false)
public final class NatahgasaEntryPlugin extends RotationEntryPlugin {
    private static final Pattern ORDER = Pattern.compile("(\\d{4}-\\d{2}-\\d{2})\\s+(.{1,980})");
    private static final String QUANTITY = "([^*+；;=]{1,80})\\*([1-9][0-9]{0,8})";
    private static final Pattern ITEM = Pattern.compile(QUANTITY + "\\*([1-9][0-9]{0,8})(?:=(.+))?");
    private static final Pattern NAME = Pattern.compile("[^*+；;=]{1,80}");
    private static final Pattern COST = Pattern.compile(QUANTITY);

    /** 复用商人名称索引和轮次校验。 */
    @Resource
    private WarframeVendorRotationService warframeVendorRotationService;

    /** {@inheritDoc} */
    @Override
    public boolean acceptsImageInput() {
        return false;
    }

    /** {@inheritDoc} */
    @Override
    public ReplyBlock.HtmlData<?> usage(CommandInvocation invocation) {
        return ReplyBlock.HtmlData
            .usage("「%s YYYY-MM-DD 商品*每份数量*份数=材料*数量+材料*数量」，填写本周一，可只填商品名，多件以分号分隔。".formatted(invocation.matchedAlias()));
    }

    /** {@inheritDoc} */
    @Override
    RotationProposalDTO<?> prepareProposal(String arguments, WarframeRotationScreenshot screenshot) {
        Matcher order = ORDER.matcher(arguments);
        BusinessAssert.isTrue(order.matches(), WarframeWorldStateErrorCode.NATAHGASA_INCOMPLETE);
        List<Ware> offers = new ArrayList<>();
        for (String entry : order.group(2).split("[;；]", -1)) {
            if (NAME.matcher(entry.strip()).matches()) {
                offers.add(new Ware(entry.strip(), 0, 0, List.of()));
                continue;
            }
            Matcher item = ITEM.matcher(entry.strip());
            BusinessAssert.isTrue(item.matches(), WarframeWorldStateErrorCode.NATAHGASA_INCOMPLETE);
            List<Reward> costs = new ArrayList<>();
            for (String material : item.group(4) == null ? new String[0] : item.group(4).split("\\+", -1)) {
                Matcher cost = COST.matcher(material.strip());
                BusinessAssert.isTrue(cost.matches(), WarframeWorldStateErrorCode.NATAHGASA_INCOMPLETE);
                costs.add(new Reward(cost.group(1).strip(), Integer.parseInt(cost.group(2))));
            }
            offers.add(new Ware(item.group(1).strip(), Integer.parseInt(item.group(2)), Integer.parseInt(item.group(3)),
                costs));
        }
        return warframeVendorRotationService.prepareNatahgasa(order.group(1), offers);
    }
}
