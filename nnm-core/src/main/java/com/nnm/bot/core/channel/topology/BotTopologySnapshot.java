package com.nnm.bot.core.channel.topology;

import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.channel.model.BotChannelInstanceRecord;
import com.nnm.bot.core.channel.model.BotChannelInstanceMetadata;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Set;
import com.nnm.bot.core.channel.model.BotChannelKey;
import com.nnm.bot.core.group.domain.BotGroup;
import com.nnm.bot.core.group.domain.BotGroupBot;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 小型稳定配置的只读索引；不共享 Hibernate 实体，也不把凭据发送到 Redis。 */
public record BotTopologySnapshot(String version, Map<Long, BotChannelInstanceRecord> instances,
    Map<Long, BotChannelInstanceMetadata> metadata, Map<String, String> connectionGroups,
    Map<BotChannelKey, Long> instanceIds, Map<Long, Group> groups, Map<Long, List<Binding>> bindings,
    Map<Scope, Binding> scopes) {
    /**
     * 初始化机器人拓扑快照持有的状态与依赖。
     *
     * @param version 版本
     * @param instances 实例集合
     * @param metadata 元数据
     * @param connectionGroups 连接群组集合
     * @param instanceIds 实例标识集合
     * @param groups 群组集合
     * @param bindings 绑定集合
     * @param scopes 作用域
     */
    public BotTopologySnapshot {
        instances = Map.copyOf(instances);
        metadata = Map.copyOf(metadata);
        connectionGroups = Map.copyOf(connectionGroups);
        instanceIds = Map.copyOf(instanceIds);
        groups = Map.copyOf(groups);
        bindings = bindings.entrySet().stream()
            .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, entry -> List.copyOf(entry.getValue())));
        scopes = Map.copyOf(scopes);
    }

    /**
     * 使用给定数据构造机器人拓扑快照。
     *
     * @param instances 实例集合
     * @param groups 群组集合
     * @param bindings 绑定集合
     * @return 机器人拓扑快照
     */
    public static BotTopologySnapshot of(Map<Long, BotChannelInstanceRecord> instances, List<BotGroup> groups,
        List<BotGroupBot> bindings) {
        Map<BotChannelKey,
            Long> ids = instances.entrySet().stream()
                .collect(Collectors.toMap(
                    entry -> new BotChannelKey(entry.getValue().platform(), entry.getValue().botAccountId()),
                    Map.Entry::getKey));
        List<Binding> values = bindings.stream().map(Binding::of).filter(binding -> binding.scopeKey() != null)
            .sorted(Comparator.comparingInt(Binding::replyPriority).thenComparing(Binding::id)).toList();
        Map<Long, BotChannelInstanceMetadata> metadata = instances.entrySet().stream()
            .collect(Collectors.toMap(Map.Entry::getKey, entry -> BotChannelInstanceMetadata.of(entry.getValue())));
        Set<Long> enabled =
            groups.stream().filter(BotGroup::isEnabled).map(BotGroup::getId).collect(Collectors.toSet());
        return new BotTopologySnapshot(version(instances, groups, bindings), instances, metadata,
            computeConnectionGroups(instances, bindings, enabled), ids,
            groups.stream().map(Group::of).collect(Collectors.toMap(Group::id, Function.identity())),
            values.stream().collect(Collectors.groupingBy(Binding::groupId)),
            values.stream()
                .collect(Collectors.toMap(
                    binding -> new Scope(binding.botInstanceId(), binding.platform(), binding.scopeKey()),
                    Function.identity())));
    }

    /** 连接分组只在配置变化时构建，迁移预检查也复用同一算法。 */
    public static Map<String, String> computeConnectionGroups(Map<Long, BotChannelInstanceRecord> records,
        List<BotGroupBot> bindings, Set<Long> enabledGroups) {
        Map<Long, String> names = new HashMap<>();
        Map<String, String> parents = new HashMap<>();
        records.forEach((id, record) -> {
            if (record.enabled()) {
                parents.put(record.instanceId(), record.instanceId());
                names.put(id, record.instanceId());
            }
        });
        Map<Long, String> firstByGroup = new HashMap<>();
        for (BotGroupBot binding : bindings) {
            String name = names.get(binding.getBotInstanceId());
            if (!binding.isEnabled() || name == null || !enabledGroups.contains(binding.getGroupId()))
                continue;
            String first = firstByGroup.putIfAbsent(binding.getGroupId(), name);
            if (first == null)
                continue;
            String left = root(parents, first);
            String right = root(parents, name);
            if (!left.equals(right))
                parents.put(left.compareTo(right) < 0 ? right : left, left.compareTo(right) < 0 ? left : right);
        }
        Map<String, String> result = new HashMap<>();
        parents.keySet().forEach(name -> result.put(name, root(parents, name)));
        return Map.copyOf(result);
    }

    /**
     * 返回根记录。
     *
     * @param parents {@code parents}
     * @param value 本次操作接收的值
     * @return 根记录文本
     */
    private static String root(Map<String, String> parents, String value) {
        String parent = parents.get(value);
        while (!parent.equals(value)) {
            value = parent;
            parent = parents.get(value);
        }
        return value;
    }

    /**
     * 返回版本。
     *
     * @param instances 实例集合
     * @param groups 群组集合
     * @param bindings 绑定集合
     * @return 版本文本
     */
    private static String version(Map<Long, BotChannelInstanceRecord> instances, List<BotGroup> groups,
        List<BotGroupBot> bindings) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            // 稳定内容摘要让乱序、重复通知保持幂等；通知中不包含原始配置或凭据。
            instances.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
                BotChannelInstanceRecord record = entry.getValue();
                update(digest, entry.getKey(), record.platform(), record.instanceId(), record.botAccountId(),
                    record.enabled(), record.connectionUrl(), record.accessToken(), record.appId(),
                    record.clientSecret(), record.tokenUrl(), record.apiBaseUrl(), record.gatewayUrl(),
                    record.reconnectInterval(), record.intents(), record.gatewayConnectTimeout(),
                    record.reconnectDelay());
            });
            groups.stream().map(Group::of).sorted(Comparator.comparingLong(Group::id))
                .forEach(group -> update(digest, group.id(), group.name(), group.description(), group.enabled(),
                    group.oneBotGroupId(), group.qqOfficialGroupOpenid(), group.qqOfficialBotInstanceId(),
                    group.templateThemeId()));
            bindings.stream().map(Binding::of).sorted(Comparator.comparingLong(Binding::id))
                .forEach(binding -> update(digest, binding.id(), binding.groupId(), binding.botInstanceId(),
                    binding.platform(), binding.scopeKey(), binding.enabled(), binding.replyPriority()));
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("无法计算拓扑版本", exception);
        }
    }

    /**
     * 更新机器人拓扑快照。
     *
     * @param digest 摘要
     * @param values 值集合
     */
    private static void update(MessageDigest digest, Object... values) {
        for (Object value : values) {
            digest.update((byte)(value == null ? 0 : 1));
            if (value == null)
                continue;
            byte[] bytes = value.toString().getBytes(StandardCharsets.UTF_8);
            digest.update(Integer.toString(bytes.length).getBytes(StandardCharsets.UTF_8));
            digest.update((byte)':');
            digest.update(bytes);
        }
    }

    /**
     * 返回符合当前条件的组绑定集合。
     *
     * @param groupId 群组标识
     * @return 匹配到的机器人业务群机器人列表
     */
    public List<BotGroupBot> groupBindings(long groupId) {
        return bindings.getOrDefault(groupId, List.of()).stream().map(Binding::entity).toList();
    }

    /**
     * 检查启用是否满足条件。
     *
     * @param groupId 群组标识
     * @return 检查通过时返回 true
     */
    public boolean enabled(long groupId) {
        Group group = groups.get(groupId);
        return group != null && group.enabled();
    }

    public record Scope(long instanceId, String platform, String scopeKey) {
    }

    public record Group(long id, String name, String description, boolean enabled, String oneBotGroupId,
        String qqOfficialGroupOpenid, Long qqOfficialBotInstanceId, long templateThemeId) {
        /**
         * 使用给定数据构造组。
         *
         * @param value 本次操作接收的值
         * @return 组
         */
        public static Group of(BotGroup value) {
            return new Group(value.getId(), value.getName(), value.getDescription(), value.isEnabled(),
                value.getOneBotGroupId(), value.getQqOfficialGroupOpenid(), value.getQqOfficialBotInstanceId(),
                value.getTemplateThemeId());
        }

        /**
         * 提供关联的数据库实体。
         *
         * @return 关联的数据库实体
         */
        public BotGroup entity() {
            BotGroup value = new BotGroup();
            value.setId(id);
            value.setName(name);
            value.setDescription(description);
            value.setEnabled(enabled);
            value.setTemplateThemeId(templateThemeId);
            value.setOneBotGroupId(oneBotGroupId);
            value.setQqOfficialGroupOpenid(qqOfficialGroupOpenid);
            value.setQqOfficialBotInstanceId(qqOfficialBotInstanceId);
            return value;
        }
    }

    public record Binding(long id, long groupId, long botInstanceId, String platform, String scopeKey, boolean enabled,
        int replyPriority) {
        /**
         * 使用给定数据构造绑定。
         *
         * @param botGroupBot 机器人业务群机器人
         * @return 绑定
         */
        public static Binding of(BotGroupBot botGroupBot) {
            return new Binding(botGroupBot.getId(), botGroupBot.getGroupId(), botGroupBot.getBotInstanceId(),
                botGroupBot.getPlatform(), botGroupBot.getScopeKey(), botGroupBot.isEnabled(),
                botGroupBot.getReplyPriority());
        }

        /**
         * 提供关联的数据库实体。
         *
         * @return 关联的数据库实体
         */
        public BotGroupBot entity() {
            BotGroupBot value = new BotGroupBot();
            value.setId(id);
            BotGroup group = new BotGroup();
            group.setId(groupId);
            switch (BotPlatform.valueOf(platform)) {
                case ONEBOT -> group.setOneBotGroupId(scopeKey);
                case QQ_OFFICIAL -> {
                    group.setQqOfficialGroupOpenid(scopeKey);
                    group.setQqOfficialBotInstanceId(botInstanceId);
                }
            }
            value.setGroup(group);
            value.setBotInstanceId(botInstanceId);
            value.setPlatform(platform);
            value.setEnabled(enabled);
            value.setReplyPriority(replyPriority);
            return value;
        }
    }
}
