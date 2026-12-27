package com.nnm.bot.core.group.cache;

import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.channel.model.BotChannelInstanceMetadata;
import com.nnm.bot.core.channel.topology.BotTopologyStore;
import com.nnm.bot.core.config.BotCacheProperties;
import com.nnm.bot.core.group.domain.BotGroup;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import java.util.regex.Pattern;
import org.cache2k.Cache;
import org.cache2k.Cache2kBuilder;
import org.springframework.stereotype.Component;

/** 仅在本实例保留群内展示名。名字不参与身份判定，也不保存原消息或群成员实体。 */
@Component
public class GroupMemberNameCache {
    private static final int DISPLAY_NAME_LIMIT = 96;
    private static final Pattern NAME_BREAKS =
        Pattern.compile("[\\p{Cc}\\p{Zl}\\p{Zp}\\u202a-\\u202e\\u2066-\\u2069]+");

    /** 名片容量和最后一次观测后的保留时间。 */
    @Resource
    private BotCacheProperties botCacheProperties;
    /** 只读本地绑定快照，限定官方 OpenID 所属的 AppID。 */
    @Resource
    private BotTopologyStore botTopologyStore;
    private Cache<Key, String> names;

    /** OneBot 的群号和 QQ 号跨机器人通用，官方渠道的两个 OpenID 必须按应用隔离。 */
    private record Key(BotPlatform platform, String appId, String conversationId, String senderId) {
    }

    /** 过期和容量淘汰均按未命中处理，不主动请求名单。 */
    @PostConstruct
    public void initialize() {
        long retentionMillis = botCacheProperties.memberNameRetention().toMillis();
        names = new Cache2kBuilder<Key, String>() {}.entryCapacity(botCacheProperties.memberNameCapacity())
            .strictEviction(true)
            .expiryPolicy((key, value, startTime, previous) -> Math.addExact(startTime, retentionMillis))
            .sharpExpiry(true).build();
    }

    /** 在群来源验证通过后登记发言人，普通聊天也能刷新名片。 */
    public void observe(BotMessageContext context) {
        if (!context.isGroupMessage() || context.senderDisplayName() == null)
            return;
        String appId = context.platform() == BotPlatform.QQ_OFFICIAL ? context.botAccountId() : null;
        remember(new Key(context.platform(), appId, context.conversationId(), context.senderId()),
            context.senderDisplayName());
    }

    /** 已校验的 OneBot 名单与群消息使用同一组键。 */
    public void observeOneBotMember(String groupNumber, String qqId, String displayName) {
        remember(new Key(BotPlatform.ONEBOT, null, groupNumber, qqId), displayName);
    }

    /** 清理控制字符并按码点截断，渠道缺失名称时保留最近一次有效观测。 */
    private void remember(Key key, String reported) {
        if (key.conversationId() == null || key.conversationId().isBlank() || key.senderId() == null
            || key.senderId().isBlank() || reported == null || reported.isBlank())
            return;
        String name = NAME_BREAKS.matcher(reported).replaceAll(" ").strip();
        if (name.isEmpty())
            return;
        if (name.codePointCount(0, name.length()) > DISPLAY_NAME_LIMIT)
            name = name.substring(0, name.offsetByCodePoints(0, DISPLAY_NAME_LIMIT));
        names.put(key, name);
    }

    /** 优先展示 OneBot 群名片，其次查同一成员在当前官方绑定下的名称，未观测到时返回空。 */
    public String findName(BotGroup group, String qqId, String memberOpenid) {
        if (qqId != null && group.getOneBotGroupId() != null) {
            String name = names.peek(new Key(BotPlatform.ONEBOT, null, group.getOneBotGroupId(), qqId));
            if (name != null)
                return name;
        }
        if (memberOpenid == null || group.getQqOfficialGroupOpenid() == null
            || group.getQqOfficialBotInstanceId() == null)
            return null;
        BotChannelInstanceMetadata instance =
            botTopologyStore.snapshot().metadata().get(group.getQqOfficialBotInstanceId());
        if (instance == null || instance.platform() != BotPlatform.QQ_OFFICIAL)
            return null;
        return names.peek(
            new Key(BotPlatform.QQ_OFFICIAL, instance.botAccountId(), group.getQqOfficialGroupOpenid(), memberOpenid));
    }

    /** 实例关闭时释放全部本地名称。 */
    @PreDestroy
    public void close() {
        if (names != null)
            names.close();
    }
}
