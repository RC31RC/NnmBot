package com.nnm.bot.core.group.plugin.system;

import com.nnm.bot.core.group.constant.FencingConstants.Action;
import com.nnm.bot.core.group.constant.FencingTemplateScene;
import com.nnm.bot.core.group.pojo.dto.FencingMoveDTO;
import com.nnm.bot.core.group.pojo.dto.FencingOutcomeDTO;
import com.nnm.bot.core.group.service.FencingService;
import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.constant.CommandTemplateScene;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.core.plugin.constant.SystemCommandCodes;
import jakarta.annotation.Resource;
import java.util.List;

/** 一个入口解析群内击剑操作，目标为单个群成员提及。 */
@BotPluginCommand(code = SystemCommandCodes.FENCING, matchType = MatchType.PREFIX, readOnly = false)
public class FencingPlugin extends BotPlugin<FencingMoveDTO> {
    /** 在同一群组内处理对战、金币和道具。 */
    @Resource
    private FencingService fencingService;

    /** 裸命令返回规则。 */
    @Override
    public boolean handlesEmptyArguments() {
        return true;
    }

    /** 多余参数不能被静默忽略，尤其不能导致误购买。 */
    @Override
    public FencingMoveDTO parse(CommandInvocation invocation) {
        String[] parts = invocation.arguments().strip().split("\\s+");
        List<String> mentions = invocation.context().mentionedMemberIds();
        FencingMoveDTO invalid = new FencingMoveDTO(Action.INVALID, 0, null);
        if (mentions.size() > 1 || mentions.contains("all") || mentions.stream().anyMatch(String::isBlank))
            return invalid;
        String mentioned = mentions.isEmpty() ? null : mentions.getFirst();
        if ("购买".equals(parts[0]) || "使用".equals(parts[0])) {
            if (parts.length != 2 || !parts[1].matches("#?[1-9][0-9]{0,17}"))
                return invalid;
            long itemId = Long.parseLong(parts[1].replace("#", ""));
            if ("购买".equals(parts[0]))
                return mentioned == null ? new FencingMoveDTO(Action.BUY, itemId, null) : invalid;
            return new FencingMoveDTO(Action.USE, itemId, mentioned);
        }
        if (parts.length != 1)
            return invalid;
        if (mentioned != null) {
            Action action = switch (parts[0]) {
                case "", "挑战" -> Action.DUEL;
                case "查看" -> Action.PROFILE;
                default -> Action.INVALID;
            };
            return new FencingMoveDTO(action, 0, mentioned);
        }
        Action action = switch (parts[0]) {
            case "", "帮助", "规则", "说明" -> Action.HELP;
            case "领取", "领取牛子" -> Action.JOIN;
            case "查看" -> Action.PROFILE;
            case "排行", "榜单" -> Action.RANK;
            case "商店", "道具" -> Action.SHOP;
            case "背包" -> Action.BAG;
            case "查看性奴", "契约" -> Action.LIST;
            default -> Action.INVALID;
        };
        return new FencingMoveDTO(action, 0, null);
    }

    /** 失败结果不参与命令成本和奖励结算。 */
    @Override
    public CommandResult handle(CommandInvocation invocation, FencingMoveDTO move) {
        FencingOutcomeDTO outcome = fencingService.play(invocation.context(), move, invocation.matchedAlias());
        if (outcome.card() != null) {
            CommandTemplateScene scene = switch (move.action()) {
                case HELP -> CommandTemplateScene.Common.USAGE;
                case SHOP -> FencingTemplateScene.SHOP;
                case BAG -> FencingTemplateScene.BAG;
                case RANK -> FencingTemplateScene.RANK;
                default -> throw new IllegalStateException("未登记的击剑卡片场景");
            };
            CommandResult card =
                CommandResult.of(List.of(new ReplyBlock.HtmlData<>(scene, outcome.card(), outcome.message())));
            return move.action() == Action.RANK ? card.withoutInvokerMention() : card;
        }
        ReplyBlock.Text text = new ReplyBlock.Text(outcome.message(), false, outcome.mentions());
        return outcome.successful() ? CommandResult.of(List.of(text)) : CommandResult.rejected(text);
    }
}
