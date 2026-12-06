package com.nnm.bot.warframe.persistent.official.service.items.impl;

import static com.nnm.bot.warframe.persistent.official.constant.OfficialDataConstants.OFFICIAL_SOURCE_CODE;
import com.nnm.bot.warframe.persistent.official.pojo.dto.world.OfficialKeysDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.world.OfficialInboxDTO;
import com.nnm.bot.warframe.constant.WarframeCommandCatalog.Category;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialRecordReadService;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialSelectionService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import java.util.ArrayList;
import java.util.List;
import static com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialValues.*;
import com.nnm.bot.warframe.persistent.official.service.items.WarframeKeyService;
import com.nnm.bot.warframe.persistent.official.pojo.vo.items.WarframeKeyVO;
import com.nnm.bot.warframe.persistent.official.pojo.vo.items.WarframeEmailVO;
import com.nnm.bot.warframe.persistent.official.pojo.vo.items.WarframeMailVO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialValues;
import com.nnm.bot.warframe.persistent.official.pojo.dto.world.OfficialKeysDTO.ChainStagesDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.world.OfficialKeysDTO.ChainStagesMessageToSendWhenTriggeredCountedAttachmentsDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.world.OfficialKeysDTO.RewardsDTO;

@Service
public class WarframeKeyServiceImpl implements WarframeKeyService {
    @Resource
    private WarframeOfficialRecordReadService warframeOfficialRecordReadService;
    @Resource
    private WarframeOfficialSelectionService warframeOfficialSelectionService;

    /**
     * 读取本业务直接使用的已采纳钥匙及邮件定义。
     *
     * @return 当前独立官方记录的摘要及类型化详情组成的列表。
     */
    @Override
    public List<WarframeOfficialRecordReadDTO> selectedRecords() {
        return warframeOfficialSelectionService.records(Category.KEY);
    }

    /**
     * 按关键词分页查询钥匙及任务入口定义。
     *
     * @param keyword 筛选使用的关键词。
     * @param page 从一开始的页码。
     * @return 钥匙及任务入口定义的分页视图。
     */
    @Override
    public WarframeKeyVO keys(String keyword, int page) {
        List<WarframeKeyVO.EntryVO> result = new ArrayList<>();
        for (WarframeOfficialRecordReadDTO root : warframeOfficialSelectionService.find(Category.KEY, keyword)) {
            OfficialKeysDTO officialKeys = (OfficialKeysDTO)root.data();
            List<WarframeKeyVO.StageVO> stages = new ArrayList<>();
            int order = 0;
            for (ChainStagesDTO child : values(officialKeys.getChainStages())) {
                List<WarframeMailVO.AttachmentVO> items = attachments(child.getItemsToGiveWhenTriggered());
                stages.add(new WarframeKeyVO.StageVO(root.bkey(), order++, first(child.getKey()), first(child.getKey()),
                    items, child.getMessageToSendWhenTriggeredSender() == null ? null : mail(child)));
            }
            List<WarframeKeyVO.RewardVO> rewards = new ArrayList<>();
            int rewardOrder = 0;
            for (RewardsDTO child : values(officialKeys.getRewards())) {
                String label = values(child.getItemReferences()).stream()
                    .map(item -> first(item.getNameZh(), item.getNameEn(), item.getName())).findFirst().orElse("");
                rewards.add(new WarframeKeyVO.RewardVO(rewardOrder++, "", first(child.getRewardType()),
                    first(child.getItemType()), label, count(child.getAmount())));
            }
            result.add(new WarframeKeyVO.EntryVO(root.bkey(), name(root), description(officialKeys),
                first(officialKeys.getIcon()), first(officialKeys.getIconUrl()), OFFICIAL_SOURCE_CODE, "ROOT_SELECTED",
                officialKeys.getReplayable(), integer(officialKeys.getMissionMinEnemyLevel()),
                integer(officialKeys.getMissionMaxEnemyLevel()), first(officialKeys.getMissionRewardDroptable()),
                first(officialKeys.getCacheRewardManifest()), stages, rewards));
        }
        return WarframeKeyVO.page(keyword, result, page);
    }

    /**
     * 按关键词分页查询游戏邮件定义。
     *
     * @param keyword 筛选使用的关键词。
     * @param page 从一开始的页码。
     * @return 邮件定义的分页视图。
     */
    @Override
    public WarframeEmailVO emails(String keyword, int page) {
        List<WarframeEmailVO.EntryVO> result = new ArrayList<>();
        for (WarframeOfficialRecordReadDTO root : warframeOfficialRecordReadService
            .records(WarframeOfficialDataDomain.INBOX)) {
            if (!warframeOfficialSelectionService.matches(root, keyword))
                continue;
            result.add(new WarframeEmailVO.EntryVO(root.bkey(), OFFICIAL_SOURCE_CODE, "ROOT_SELECTED",
                ((OfficialInboxDTO)root.data()).getSendOnlyOnce(), mail((OfficialInboxDTO)root.data())));
        }
        return WarframeEmailVO.page(keyword, result, page);
    }

    /**
     * 从固定邮件字段生成展示内容。
     *
     * @param officialInbox 待处理的字段值。
     * @return 单封游戏邮件的展示内容。
     */
    private WarframeMailVO mail(OfficialInboxDTO officialInbox) {
        List<WarframeMailVO.AttachmentVO> attachments = attachments(officialInbox.getMessageAttachments());
        return new WarframeMailVO(
            first(officialInbox.getMessageSender()), first(officialInbox.getMessageSenderZh(),
                officialInbox.getMessageSenderEn(), officialInbox.getMessageSender()),
            first(officialInbox.getMessageTitle()),
            first(officialInbox.getMessageTitleZh(), officialInbox.getMessageTitleEn(),
                officialInbox.getMessageTitle()),
            first(officialInbox.getMessageBody()),
            first(officialInbox.getMessageBodyZh(), officialInbox.getMessageBodyEn(), officialInbox.getMessageBody()),
            first(officialInbox.getMessageIcon()), first(officialInbox.getMessageIconUrl()),
            first(officialInbox.getMessageTransmission()), bool(officialInbox.getMessageHighPriority()), attachments,
            first(officialInbox.getMessageCustomData()), first(officialInbox.getMessageCinematic()));
    }

    /**
     * 从固定邮件字段生成展示内容。
     *
     * @param chainStages 待处理的字段值。
     * @return 单封游戏邮件的展示内容。
     */
    private WarframeMailVO mail(OfficialKeysDTO.ChainStagesDTO chainStages) {
        List<WarframeMailVO.AttachmentVO> attachments =
            attachments(chainStages.getMessageToSendWhenTriggeredAttachments());
        for (ChainStagesMessageToSendWhenTriggeredCountedAttachmentsDTO item : values(
            chainStages.getMessageToSendWhenTriggeredCountedAttachments())) {
            String label = values(item.getItemReferences()).stream()
                .map(row -> first(row.getNameZh(), row.getNameEn(), row.getName())).findFirst()
                .orElse(first(item.getItemType()));
            attachments.add(
                new WarframeMailVO.AttachmentVO(first(item.getItemType()), label, count(item.getItemCount()), true));
        }
        return new WarframeMailVO(first(chainStages.getMessageToSendWhenTriggeredSender()),
            first(chainStages.getMessageToSendWhenTriggeredSenderZh(),
                chainStages.getMessageToSendWhenTriggeredSenderEn(), chainStages.getMessageToSendWhenTriggeredSender()),
            first(chainStages.getMessageToSendWhenTriggeredTitle()),
            first(chainStages.getMessageToSendWhenTriggeredTitleZh(),
                chainStages.getMessageToSendWhenTriggeredTitleEn(), chainStages.getMessageToSendWhenTriggeredTitle()),
            first(chainStages.getMessageToSendWhenTriggeredBody()),
            first(chainStages.getMessageToSendWhenTriggeredBodyZh(), chainStages.getMessageToSendWhenTriggeredBodyEn(),
                chainStages.getMessageToSendWhenTriggeredBody()),
            first(chainStages.getMessageToSendWhenTriggeredIcon()),
            first(chainStages.getMessageToSendWhenTriggeredIconUrl()),
            first(chainStages.getMessageToSendWhenTriggeredTransmission()),
            bool(chainStages.getMessageToSendWhenTriggeredHighPriority()), attachments, "", "");
    }

    /**
     * 官方普通附件是字符串列表；计数附件有独立具体模型。
     *
     * @param values 待处理的值集合。
     * @return 按当前条件筛选或转换后的数据集合。
     */
    private List<WarframeMailVO.AttachmentVO> attachments(List<String> values) {
        List<WarframeMailVO.AttachmentVO> result = new ArrayList<>();
        for (String item : values(values))
            result.add(new WarframeMailVO.AttachmentVO(item, item, null, false));
        return result;
    }
}
