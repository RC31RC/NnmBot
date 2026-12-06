package com.nnm.bot.core.group.port;

import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.group.domain.BotGroupMember;
import com.nnm.bot.core.group.repository.BotGroupMemberRepository;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** 按渠道解析成员身份行为，业务服务无需按平台分支。 */
@Component
public class BotGroupMemberIdentityAdapters {

    private final Map<BotPlatform, BotGroupMemberIdentityAdapter> adapters;

    /**
     * 初始化机器人业务群成员身份适配器集合持有的状态与依赖。
     *
     * @param adapters 适配器集合
     */
    public BotGroupMemberIdentityAdapters(List<BotGroupMemberIdentityAdapter> adapters) {
        Map<BotPlatform, BotGroupMemberIdentityAdapter> indexed = new EnumMap<>(BotPlatform.class);
        for (BotGroupMemberIdentityAdapter adapter : adapters) {
            if (indexed.put(adapter.platform(), adapter) != null) {
                throw new IllegalArgumentException("Duplicate member identity adapter: " + adapter.platform());
            }
        }
        this.adapters = Map.copyOf(indexed);
    }

    /**
     * 创建采用默认值的机器人业务群成员身份适配器集合。
     *
     * @return 机器人业务群成员身份适配器集合
     */
    public static BotGroupMemberIdentityAdapters defaults() {
        return new BotGroupMemberIdentityAdapters(
            List.of(new OneBotMemberIdentityAdapter(), new QqOfficialMemberIdentityAdapter()));
    }

    /**
     * 查找机器人业务群成员身份适配器集合。
     *
     * @param botGroupMemberRepository 机器人业务群成员仓储
     * @param groupId 群组标识
     * @param platform 平台
     * @param platformUserId 平台用户标识
     * @return 匹配到的结果，找不到时为空
     */
    public Optional<BotGroupMember> find(BotGroupMemberRepository botGroupMemberRepository, long groupId,
        BotPlatform platform, String platformUserId) {
        return adapter(platform).find(botGroupMemberRepository, groupId, platformUserId);
    }

    /**
     * 提供用于识别同一对象的业务身份。
     *
     * @param platform 平台
     * @param member 成员
     * @return 用于识别同一对象的业务身份
     */
    public String identity(BotPlatform platform, BotGroupMember member) {
        return adapter(platform).identity(member);
    }

    /**
     * 处理{@code assign}相关状态。
     *
     * @param platform 平台
     * @param member 成员
     * @param platformUserId 平台用户标识
     */
    public void assign(BotPlatform platform, BotGroupMember member, String platformUserId) {
        adapter(platform).assign(member, platformUserId);
    }

    /**
     * 清除机器人业务群成员身份适配器集合。
     *
     * @param platform 平台
     * @param member 成员
     */
    public void clear(BotPlatform platform, BotGroupMember member) {
        adapter(platform).clear(member);
    }

    /**
     * 判断是否存在身份。
     *
     * @param platform 平台
     * @param member 成员
     * @return 是否存在身份
     */
    public boolean hasIdentity(BotPlatform platform, BotGroupMember member) {
        String identity = identity(platform, member);
        return identity != null && !CharSequenceUtil.isBlank(identity);
    }

    /**
     * 返回适配器。
     *
     * @param platform 平台
     * @return 机器人业务群成员身份适配器
     */
    private BotGroupMemberIdentityAdapter adapter(BotPlatform platform) {
        BotGroupMemberIdentityAdapter adapter = adapters.get(platform);
        if (adapter == null) {
            throw new IllegalArgumentException("No member identity adapter for " + platform);
        }
        return adapter;
    }
}
