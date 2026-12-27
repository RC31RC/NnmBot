package com.nnm.bot.core.plugin.registry;

import com.nnm.bot.core.plugin.api.PagedCommand;
import com.nnm.bot.core.plugin.api.CommandPage;
import cn.hutool.core.text.CharSequenceUtil;

import java.util.Map.Entry;
import java.lang.Character.UnicodeScript;
import cn.hutool.core.util.ObjUtil;

import com.nnm.bot.core.plugin.constant.CommandBoundaryPolicy;
import com.nnm.bot.core.plugin.constant.CommandTemplateScene;
import com.nnm.bot.core.plugin.constant.CommandTemplateScene.Common;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandCatalog;
import com.nnm.bot.core.plugin.api.CommandSpecification;
import com.nnm.bot.core.plugin.api.CommandMetadataDTO;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandErrorCode;
import com.nnm.bot.core.plugin.api.CommandConfigurationProvider;
import com.nnm.bot.core.plugin.api.CommandDefinitionDTO;
import com.nnm.bot.core.plugin.api.CommandDescriptor;
import com.nnm.bot.core.plugin.api.CommandExecutionConfigurationDTO;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandTargetDTO;
import com.nnm.bot.core.plugin.execution.CommandMatch;
import com.nnm.bot.core.plugin.api.CommandTrigger;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.LongSupplier;
import java.util.stream.Collectors;

/**
 * 将静态插件实现和数据库命令定义合并为运行时索引。
 */
@Slf4j
@Component
public class CommandRegistry {
    private static final long CONFIGURATION_MAX_AGE_NANOS = Duration.ofMinutes(2).toNanos();
    private final ReentrantLock refreshLock = new ReentrantLock();
    /** 单调时钟用于限制快照年龄，节点校时不改变过期边界。 */
    private LongSupplier nanoTime = System::nanoTime;

    @Resource
    private List<BotPlugin<?>> botPlugins;
    @Resource
    private List<CommandCatalog> commandCatalogs;
    @Resource
    private ObjectProvider<CommandConfigurationProvider> commandConfigurationProviderLookup;

    /**
     * 匹配线程始终读取完整的不可变快照，刷新失败或刷新进行中都不会暴露半成品索引。
     */
    private volatile Snapshot snapshot = Snapshot.EMPTY;

    /** 初始化命令注册表的运行状态与依赖资源。 */
    @PostConstruct
    void initialize() {
        this.refresh();
    }

    /**
     * 完整构建成功后发布并续期，即使配置内容相同。失败时旧快照继续使用至原截止时间。
     */
    public void refresh() {
        refreshLock.lock();
        try {
            Snapshot previous = snapshot;
            // 从本轮加载开始计龄，慢查询不会延长其实已过期的数据。
            Snapshot replacement = buildSnapshot(nanoTime.getAsLong());
            snapshot = replacement;
            Set<String> unbound = replacement.unboundDatabaseCommands();
            if (!unbound.isEmpty() && !unbound.equals(previous.unboundDatabaseCommands())) {
                log.warn("Enabled database commands have no BotPluginCommand implementation: {}",
                    unbound.stream().sorted().toList());
            }
            if (!previous.commands().equals(replacement.commands())) {
                log.info("Registered {} bot commands: {}", replacement.commands().size(),
                    replacement.commands().stream().map(command -> command.descriptor().code()).toList());
            }
        } finally {
            refreshLock.unlock();
        }
    }

    /**
     * 先执行完整文本的精确索引查找，再按别名长度匹配前缀命令。
     *
     * <p>
     * 参数边界由每个触发词的 {@link CommandBoundaryPolicy} 决定，因此英文命令 不会误匹配普通单词，允许中文紧邻参数的命令也无需在插件中重复切字符串。
     * </p>
     */
    public Optional<CommandMatch> match(BotMessageContext context) {
        Objects.requireNonNull(context, "context must not be null");
        String message = normalize(context.message());
        if (CharSequenceUtil.isEmpty(message)) {
            return Optional.empty();
        }

        Snapshot current = activeSnapshot();
        Lookup exact = current.exactCommands().get(message);
        if (ObjUtil.isNotNull(exact)) {
            return Optional.of(toMatch(context, exact, ""));
        }
        // 完整别名优先。只对声明支持翻页的查询移除后缀，普通插件仍接收完整参数。
        String query = CommandPage.withoutSuffix(message);
        if (!query.equals(message)) {
            Lookup paged = current.exactCommands().get(query);
            if (paged != null && paged.command().plugin() instanceof PagedCommand)
                return Optional.of(toMatch(context, paged, ""));
        }
        for (Lookup lookup : current.prefixCommands()) {
            String input = lookup.command().plugin() instanceof PagedCommand ? query : message;
            String arguments = prefixArguments(input, lookup.normalizedAlias(), lookup.boundaryPolicy());
            if (arguments == null)
                continue;
            try {
                if (lookup.command().plugin().acceptsArguments(arguments))
                    return matchArguments(current, context, lookup, arguments);
            } catch (RuntimeException failure) {
                log.warn("命令参数匹配失败 命令={}", lookup.command().descriptor().code(), failure);
            }
        }
        // 精确和普通前缀优先。快照只索引显式开启前置参数的命令，未开启的触发词不增加扫描成本。
        for (Lookup lookup : current.leadingCommands()) {
            try {
                BotPlugin<?> plugin = lookup.command().plugin();
                String arguments =
                    leadingArguments(plugin instanceof PagedCommand ? query : message, lookup.normalizedAlias(),
                        lookup.boundaryPolicy(), plugin, lookup.command().descriptor().matchType());
                if (arguments != null)
                    return matchArguments(current, context, lookup, arguments);
            } catch (RuntimeException failure) {
                log.warn("前置参数校验失败 命令={}", lookup.command().descriptor().code(), failure);
            }
        }
        return Optional.empty();
    }

    /** 子命令与直接输入共用目标命令的权限、实例、限频和积分配置。不能回落到原命令执行。 */
    private static Optional<CommandMatch> matchArguments(Snapshot current, BotMessageContext context, Lookup lookup,
        String arguments) {
        RuntimeCommand source = lookup.command();
        CommandTargetDTO route = arguments.isEmpty() ? null : source.plugin().argumentTarget(arguments);
        if (route == null)
            return Optional.of(toMatch(context, lookup, arguments));
        RuntimeCommand target = current.commandsByCode().get(normalize(route.code()));
        if (!source.configuration().enabled() || target == null || !target.configuration().enabled()
            || target.descriptor().matchType() != MatchType.PREFIX
            || !target.plugin().acceptsArguments(route.arguments()))
            return Optional.empty();
        CommandDescriptor descriptor = target.descriptor();
        return Optional.of(new CommandMatch(target,
            new CommandInvocation(context, descriptor.code(), descriptor.preferredTrigger(), route.arguments())));
    }

    /** 保存配置时复用实际匹配规则，避免新触发词截走已经有效的前置查询。 */
    public static boolean matchesLeadingTrigger(BotPlugin<?> plugin, CommandTrigger trigger, String candidate) {
        BotPluginCommand annotation = AnnotationUtils.findAnnotation(plugin.getClass(), BotPluginCommand.class);
        String input = normalize(candidate);
        return leadingArguments(plugin instanceof PagedCommand ? CommandPage.withoutSuffix(input) : input,
            normalize(trigger.name()), trigger.boundaryPolicy(), plugin, annotation.matchType()) != null;
    }

    /** 字面查找避免用管理端输入拼接正则；两侧边界都通过才交给插件整串校验。 */
    private static String leadingArguments(String message, String alias, CommandBoundaryPolicy boundary,
        BotPlugin<?> plugin, MatchType matchType) {
        int index = message.indexOf(alias);
        if (index <= 0 || !allowsBoundary(boundary, message.codePointBefore(index)))
            return null;
        int end = index + alias.length();
        // 精确命令即便显式开启前置，也不接收触发词后的普通文本。
        if (end < message.length()
            && (matchType == MatchType.EXACT || !allowsBoundary(boundary, message.codePointAt(end))))
            return null;
        String before = CharSequenceUtil.trim(message.substring(0, index));
        String after = CharSequenceUtil.trim(message.substring(end));
        String arguments = after.isEmpty() ? before : before + " " + after;
        return plugin.acceptsLeadingArguments(arguments) ? arguments : null;
    }

    /**
     * 提供可供展示或选择的命令。
     *
     * @return 可供展示或选择的命令
     */
    public List<RuntimeCommand> commands() {
        return activeSnapshot().commands();
    }

    /**
     * 按命令分发顺序返回已经注册的插件。
     *
     * @return 匹配到的机器人插件列表
     */
    public List<? extends BotPlugin<?>> plugins() {
        return snapshot.commands().stream().map(RuntimeCommand::plugin).toList();
    }

    /**
     * 返回所有静态插件实现，管理端可用它检查数据库命令配置是否完整。
     */
    public List<BotPlugin<?>> allPlugins() {
        return botPlugins.stream().filter(Objects::nonNull)
            .sorted(Comparator.comparingInt((BotPlugin<?> plugin) -> metadata(plugin).order())
                .thenComparing(plugin -> normalize(metadata(plugin).code())))
            .toList();
    }

    /**
     * 返回插件。
     *
     * @param code 协议或业务定义中的编码
     * @return 匹配到的结果，找不到时为空
     */
    public Optional<BotPlugin<?>> plugin(String code) {
        if (ObjUtil.isNull(code)) {
            return Optional.empty();
        }
        String normalized = normalize(code);
        return allPlugins().stream().filter(plugin -> normalize(metadata(plugin).code()).equals(normalized))
            .findFirst();
    }

    /**
     * 返回插件声明的稳定元数据，供管理端展示和运行时注册使用。
     */
    public CommandMetadataDTO metadata(BotPlugin<?> plugin) {
        Objects.requireNonNull(plugin, "plugin must not be null");
        BotPluginCommand annotation = AnnotationUtils.findAnnotation(plugin.getClass(), BotPluginCommand.class);
        if (annotation == null)
            throw new SystemException(CommandErrorCode.COMMAND_CONFIGURATION_INVALID,
                "BotPlugin 缺少 @BotPluginCommand：" + plugin.getClass().getName());
        String code = requireText(annotation.code(), "plugin code");
        CommandCatalog owner = catalog(code)
            .orElseThrow(() -> new SystemException(CommandErrorCode.COMMAND_CONFIGURATION_INVALID, "命令缺少目录声明：" + code));
        CommandSpecification definition = owner.entries().get(code);
        if (definition == null || !code.equals(definition.code()))
            throw new SystemException(CommandErrorCode.COMMAND_CONFIGURATION_INVALID, "目录索引与命令定义编码不一致：" + code);
        validateScenes(code, annotation.matchType(), definition.templateScenes());
        return new CommandMetadataDTO(code, requireText(definition.displayName(), "plugin name"),
            requireText(owner.gameCode(), "plugin gameCode"), annotation.matchType(), definition.order(),
            annotation.readOnly());
    }

    /**
     * 按稳定命令编码读取模块枚举声明的模板场景，供命令执行与管理端绑定共用。
     *
     * @param code 命令编码
     * @return 按展示顺序排列的场景，未知命令无场景
     */
    public List<CommandTemplateScene> templateScenes(String code) {
        String key = normalize(code);
        return catalog(key).map(owner -> owner.entries().get(key).templateScenes()).orElseGet(List::of);
    }

    /** 后台维护属于命令自身的约束，不能被渠道角色或可编辑的权限备注覆盖。 */
    public String maintenancePermission(String code) {
        String key = normalize(code);
        return catalog(key).map(owner -> owner.entries().get(key).maintenancePermission()).orElse("");
    }

    /** 从模块目录读取已注册命令所属的帮助分组。 */
    public String helpSection(String code) {
        String key = normalize(code);
        return catalog(key).orElseThrow().entries().get(key).helpSection();
    }

    /**
     * 返回目录。
     *
     * @param code 协议或业务定义中的编码
     * @return 匹配到的结果，找不到时为空
     */
    private Optional<CommandCatalog> catalog(String code) {
        CommandCatalog owner = null;
        for (CommandCatalog commandCatalog : commandCatalogs) {
            if (!commandCatalog.entries().containsKey(code))
                continue;
            if (owner != null)
                throw new SystemException(CommandErrorCode.COMMAND_CONFIGURATION_INVALID, "命令目录编码重复：" + code);
            owner = commandCatalog;
        }
        return Optional.ofNullable(owner);
    }

    /**
     * 校验{@code Scenes}。
     *
     * @param code 协议或业务定义中的编码
     * @param matchType 匹配结果类型
     * @param scenes {@code scenes}
     */
    private static void validateScenes(String code, MatchType matchType, List<CommandTemplateScene> scenes) {
        if (scenes.stream()
            .anyMatch(scene -> scene.code() == null || !scene.code().matches("[a-z][a-z0-9-]{0,47}")
                || CharSequenceUtil.isBlank(scene.label()))
            || scenes.stream().map(CommandTemplateScene::code).distinct().count() != scenes.size()
            || matchType == MatchType.EXACT && scenes.stream().anyMatch(scene -> scene != Common.PRIMARY)) {
            throw new SystemException(CommandErrorCode.COMMAND_CONFIGURATION_INVALID, "命令模板场景配置无效：" + code);
        }
    }

    /** 管理端识别可配置命令时可读取上次索引的元数据；命令执行由有效期内的配置决定。 */
    public List<CommandDescriptor> descriptors() {
        return snapshot.commands().stream().map(RuntimeCommand::descriptor).toList();
    }

    /**
     * 返回命令。
     *
     * @param code 协议或业务定义中的编码
     * @return 匹配到的结果，找不到时为空
     */
    public Optional<RuntimeCommand> command(String code) {
        if (ObjUtil.isNull(code)) {
            return Optional.empty();
        }
        return Optional.ofNullable(activeSnapshot().commandsByCode().get(normalize(code)));
    }

    /**
     * 计算或读取大小。
     *
     * @return 大小
     */
    public int size() {
        return activeSnapshot().commands().size();
    }

    /**
     * 返回有效快照。
     *
     * @return 快照
     */
    private Snapshot activeSnapshot() {
        Snapshot current = snapshot;
        return nanoTime.getAsLong() - current.loadedAtNanos() < CONFIGURATION_MAX_AGE_NANOS ? current : Snapshot.EMPTY;
    }

    /**
     * 构建快照。
     *
     * @param loadedAtNanos 已加载的时间纳秒
     * @return 快照
     */
    private Snapshot buildSnapshot(long loadedAtNanos) {
        Objects.requireNonNull(this.botPlugins, "botPlugins must not be null");
        Map<String, BotPlugin<?>> pluginsByCode = new LinkedHashMap<>();
        this.botPlugins.stream().filter(Objects::nonNull)
            .sorted(Comparator.comparingInt((BotPlugin<?> plugin) -> metadata(plugin).order())
                .thenComparing(plugin -> normalize(metadata(plugin).code())))
            .forEach(plugin -> registerPlugin(pluginsByCode, plugin));
        log.debug("Discovered {} BotPlugin implementations: {}", pluginsByCode.size(), pluginsByCode.keySet());

        CommandConfigurationProvider commandConfigurationProvider =
            this.commandConfigurationProviderLookup.getIfAvailable();
        Map<String, CommandDefinitionDTO> definitions = ObjUtil.isNull(commandConfigurationProvider) ? Map.of()
            : Objects.requireNonNullElse(commandConfigurationProvider.loadAll(), Map.of());
        Map<String, CommandDefinitionDTO> definitionsByCode = new HashMap<>();
        definitions.forEach((key, definition) -> {
            if (ObjUtil.isNotNull(definition)) {
                CommandDefinitionDTO previous = definitionsByCode.put(normalize(definition.code()), definition);
                if (ObjUtil.isNotNull(previous)) {
                    throw new IllegalStateException("Duplicate database command code: " + definition.code());
                }
            }
        });
        log.debug("Loaded {} database command definitions", definitionsByCode.size());

        List<RuntimeCommand> commands = new ArrayList<>();
        Map<String, RuntimeCommand> commandsByCode = new LinkedHashMap<>();
        Map<String, Lookup> allLookupNames = new HashMap<>();
        Map<String, Lookup> exactCommands = new HashMap<>();
        List<Lookup> prefixCommands = new ArrayList<>();
        List<Lookup> leadingCommands = new ArrayList<>();

        for (Entry<String, BotPlugin<?>> entry : pluginsByCode.entrySet()) {
            BotPlugin<?> plugin = entry.getValue();
            CommandMetadataDTO metadata = metadata(plugin);
            CommandDefinitionDTO definition = definitionsByCode.remove(entry.getKey());
            if (ObjUtil.isNull(definition)) {
                // 插件是稳定实现，数据库只负责覆盖可变配置；未配置时使用安全默认值。
                definition = defaultDefinition(plugin);
                log.debug("Bot plugin [{}] has no database command definition; using defaults",
                    metadata(plugin).code());
            }
            CommandExecutionConfigurationDTO configuration = definition.configuration();
            CommandDescriptor descriptor = new CommandDescriptor(definition.code(), definition.name(),
                configuration.triggers(), definition.description(), configuration.permissionOverride(),
                metadata.matchType(), metadata.order(), definition.preferredTrigger());
            RuntimeCommand runtimeCommand = new RuntimeCommand(plugin, descriptor, configuration, metadata.readOnly());
            commands.add(runtimeCommand);
            commandsByCode.put(entry.getKey(), runtimeCommand);
            for (CommandTrigger trigger : descriptor.lookupTriggers()) {
                Lookup lookup =
                    new Lookup(runtimeCommand, trigger.name(), normalize(trigger.name()), trigger.boundaryPolicy());
                registerLookup(allLookupNames, lookup);
                if (configuration.enabled() && configuration.leadingArgumentsEnabled())
                    leadingCommands.add(lookup);
                if (descriptor.matchType() == MatchType.EXACT) {
                    exactCommands.put(lookup.normalizedAlias(), lookup);
                } else {
                    prefixCommands.add(lookup);
                }
            }
        }

        Set<String> unbound =
            definitionsByCode.values().stream().filter(definition -> definition.configuration().enabled())
                .map(CommandDefinitionDTO::code).collect(Collectors.toUnmodifiableSet());
        Comparator<Lookup> priority = Comparator.comparingInt((Lookup lookup) -> lookup.normalizedAlias().length())
            .reversed().thenComparingInt(lookup -> lookup.command().descriptor().order())
            .thenComparing(Lookup::normalizedAlias);
        prefixCommands.sort(priority);
        leadingCommands.sort(priority);

        return new Snapshot(loadedAtNanos, List.copyOf(commands), Map.copyOf(commandsByCode), Map.copyOf(exactCommands),
            List.copyOf(prefixCommands), List.copyOf(leadingCommands), unbound);
    }

    /**
     * 返回默认定义。
     *
     * @param plugin 插件
     * @return 命令定义
     */
    private CommandDefinitionDTO defaultDefinition(BotPlugin<?> plugin) {
        CommandMetadataDTO metadata = metadata(plugin);
        String code = requireText(metadata.code(), "plugin code");
        String name = requireText(metadata.name(), "plugin name");
        String gameCode = requireText(metadata.gameCode(), "plugin gameCode");
        return new CommandDefinitionDTO(code, name, gameCode, "", null,
            CommandExecutionConfigurationDTO.disabledDefaults());
    }

    /**
     * 注册插件。
     *
     * @param plugins 插件
     * @param plugin 插件
     */
    private void registerPlugin(Map<String, BotPlugin<?>> plugins, BotPlugin<?> plugin) {
        CommandMetadataDTO metadata = metadata(plugin);
        String code = requireText(metadata.code(), "plugin code");
        BotPlugin<?> previous = plugins.put(normalize(code), plugin);
        if (ObjUtil.isNotNull(previous)) {
            throw new IllegalStateException("Duplicate bot command code [%s]: %s / %s".formatted(code,
                previous.getClass().getName(), plugin.getClass().getName()));
        }
    }

    /**
     * 注册查询。
     *
     * @param lookups {@code lookups}
     * @param lookup 查询
     */
    private static void registerLookup(Map<String, Lookup> lookups, Lookup lookup) {
        Lookup previous = lookups.put(lookup.normalizedAlias(), lookup);
        if (ObjUtil.isNotNull(previous) && previous.command() != lookup.command()) {
            throw new IllegalStateException("Duplicate bot command lookup name [%s]: %s / %s".formatted(lookup.alias(),
                previous.command().plugin().getClass().getName(), lookup.command().plugin().getClass().getName()));
        }
    }

    /**
     * 将当前数据转换为匹配结果。
     *
     * @param botMessageContext 机器人消息上下文
     * @param lookup 查询
     * @param arguments 参数
     * @return 命令匹配结果
     */
    private static CommandMatch toMatch(BotMessageContext botMessageContext, Lookup lookup, String arguments) {
        RuntimeCommand command = lookup.command();
        return new CommandMatch(command,
            new CommandInvocation(botMessageContext, command.descriptor().code(), lookup.alias(), arguments));
    }

    /**
     * 返回前缀参数。
     *
     * @param message 消息
     * @param alias 别名
     * @param boundaryPolicy 边界策略
     * @return 前缀参数文本
     */
    private static String prefixArguments(String message, String alias, CommandBoundaryPolicy boundaryPolicy) {
        if (!message.startsWith(alias)) {
            return null;
        }
        if (message.length() == alias.length()) {
            return "";
        }
        int next = message.codePointAt(alias.length());
        if (!allowsBoundary(boundaryPolicy, next)) {
            return null;
        }
        return CharSequenceUtil.trim(message.substring(alias.length()));
    }

    /**
     * 判断当前策略是否{@code allows}边界。
     *
     * @param commandBoundaryPolicy 命令边界策略
     * @param next 下一个
     * @return 当前策略是否{@code allows}边界
     */
    private static boolean allowsBoundary(CommandBoundaryPolicy commandBoundaryPolicy, int next) {
        boolean whitespace = Character.isWhitespace(next) || Character.isSpaceChar(next);
        return switch (commandBoundaryPolicy) {
            case NONE -> true;
            case WHITESPACE_REQUIRED -> whitespace;
            case CJK_OR_WHITESPACE -> whitespace || isCjk(next);
        };
    }

    /**
     * 判断{@code Cjk}是否成立。
     *
     * @param codePoint 编码积分
     * @return {@code Cjk}是否成立
     */
    private static boolean isCjk(int codePoint) {
        UnicodeScript script = Character.UnicodeScript.of(codePoint);
        return script == Character.UnicodeScript.HAN || script == Character.UnicodeScript.HIRAGANA
            || script == Character.UnicodeScript.KATAKANA || script == Character.UnicodeScript.HANGUL;
    }

    /**
     * 校验必需的文本。
     *
     * @param value 接受本次校验或规范化的值
     * @param field 字段
     * @return 必需文本文本
     */
    private static String requireText(String value, String field) {
        String normalized = CharSequenceUtil.trim(Objects.requireNonNull(value, field + " must not be null"));
        if (CharSequenceUtil.isEmpty(normalized)) {
            throw new IllegalStateException(field + " must not be blank");
        }
        return normalized;
    }

    /**
     * 返回规范化。
     *
     * @param value 接受本次校验或规范化的值
     * @return 规范化文本
     */
    private static String normalize(String value) {
        return ObjUtil.isNull(value) ? "" : CharSequenceUtil.trim(value).toLowerCase(Locale.ROOT);
    }

    private record Lookup(RuntimeCommand command, String alias, String normalizedAlias,
        CommandBoundaryPolicy boundaryPolicy) {
    }

    private record Snapshot(long loadedAtNanos, List<RuntimeCommand> commands,
        Map<String, RuntimeCommand> commandsByCode, Map<String, Lookup> exactCommands, List<Lookup> prefixCommands,
        List<Lookup> leadingCommands, Set<String> unboundDatabaseCommands) {
        private static final Snapshot EMPTY =
            new Snapshot(0, List.of(), Map.of(), Map.of(), List.of(), List.of(), Set.of());
    }
}
