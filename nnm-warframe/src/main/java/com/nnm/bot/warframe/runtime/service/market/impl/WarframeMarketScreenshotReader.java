package com.nnm.bot.warframe.runtime.service.market.impl;

import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketScreenshotDTO;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.common.ocr.OcrProfile;
import com.nnm.bot.common.ocr.OcrService;
import com.nnm.bot.common.ocr.OcrTextResult;
import com.nnm.bot.common.ocr.OcrTextResult.TextRegion;
import com.nnm.bot.warframe.runtime.service.market.impl.WarframeMarketScreenshotNames.Cell;
import com.nnm.bot.warframe.runtime.service.market.impl.WarframeMarketScreenshotNames.LabelBounds;
import jakarta.annotation.Resource;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import javax.imageio.ImageIO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** 先整图定位物品格，再把不完整的标签集中放大，只补读一次。 */
@Slf4j
@Component
class WarframeMarketScreenshotReader {
    /** 补读图使用独立的小格，留白避免相邻物品的文字被检测器合为一行。 */
    private static final int SHEET_COLUMNS = 3;
    private static final int SHEET_CELL_WIDTH = 246;
    private static final int SHEET_CELL_HEIGHT = 94;
    private static final int SHEET_CELL_PADDING = 9;
    private static final int MAX_RECHECK_CELLS = 12;
    /** 整图没有文字时允许 OCR 的原有增强识别。 */
    private static final OcrProfile FIRST_PASS =
        new OcrProfile(result -> result.lines().isEmpty() ? 0 : 1, 1, 0, true, OcrProfile.NO_REVIEW);
    /** 补读图已经过针对性放大，只运行一遍。 */
    private static final OcrProfile LABEL_PASS = new OcrProfile(result -> 1, 1, 0, false, OcrProfile.NO_REVIEW);

    /** 与其他命令共用受限的 OCR 执行器。 */
    @Resource
    private OcrService ocrService;

    /** @return 按截图位置恢复的物品名称，同名的多个格子各占一项 */
    WarframeMarketScreenshotDTO read(byte[] screenshot, Predicate<String> knownName) {
        OcrTextResult recognition = ocrService.recognize(screenshot, FIRST_PASS);
        boolean rewardSelection = WarframeMarketScreenshotNames.rewardSelection(recognition);
        List<Cell> cells = WarframeMarketScreenshotNames.layout(recognition, knownName, rewardSelection);
        List<String> labels = new ArrayList<>(cells.stream().map(Cell::label).toList());
        List<Integer> unsure = new ArrayList<>();
        for (int index = 0; index < cells.size() && unsure.size() < MAX_RECHECK_CELLS; index++) {
            Cell cell = cells.get(index);
            String label = cell.label();
            if (cell.bounds() != null && !knownName.test(label)
                && (label.isEmpty() || WarframeMarketScreenshotNames.isPartFragment(label)
                    || WarframeMarketScreenshotNames.resemblesPart(label)))
                unsure.add(index);
        }
        if (!unsure.isEmpty())
            refine(screenshot, knownName, cells, labels, unsure);
        // 只提交物品标签。保留格子顺序和重复数量，玩家名等杂字不进入商品纠错与库存合计。
        List<String> names = labels.stream()
            .filter(label -> knownName.test(label) || WarframeMarketScreenshotNames.resemblesPart(label)).toList();
        return new WarframeMarketScreenshotDTO(names, rewardSelection);
    }

    /** 在 OCR 已校验输入像素预算后解码原图。补读失败时保留已读结果。 */
    private void refine(byte[] screenshot, Predicate<String> knownName, List<Cell> cells, List<String> labels,
        List<Integer> unsure) {
        try (ByteArrayInputStream input = new ByteArrayInputStream(screenshot);
            ByteArrayOutputStream encodedSheet = new ByteArrayOutputStream()) {
            BufferedImage source = ImageIO.read(input);
            if (source == null)
                return;
            BufferedImage sheet = labelSheet(source, cells, unsure);
            try {
                ImageIO.write(sheet, "png", encodedSheet);
            } finally {
                sheet.flush();
                source.flush();
            }
            OcrTextResult reread = ocrService.recognize(encodedSheet.toByteArray(), LABEL_PASS);
            applyReread(reread, knownName, labels, unsure);
        } catch (IOException | BusinessException | SystemException failure) {
            log.debug("批量查价局部补读未完成，保留整图识别结果", failure);
        }
    }

    /** 将各格标签放进一张间隔固定的图，补读结果可按位置映射回原有格子。 */
    private static BufferedImage labelSheet(BufferedImage source, List<Cell> cells, List<Integer> unsure) {
        int columns = Math.min(SHEET_COLUMNS, unsure.size());
        int rows = (unsure.size() + columns - 1) / columns;
        BufferedImage sheet =
            new BufferedImage(columns * SHEET_CELL_WIDTH, rows * SHEET_CELL_HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = sheet.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            for (int slot = 0; slot < unsure.size(); slot++) {
                LabelBounds bounds = cells.get(unsure.get(slot)).bounds();
                drawLabel(source, graphics, bounds, slot % columns, slot / columns);
            }
        } finally {
            graphics.dispose();
        }
        return sheet;
    }

    /** 裁切矩形夹在原图范围内，等比放大后在补读格子中居中。 */
    private static void drawLabel(BufferedImage source, Graphics2D graphics, LabelBounds bounds, int column, int row) {
        int left = Math.max(0, bounds.left());
        int top = Math.max(0, bounds.top());
        int right = Math.min(source.getWidth(), bounds.right());
        int bottom = Math.min(source.getHeight(), bounds.bottom());
        int width = right - left;
        int height = bottom - top;
        if (width <= 0 || height <= 0)
            return;
        double scale = Math.min((SHEET_CELL_WIDTH - 2.0 * SHEET_CELL_PADDING) / width,
            (SHEET_CELL_HEIGHT - 2.0 * SHEET_CELL_PADDING) / height);
        int drawWidth = (int)Math.round(width * scale);
        int drawHeight = (int)Math.round(height * scale);
        int x = column * SHEET_CELL_WIDTH + (SHEET_CELL_WIDTH - drawWidth) / 2;
        int y = row * SHEET_CELL_HEIGHT + (SHEET_CELL_HEIGHT - drawHeight) / 2;
        graphics.drawImage(source, x, y, x + drawWidth, y + drawHeight, left, top, right, bottom, null);
    }

    /** 唯一目录命中优先。没有任何原图名称的格子保留能读出的补读文本供后续匹配。 */
    private static void applyReread(OcrTextResult reread, Predicate<String> knownName, List<String> labels,
        List<Integer> unsure) {
        int columns = Math.min(SHEET_COLUMNS, unsure.size());
        List<List<TextRegion>> bySlot = new ArrayList<>(unsure.size());
        unsure.forEach(index -> bySlot.add(new ArrayList<>()));
        for (TextRegion region : reread.regions()) {
            int column = (region.left() + region.right()) / 2 / SHEET_CELL_WIDTH;
            int row = (region.top() + region.bottom()) / 2 / SHEET_CELL_HEIGHT;
            int slot = row * columns + column;
            if (column >= 0 && column < columns && slot >= 0 && slot < unsure.size())
                bySlot.get(slot).add(region);
        }
        for (int slot = 0; slot < unsure.size(); slot++) {
            int index = unsure.get(slot);
            String rereadLabel = WarframeMarketScreenshotNames.join(bySlot.get(slot), 8);
            if (knownName.test(rereadLabel) || (WarframeMarketScreenshotNames.hasName(rereadLabel)
                && !WarframeMarketScreenshotNames.hasName(labels.get(index))))
                labels.set(index, rereadLabel);
        }
    }
}
