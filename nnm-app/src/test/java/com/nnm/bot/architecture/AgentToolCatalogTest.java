package com.nnm.bot.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.nnm.bot.mcp.constant.AgentTool;
import com.nnm.bot.warframe.plugin.WarframePluginCommandCatalog;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** 命令目录变动时要求重新审核工具范围，防止遗漏查询或误开放系统命令。 */
class AgentToolCatalogTest {
    /** 按工具与实际命令的编码核对覆盖面。Wiki 本身也接收结构化参数，额外视图不算独立命令。 */
    @Test
    void coversOnlyReviewedWarframeCommands() {
        Set<String> commands = new WarframePluginCommandCatalog().entries().keySet();
        assertThat(AgentTool.values()).extracting(AgentTool::getCode).doesNotHaveDuplicates().doesNotContain("sign-in",
            "fencing", "bind", "help", "status", "jm");
        assertThat(AgentTool.values()).filteredOn(tool -> !tool.refresh()).extracting(AgentTool::commandCode)
            .isSubsetOf(commands);
        assertThat(AgentTool.values()).filteredOn(tool -> !tool.refresh() && tool.getCode().equals(tool.commandCode()))
            .extracting(AgentTool::getCode).containsExactlyInAnyOrderElementsOf(commands);
    }
}
