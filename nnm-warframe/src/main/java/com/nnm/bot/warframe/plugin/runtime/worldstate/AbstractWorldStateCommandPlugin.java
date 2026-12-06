package com.nnm.bot.warframe.plugin.runtime.worldstate;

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

    private final Function<WorldStateDTO, WarframeWorldStateCommandVO> handler;

    /** 最新有效的官方世界状态快照。 */
    @Resource
    private WarframeWorldStateService worldStateService;

    /** 与管理端共用的名称、错误状态和图片补全。 */
    @Resource
    private WarframeReferenceProjectionEnrichmentService projectionEnricher;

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
        WorldStateDTO state = worldStateService.getCurrentState();
        if (ObjUtil.isNull(state)) {
            return unavailable("Warframe 世界状态暂时还没有加载，请稍后再试");
        }
        WarframeWorldStateCommandVO warframeWorldStateCommand =
            projectionEnricher.enrich(handler.apply(state), invocation.commandCode());
        if (ObjUtil.isNull(warframeWorldStateCommand)) {
            return unavailable("当前没有可用数据");
        }
        // 引用解析后才选择用户展示字段；不要将抓取元数据及订阅匹配标识交给渲染渠道。
        return CommandResult.html(WarframeWorldStateDisplayMapper.from(invocation.commandCode(),
            warframeWorldStateCommand.data(), warframeWorldStateCommand.unresolvedReferences()));
    }

    /**
     * 返回{@code unavailable}。
     *
     * @param notice 通知
     * @return 包含业务状态和待回复内容的命令结果
     */
    private static CommandResult unavailable(String notice) {
        return CommandResult.htmlWithFallback(new WarframeWorldStateVO(List.of(), notice, List.of(), List.of()),
            notice);
    }
}
