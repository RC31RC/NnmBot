package com.nnm.bot.warframe.plugin.runtime.worldstate;

import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.runtime.constant.WarframeWorldStateErrorCode;
import com.nnm.bot.warframe.runtime.ocr.WarframeRotationScreenshot;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.DescendiaEntryDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.RotationProposalDTO;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeDescendiaService;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 补录当前周次的单项或多项沉沦之地奖励。难度和楼层始终取自文字。 */
@BotPluginCommand(code = WarframeCommandCodes.PROPOSE_DESCENDIA, matchType = MatchType.PREFIX, readOnly = false)
public final class DescendiaRewardEntryPlugin extends RotationEntryPlugin {
    private static final Pattern BATCH = Pattern.compile("(\\d{4}-\\d{2}-\\d{2})\\s+(.{1,980})");
    private static final Pattern ENTRY = Pattern.compile("(普通|钢铁)([1-9]|1[0-9]|2[01])=([^=；;]{1,100})");
    private static final Pattern TARGET = Pattern
        .compile("(普通|钢铁(?:之路)?)\\s*第?([1-9]|1[0-9]|2[01])层(?:\\s*奖励)?(?:(?:\\s*(?:为|[:：])\\s*|\\s+)(.{1,100}))?");
    /** 使用当前有效候选和原补录校验。 */
    @Resource
    private WarframeDescendiaService warframeDescendiaService;

    /** {@inheritDoc} */
    @Override
    public ReplyBlock.HtmlData<?> usage(CommandInvocation invocation) {
        return ReplyBlock.HtmlData.usage("「%s 普通 第2层 奖励为 物品全名」，或附奖励截图。批量用「周一日期 普通2=物品名；钢铁6=物品名」，日期用 YYYY-MM-DD。"
            .formatted(invocation.matchedAlias()));
    }

    /** {@inheritDoc} */
    @Override
    RotationProposalDTO<?> prepareProposal(String arguments, WarframeRotationScreenshot screenshot) {
        Matcher batch = BATCH.matcher(arguments);
        if (batch.matches()) {
            BusinessAssert.isTrue(screenshot == null, WarframeWorldStateErrorCode.DESCENDIA_BATCH_INVALID);
            List<DescendiaEntryDTO> entries = new ArrayList<>();
            for (String item : batch.group(2).split("[；;]", -1)) {
                Matcher entry = ENTRY.matcher(item.strip());
                BusinessAssert.isTrue(entry.matches(), WarframeWorldStateErrorCode.DESCENDIA_BATCH_INVALID);
                entries.add(new DescendiaEntryDTO(Integer.parseInt(entry.group(2)),
                    "普通".equals(entry.group(1)) ? "normal" : "steelPath", entry.group(3).strip()));
            }
            return warframeDescendiaService.prepareMissingRewards(batch.group(1), entries);
        }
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
