package com.nnm.bot.core.group.cache;

import com.nnm.bot.common.digest.Sha256;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.channel.model.BotChannelKey;
import com.nnm.bot.core.channel.topology.BotTopologySnapshot;
import com.nnm.bot.core.channel.topology.BotTopologySnapshot.Binding;
import com.nnm.bot.core.channel.topology.BotTopologySnapshot.Scope;
import com.nnm.bot.core.channel.topology.BotTopologyStore;
import com.nnm.bot.core.config.CommandRoutingProperties;
import com.nnm.bot.core.group.domain.BotGroupMember;
import com.nnm.bot.core.group.service.BotGroupMemberIdentityResolver;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import java.util.List;
import java.util.regex.Pattern;
import org.cache2k.Cache;
import org.cache2k.Cache2kBuilder;
import org.springframework.stereotype.Component;

/** 同一逻辑群的连接归属同一节点。只短暂保留发往该群的文本摘要，不保存聊天正文或附件。 */
@Component
public class GroupMessageEchoGuard {
    private static final Pattern SPACING = Pattern.compile("\\s+");

    /** 按当前渠道、账号和群作用域定位有效绑定。 */
    @Resource
    private BotTopologyStore botTopologyStore;
    /** 与双渠道回执使用相同的关联窗口及容量上限。 */
    @Resource
    private CommandRoutingProperties commandRoutingProperties;
    /** 仅在摘要命中时核对已绑定成员，避免误拦同文的其他账号。 */
    @Resource
    private BotGroupMemberIdentityResolver botGroupMemberIdentityResolver;
    private Cache<EchoKey, Source> recentSends;

    /** 官方成员与群 OpenID 都只在当前应用范围内有效。 */
    private record EchoKey(long groupId, long officialInstanceId, String groupOpenid, String digest) {
    }

    /** 保存发送账号及当时的绑定身份，解绑重绑后旧记录不再生效。 */
    private record Source(long bindingId, String accountId, String groupNumber) {
    }

    /** 窗口从提交发送时开始，读取不延长。 */
    @PostConstruct
    public void initialize() {
        long window = commandRoutingProperties.correlationWindow().toMillis();
        recentSends = new Cache2kBuilder<EchoKey, Source>() {}
            .entryCapacity(commandRoutingProperties.maxPendingCommands()).strictEviction(true)
            .expiryPolicy((key, value, start, previous) -> Math.addExact(start, window)).sharpExpiry(true).build();
    }

    /** 在真正提交 OneBot 前登记，覆盖官方推送先于发送回执和回执超时的情况。 */
    public void recordOneBotSend(String accountId, String groupNumber, String text) {
        if (text.isBlank())
            return;
        BotTopologySnapshot snapshot = botTopologyStore.snapshot();
        Binding source = binding(snapshot, BotPlatform.ONEBOT, accountId, groupNumber);
        if (source == null)
            return;
        for (Binding target : snapshot.bindings().getOrDefault(source.groupId(), List.of())) {
            if (target.enabled() && BotPlatform.QQ_OFFICIAL.name().equals(target.platform())
                && snapshot.metadata().get(target.botInstanceId()).enabled()) {
                recentSends.put(key(target, text), new Source(source.id(), accountId, groupNumber));
            }
        }
    }

    /** OneBot 上报原始 QQ 号，直接识别本机及同群其他已绑定机器人。 */
    public boolean isOneBotSender(BotMessageContext context) {
        if (!context.isGroupMessage() || context.senderId() == null || context.senderId().isBlank())
            return false;
        if (context.botAccountId().equals(context.senderId()))
            return true;
        BotTopologySnapshot snapshot = botTopologyStore.snapshot();
        Binding sender = binding(snapshot, BotPlatform.ONEBOT, context.senderId(), context.conversationId());
        if (sender == null)
            return false;
        Binding receiver = binding(snapshot, BotPlatform.ONEBOT, context.botAccountId(), context.conversationId());
        return receiver != null && sender.groupId() == receiver.groupId();
    }

    /** 普通 QQ 号经官方渠道回送时可能没有 bot 标志。只对近期同群、同文的事件核验成员身份。 */
    public boolean isOfficialEcho(BotMessageContext context) {
        if (!context.isGroupMessage() || context.message() == null || context.message().isBlank())
            return false;
        BotTopologySnapshot snapshot = botTopologyStore.snapshot();
        Binding receiver = binding(snapshot, BotPlatform.QQ_OFFICIAL, context.botAccountId(), context.conversationId());
        if (receiver == null)
            return false;
        Source sender = recentSends.peek(key(receiver, context.message()));
        if (sender == null)
            return false;
        Binding source = binding(snapshot, BotPlatform.ONEBOT, sender.accountId(), sender.groupNumber());
        if (source == null || source.id() != sender.bindingId() || source.groupId() != receiver.groupId())
            return false;
        return botGroupMemberIdentityResolver.findByContext(receiver.groupId(), context)
            .filter(BotGroupMember::hasQqBinding).map(member -> sender.accountId().equals(member.getQqId()))
            .orElse(true);
    }

    /** 仅使用当前启用的账号和逻辑群，未绑定的激活消息继续交给原流程。 */
    private static Binding binding(BotTopologySnapshot snapshot, BotPlatform platform, String account, String scope) {
        Long instanceId = snapshot.instanceIds().get(new BotChannelKey(platform, account));
        if (instanceId == null || !snapshot.metadata().get(instanceId).enabled())
            return null;
        Binding binding = snapshot.scopes().get(new Scope(instanceId, platform.name(), scope));
        return binding != null && binding.enabled() && snapshot.enabled(binding.groupId()) ? binding : null;
    }

    /** 两端都把原生提及折成空格，不做大小写、标点或近似匹配。 */
    private static EchoKey key(Binding receiver, String text) {
        String digest = Sha256.hex(SPACING.matcher(text.strip()).replaceAll(" "));
        return new EchoKey(receiver.groupId(), receiver.botInstanceId(), receiver.scopeKey(), digest);
    }

    /** 释放当前实例的本地回声缓存。 */
    @PreDestroy
    public void close() {
        recentSends.close();
    }
}
