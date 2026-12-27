package com.nnm.bot.warframe.runtime.pojo.dto.worldstate;

/** 事务外准备好的轮换补录输入。申请携带已核验候选，确认只能携带原确认码。 */
public record RotationEntryDTO(RotationProposalDTO<?> proposal, String confirmationCode, boolean screenshot) {
    /** 申请和确认不可同时发生。 */
    public RotationEntryDTO {
        if ((proposal == null) == (confirmationCode == null) || screenshot && confirmationCode != null)
            throw new IllegalArgumentException("补录输入必须是申请或确认");
    }
}
