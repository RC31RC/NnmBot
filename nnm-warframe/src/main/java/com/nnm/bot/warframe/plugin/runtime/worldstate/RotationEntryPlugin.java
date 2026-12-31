package com.nnm.bot.warframe.plugin.runtime.worldstate;

import com.nnm.bot.common.ocr.OcrService;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.core.messaging.service.MessageInputService;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.warframe.runtime.constant.WarframeWorldStateErrorCode;
import com.nnm.bot.warframe.runtime.ocr.WarframeRotationScreenshot;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.RotationEntryDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.RotationProposalDTO;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeRotationEntryService;
import jakarta.annotation.Resource;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 轮换维护命令共用的输入和确认流程。权限由命令管线在解析前、执行前分别检查。 */
abstract class RotationEntryPlugin extends BotPlugin<RotationEntryDTO> {
    private static final Pattern CONFIRM = Pattern.compile("确认\\s+([a-f0-9]{16})");
    /** 仅普通命令可读取接收账号自身的图片和显式引用。 */
    @Resource
    private MessageInputService messageInputService;
    /** 复用紫卡分析和批量查价的有界 OCR 引擎。 */
    @Resource
    private OcrService ocrService;
    /** 预览在本机短暂保存，最终补录由原业务服务验证。 */
    @Resource
    private WarframeRotationEntryService warframeRotationEntryService;

    /** {@inheritDoc} */
    @Override
    public boolean acceptsImageInput() {
        return true;
    }

    /** {@inheritDoc} 附件读取和候选解析都在写事务外完成，截图自身绝不能指定确认操作。 */
    @Override
    public final RotationEntryDTO parse(CommandInvocation invocation) {
        String arguments = invocation.arguments();
        boolean attached = !invocation.attachments().isEmpty() || invocation.reference() != null;
        Matcher confirmation = CONFIRM.matcher(arguments);
        if (confirmation.matches()) {
            BusinessAssert.isTrue(!attached, WarframeWorldStateErrorCode.ROTATION_INPUT_INVALID);
            return new RotationEntryDTO(null, confirmation.group(1), false);
        }
        WarframeRotationScreenshot screenshot = null;
        if (attached) {
            BusinessAssert.isTrue(acceptsImageInput(), WarframeWorldStateErrorCode.ROTATION_INPUT_INVALID);
            byte[] image = messageInputService.readSingleImage(invocation).orElse(null);
            BusinessAssert.isTrue(image != null, WarframeWorldStateErrorCode.ROTATION_INPUT_INVALID);
            screenshot = new WarframeRotationScreenshot(ocrService.recognize(image));
        }
        return new RotationEntryDTO(prepareProposal(arguments, screenshot), null, attached);
    }

    /** 仅按当前命令允许的文字或截图字段准备候选，无法唯一命中时拒绝。 */
    abstract RotationProposalDTO<?> prepareProposal(String arguments, WarframeRotationScreenshot screenshot);

    /** {@inheritDoc} 预览不写轮换数据，只有同一入口的本人第二条命令才能确认。 */
    @Override
    public final CommandResult handle(CommandInvocation invocation, RotationEntryDTO input) {
        if (input.confirmationCode() != null) {
            String confirmed = warframeRotationEntryService.confirm(invocation.context(), invocation.commandCode(),
                input.confirmationCode());
            return CommandResult.text("已人工确认 " + confirmed);
        }
        String key =
            warframeRotationEntryService.stage(invocation.context(), invocation.commandCode(), input.proposal());
        String instruction = invocation.context().isMcpCommand() ? "群内回复「nnm 确认 " + key + "」，Art Bot 回复「确认 " + key + "」"
            : "请在原群回复「" + invocation.matchedAlias() + " 确认 " + key + "」";
        String source = input.screenshot() ? "截图识别，请核对 " : "人工补录 ";
        return CommandResult.text(
            "待确认 " + source + input.proposal().description() + "。对所有群生效，与 GitHub 按缺项合并，不消耗积分。" + instruction + "。");
    }
}
