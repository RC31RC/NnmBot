package com.nnm.bot.warframe.plugin.runtime.riven;

import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.runtime.constant.WarframeRivenErrorCode;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenReviewDTO;
import com.nnm.bot.warframe.runtime.service.riven.WarframeRivenReviewService;
import jakarta.annotation.Resource;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;

/** 依赖公共命令准入和角色策略，任何入口均不接受参数指定操作者。 */
@Slf4j
@BotPluginCommand(code = WarframeCommandCodes.RIVEN_MARKET_UPLOAD, matchType = MatchType.PREFIX, readOnly = false)
public final class RivenMarketUploadPlugin extends BotPlugin<WarframeRivenReviewDTO> {
    private static final Pattern INPUT = Pattern.compile("(.{1,100}?)\\s+正面[：:\\s]+(.+?)\\s+负面[：:\\s]+(.+)");
    /** 家族核验与发布。 */
    @Resource
    private WarframeRivenReviewService warframeRivenReviewService;

    /** {@inheritDoc} */
    @Override
    public ReplyBlock.HtmlData<?> usage(CommandInvocation invocation) {
        return ReplyBlock.HtmlData
            .usage(invocation.matchedAlias() + " 使用武器全名，正面五项，负面最多五项（空榜填“无”），按推荐顺序填写。所有群共享，有效期 30 天。");
    }

    /** {@inheritDoc} 仅直接命令接受手工录入格式。 */
    @Override
    public WarframeRivenReviewDTO parse(CommandInvocation invocation) {
        Matcher matcher = INPUT.matcher(invocation.arguments().strip());
        BusinessAssert.isTrue(matcher.matches(), WarframeRivenErrorCode.REVIEW_INVALID);
        return new WarframeRivenReviewDTO(matcher.group(1), List.of(matcher.group(2).split("[、,，]", -1)),
            "无".equals(matcher.group(3).strip()) ? List.of() : List.of(matcher.group(3).split("[、,，]", -1)), "群内手工核验",
            List.of(), null, null, UUID.randomUUID().toString().replace("-", ""));
    }

    /** {@inheritDoc} */
    @Override
    public CommandResult handle(CommandInvocation invocation, WarframeRivenReviewDTO review) {
        BusinessAssert.isTrue(invocation.context().isMcpCommand() == (review.round() != null),
            WarframeRivenErrorCode.REVIEW_INVALID);
        String slug = warframeRivenReviewService.publish(review);
        log.info("紫卡热门榜已更新 trace={} 家族={} 操作={}", invocation.context().traceId(), slug, review.operation());
        return CommandResult.text("已更新 " + slug + " 家族市场热门词条，有效期 30 天。");
    }
}
