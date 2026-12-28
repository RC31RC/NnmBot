package com.nnm.bot.warframe.plugin.runtime.worldstate;

import java.util.stream.Collectors;
import java.util.Optional;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.core.messaging.CommandTriggerLookup;
import cn.hutool.core.util.ObjUtil;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.warframe.runtime.mapper.worldstate.WarframeWorldStateDisplayMapper;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateCommandVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeReferenceProjectionEnrichmentService;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeWorldStateService;
import jakarta.annotation.Resource;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * WorldStateDTO 命令的公共业务适配层。
 *
 * <p>
 * 当前状态来自官方运行时快照；展示时使用已采纳静态官方关系树作代码簿。 没有对应定义的引用保留为未解析值，不从旧社区投影推测。
 * </p>
 */
public abstract class AbstractWorldStateCommandPlugin extends BotPlugin<Void> {
    /** 从已发布的命令配置读取关联入口。 */
    @Resource
    private CommandTriggerLookup commandTriggerLookup;

    private static final List<String> FISSURE_COMMANDS =
        List.of(WarframeCommandCodes.FISSURES, WarframeCommandCodes.STEEL_FISSURES, WarframeCommandCodes.VOID_STORMS);

    /** 裂隙卡仅展示当前可用的其他模式，关闭的入口不进入模板。 */
    @Override
    public String resultUsage(CommandInvocation invocation) {
        if (!FISSURE_COMMANDS.contains(invocation.commandCode()))
            return null;
        String links = FISSURE_COMMANDS.stream().filter(code -> !code.equals(invocation.commandCode()))
            .map(commandTriggerLookup::find).flatMap(Optional::stream).map(trigger -> "「" + trigger + "」")
            .collect(Collectors.joining());
        return links.isEmpty() ? null : "另查" + links;
    }

    private final Function<WorldStateDTO, WarframeWorldStateCommandVO> handler;

    /** 最新有效的官方世界状态快照。 */
    @Resource
    private WarframeWorldStateService warframeWorldStateService;

    /** 与管理端共用的引用解析与图片补全。 */
    @Resource
    private WarframeReferenceProjectionEnrichmentService warframeReferenceProjectionEnrichmentService;

    /**
     * 构造基础世界状态命令插件，并保存初始化参数。
     *
     * @param handler 处理器。
     */
    protected AbstractWorldStateCommandPlugin(Function<WorldStateDTO, WarframeWorldStateCommandVO> handler) {
        this.handler = Objects.requireNonNull(handler, "handler must not be null");
    }

    /**
     * 根据命令参数调用业务服务并组装命令结果。
     *
     * @param invocation 命令执行上下文，包含用户、作用域和已匹配参数。
     * @return 命令处理结果，包含文本、展示对象或明确的输入错误。
     */
    @Override
    public CommandResult handle(CommandInvocation invocation, Void parsed) {
        WorldStateDTO state = warframeWorldStateService.getCurrentState();
        if (ObjUtil.isNull(state)) {
            return unavailable("Warframe 世界状态暂时还没有加载，请稍后再试");
        }
        WarframeWorldStateCommandVO warframeWorldStateCommand = warframeReferenceProjectionEnrichmentService
            .enrichCommand(state, handler.apply(state), invocation.commandCode());
        if (ObjUtil.isNull(warframeWorldStateCommand)) {
            return unavailable("当前没有可用数据");
        }
        // 先统一解析，再从完整投影提取玩家需要的内容。
        WarframeWorldStateVO stateView = WarframeWorldStateDisplayMapper.from(invocation.commandCode(),
            warframeWorldStateCommand.data(), warframeWorldStateCommand.unresolvedReferences());
        return CommandResult.htmlWithTemplate(stateView, WarframeWorldStateDisplayMapper::templateData);
    }

    /**
     * 返回{@code unavailable}。
     *
     * @param notice 通知
     * @return 包含业务状态和待回复内容的命令结果
     */
    private static CommandResult unavailable(String notice) {
        return CommandResult.htmlWithFallback(Map.of("items", List.of(), "notice", notice), notice);
    }
}
