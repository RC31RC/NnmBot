package com.nnm.bot.mcp.mapper;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.ReplyAction;
import com.nnm.bot.core.plugin.api.ReplyBlock;

/** MCP 的命令回执边界。只依赖公共回复协议，不识别某个游戏、命令或图片模板的类型。 */
public final class AgentCommandResultMapper {
    /** 无状态投影。 */
    private AgentCommandResultMapper() {}

    /** 在命令资源释放前提取正文、公开链接及业务字段。附件、按钮回调与模板转换函数均留在 Java 内部。 */
    public static ObjectNode toolResult(ObjectMapper objectMapper, CommandResult result) {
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
        return output;
    }

    /** 写操作确认只返回简短回执，避免把个人订阅列表带入确认消息。只读查询保留原始结构。 */
    public static ObjectNode confirmation(ObjectNode result) {
        JsonNode first = result.path("blocks").path(0);
        String message =
            first.path("text").asText(first.path("data").path("title").asText(result.path("message").asText("操作未完成")));
        return result.objectNode().put("status", result.path("status").asText("REJECTED")).put("message", message);
    }
}
