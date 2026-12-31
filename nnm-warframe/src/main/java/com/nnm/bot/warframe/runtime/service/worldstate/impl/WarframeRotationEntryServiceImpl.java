package com.nnm.bot.warframe.runtime.service.worldstate.impl;

import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.group.domain.BotGroupMember;
import com.nnm.bot.core.group.service.BotGroupMemberIdentityResolver;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.warframe.runtime.config.worldstate.WarframeRotationEntryProperties;
import com.nnm.bot.warframe.runtime.constant.WarframeWorldStateErrorCode;
import com.nnm.bot.warframe.runtime.constant.WeeklyShopSource;
import com.nnm.bot.warframe.runtime.pojo.dto.vendor.AcrithisSelectionDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.vendor.WarframeVendorObservationDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.DescendiaBatchDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.DescendiaRewardSelectionDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.RotationProposalDTO;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiSnapshotRawData.Wares;
import com.nnm.bot.warframe.runtime.service.vendor.WarframeVendorRotationService;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeDescendiaService;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeRotationEntryService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import java.util.Optional;
import java.util.UUID;
import org.cache2k.Cache2kBuilder;
import org.cache2k.Cache;
import org.springframework.stereotype.Service;

/** 只暂存本机预览，最终结果由原业务服务在 Redis 按实际轮次原子补缺。 */
@Service
public class WarframeRotationEntryServiceImpl implements WarframeRotationEntryService {
    /** 限制未确认申请的容量和生存时间。 */
    @Resource
    private WarframeRotationEntryProperties warframeRotationEntryProperties;
    /** 确认时重新读取成员，防止解绑或更换绑定后沿用旧申请。 */
    @Resource
    private BotGroupMemberIdentityResolver botGroupMemberIdentityResolver;
    /** 复核本周难度、楼层和奖励候选。 */
    @Resource
    private WarframeDescendiaService warframeDescendiaService;
    /** 复核商人批次、商品与武器加成。 */
    @Resource
    private WarframeVendorRotationService warframeVendorRotationService;
    private Cache<String, Pending> pending;

    /** 不持有连接、消息原文、附件、用户实体或事务上下文。 */
    private record Owner(BotPlatform platform, String account, String conversation, String sender, long groupId,
        long memberId, String qq, boolean delegated) {
    }

    /** 待确认的选择包含有效轮次，确认时不允许替换任何业务参数。 */
    private record Pending(Owner owner, String commandCode, RotationProposalDTO<?> proposal) {
    }

    /** 读取或输错确认码不会延长时限。 */
    @PostConstruct
    void initialize() {
        pending = new Cache2kBuilder<String, Pending>() {}.entryCapacity(warframeRotationEntryProperties.getCapacity())
            .expireAfterWrite(warframeRotationEntryProperties.getConfirmationTtl()).sharpExpiry(true).build();
    }

    /** 服务退出后未完成的预览失效。 */
    @PreDestroy
    void close() {
        pending.close();
    }

    /** {@inheritDoc} */
    @Override
    public String stage(BotMessageContext context, String commandCode, RotationProposalDTO<?> proposal) {
        Pending entry = new Pending(owner(context), commandCode, proposal);
        String key;
        do {
            key = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        } while (!pending.putIfAbsent(key, entry));
        return key;
    }

    /** {@inheritDoc} */
    @Override
    public Optional<String> pendingCommand(String key) {
        return Optional.ofNullable(pending.peek(key)).filter(entry -> entry.owner().delegated())
            .map(Pending::commandCode);
    }

    /** {@inheritDoc} 先核对归属再原子取走，并发确认者只有一个能继续写入。 */
    @Override
    public String confirm(BotMessageContext context, String commandCode, String key) {
        Pending entry = pending.peek(key);
        BusinessAssert.isTrue(entry != null && entry.commandCode().equals(commandCode)
            && entry.owner().equals(owner(context)) && pending.removeIfEquals(key, entry),
            WarframeWorldStateErrorCode.ROTATION_CONFIRMATION_INVALID);
        WeeklyShopSource origin = entry.owner().delegated() ? WeeklyShopSource.AGENT : WeeklyShopSource.GROUP;
        switch (entry.proposal().selection()) {
            case DescendiaBatchDTO batch -> warframeDescendiaService.confirmMissingRewards(batch);
            case Wares wares -> warframeVendorRotationService.confirmMissingNatahgasa(wares, origin);
            case DescendiaRewardSelectionDTO reward -> warframeDescendiaService.confirmMissingReward(reward);
            case AcrithisSelectionDTO offers -> warframeVendorRotationService.confirmMissingAcrithis(offers, origin);
            case WarframeVendorObservationDTO weapon -> warframeVendorRotationService.confirmMissingObservation(weapon);
            default -> throw new IllegalStateException("未登记的轮换补录类型");
        }
        return entry.proposal().description();
    }

    /** 使用命令管线绑定的逻辑群和当前成员，凭群昵称或不完整的 OpenID 不能认领。 */
    private Owner owner(BotMessageContext context) {
        BusinessAssert.isTrue(context.execution() != null && context.execution().groupView() != null,
            WarframeWorldStateErrorCode.ROTATION_MEMBER_REQUIRED);
        long groupId = context.execution().groupView().id();
        BotGroupMember member = botGroupMemberIdentityResolver.findEligibleMember(groupId, context).orElse(null);
        String qq = BotGroupMemberIdentityResolver.verifiedQqId(context, member);
        BusinessAssert.isTrue(qq != null && !qq.isBlank(), WarframeWorldStateErrorCode.ROTATION_MEMBER_REQUIRED);
        return new Owner(context.platform(), context.botAccountId(), context.conversationId(), context.senderId(),
            groupId, member.getId(), qq, context.isMcpCommand());
    }
}
