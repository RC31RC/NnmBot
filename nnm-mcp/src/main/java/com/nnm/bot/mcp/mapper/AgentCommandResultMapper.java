package com.nnm.bot.mcp.mapper;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.nnm.bot.core.messaging.constant.BotMessageConstants.CommandDisplay;
import com.nnm.bot.core.messaging.model.RelatedCommand;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.ReplyAction;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandResultStatus;
import com.nnm.bot.core.plugin.constant.CommandPresentationConstants.ParameterType;
import com.nnm.bot.mcp.constant.AgentTool;
import com.nnm.bot.warframe.constant.WarframeCommandInputConstants;
import java.util.HashSet;
import java.util.Set;

/** MCP 的命令回执边界。复用命令回复协议，不依赖图片模板或渠道按钮实现。 */
public final class AgentCommandResultMapper {
    /** 无状态投影。 */
    private AgentCommandResultMapper() {}

    /** 在命令资源释放前提取正文、公开链接及业务字段。附件、按钮回调与模板转换函数均留在 Java 内部。 */
    public static ObjectNode toolResult(ObjectMapper objectMapper, String commandCode, CommandResult result) {
        ObjectNode output = objectMapper.createObjectNode().put("status", result.status().name());
        ArrayNode blocks = output.putArray("blocks");
        for (ReplyBlock block : result.blocks()) {
            if (block instanceof ReplyBlock.Text text)
                blocks.addObject().put("text", text.content());
            else if (block instanceof ReplyBlock.Markdown markdown)
                blocks.addObject().put("text", markdown.plainTextContent());
            else if (block instanceof ReplyBlock.HtmlData<?> html)
                blocks.addObject().set("data", objectMapper.valueToTree(html.data()));
            else if (block instanceof ReplyBlock.Actions actions && !blocks.isEmpty()) {
                // 文章链接跟随所属正文，不能将提交命令的交互按钮当成模型指令。
                ObjectNode article = (ObjectNode)blocks.get(blocks.size() - 1);
                for (ReplyAction action : actions.items()) {
                    if (action instanceof ReplyAction.Link link && link.value().startsWith("https://"))
                        article.withArray("links").addObject().put("title", link.label()).put("href", link.value());
                }
            }
        }
        if (result.status() == CommandResultStatus.INTERACTION) {
            if (AgentTool.supportsChoice(commandCode))
                appendChoices(commandCode, result, output);
            output.put("message", confirmation(output).path("message").asText());
        }
        return output;
    }

    /**
     * 复用原选择按钮已经消歧的查询参数，保留批量清单、词条等上下文。按参数去重，允许同名不同物品。 只交付业务参数，不传触发词、回调或执行凭证。续查仍须在新委托中通过原工具校验。
     */
    private static void appendChoices(String commandCode, CommandResult result, ObjectNode output) {
        Set<String> seen = new HashSet<>();
        for (ReplyBlock block : result.blocks()) {
            if (!(block instanceof ReplyBlock.Navigation navigation))
                continue;
            for (RelatedCommand link : navigation.commands()) {
                if (link.display() != CommandDisplay.REQUIRED || !link.targetCode().equals(commandCode)
                    || link.arguments().size() != 1)
                    continue;
                RelatedCommand.Argument argument = link.arguments().getFirst();
                if (argument.parameter().type() != ParameterType.QUERY || !"query".equals(argument.parameter().name())
                    || argument.value().length() > WarframeCommandInputConstants.MAX_QUERY_LENGTH
                    || !seen.add(argument.value()))
                    continue;
                output.withArray("choices").addObject().put("label", link.title()).put("query", argument.value());
            }
        }
    }

    /** 写操作确认只返回简短回执，避免把个人订阅列表带入确认消息。只读查询保留原始结构。 */
    public static ObjectNode confirmation(ObjectNode result) {
        JsonNode first = result.path("blocks").path(0);
        String message =
            first.path("text").asText(first.path("data").path("title").asText(result.path("message").asText("操作未完成")));
        return result.objectNode().put("status", result.path("status").asText("REJECTED")).put("message", message);
    }
}
