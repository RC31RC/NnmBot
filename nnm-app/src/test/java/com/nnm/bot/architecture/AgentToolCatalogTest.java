package com.nnm.bot.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.nnm.bot.mcp.constant.AgentTool;
import com.nnm.bot.warframe.constant.WarframeCatalogSection;
import java.util.Arrays;
import java.util.Map;
import com.nnm.bot.warframe.plugin.WarframePluginCommandCatalog;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** 命令目录变动时要求重新审核工具范围，防止遗漏查询或误开放系统命令。 */
class AgentToolCatalogTest {
    /** 按工具与实际命令的编码核对覆盖面。每条命令只提供一个工具，资料类型由同一个参数列举。 */
    @Test
    void coversOnlyReviewedWarframeCommands() {
        Set<String> commands = new WarframePluginCommandCatalog().entries().keySet();
        assertThat(AgentTool.values()).extracting(AgentTool::getCode).doesNotHaveDuplicates().doesNotContain("sign-in",
            "fencing", "bind", "help", "status", "jm");
        assertThat(AgentTool.values()).filteredOn(tool -> !tool.refresh()).extracting(AgentTool::getCode)
            .containsExactlyInAnyOrderElementsOf(commands);
        Map<String, Object> tool = AgentTool.CATALOG.definition(null, 0, "");
        Map<?, ?> schema = (Map<?, ?>)tool.get("inputSchema");
        Map<?, ?> properties = (Map<?, ?>)schema.get("properties");
        Map<?, ?> type = (Map<?, ?>)properties.get("type");
        assertThat(type.get("enum")).isEqualTo(Arrays.stream(WarframeCatalogSection.values()).map(Enum::name).toList());
    }
}
