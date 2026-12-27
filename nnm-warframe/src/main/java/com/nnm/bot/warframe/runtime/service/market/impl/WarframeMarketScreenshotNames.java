package com.nnm.bot.warframe.runtime.service.market.impl;

import com.nnm.bot.common.ocr.OcrTextResult;
import com.nnm.bot.common.ocr.OcrTextResult.TextRegion;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** 根据 OCR 位置恢复物品格内换行的名称，使用市场目录验证候选排版。 */
final class WarframeMarketScreenshotNames {
    /** 游戏物品格按等宽列排列，估算只覆盖可辨认的常见列数。 */
    private static final int MAX_GRID_COLUMNS = 12;
    /** 尾字可以参与同格拼接，但单独出现时不能作为可查询名称。 */
    private static final Pattern PART_FRAGMENT =
        Pattern.compile("(?i)^(?:prime|rime|p|蓝|图|蓝图|系|统|系统(?:蓝图)?|头|部|头部(?:神经光元)?(?:蓝图)?|"
            + "部神经光元(?:蓝图)?|神经光元(?:蓝图)?|机|体|机体(?:蓝图)?|枪|枪管|枪托|握柄|连接器)$");
    private static final Pattern LETTER = Pattern.compile("\\p{L}");
    private static final Pattern REPEATED_PRIME = Pattern.compile("(?i)prime.*prime");

    /** 奖励界面的状态只用于定位名称行，不能作为商品参与匹配。 */
    private static final Pattern REWARD_STATUS = Pattern.compile("已\\s*(?:拥\\s*有|制\\s*造)|(?:载\\s*入|加\\s*载)\\s*中");
    /** Prime 部件有时会识别错一个字，仍需让已有的商品纠错器核对名称。 */
    private static final Pattern PART_LABEL =
        Pattern.compile("(?i)\\p{L}\\h*prime\\h*\\p{L}|\\p{L}\\h*(?:蓝图|神经光元|枪管|枪机|枪托|握柄|连接器)$");

    /** 仅提供图片名称组装。 */
    private WarframeMarketScreenshotNames() {}

    /**
     * 优先选用能从目录确认更多完整物品名的排列，按从上到下、从左到右返回标签和待补读区域。
     *
     * @param recognition 含文字位置的 OCR 结果
     * @param knownName 可在已采纳的市场目录中确认的名称
     * @param rewardSelection 奖励选择界面只保留一排商品
     * @return 物品格，缺少坐标时只采用目录已确认的名称
     */
    static List<Cell> layout(OcrTextResult recognition, Predicate<String> knownName, boolean rewardSelection) {
        List<TextRegion> regions = recognition.regions().stream().filter(region -> nameText(clean(region.text())))
            .filter(region -> region.right() > region.left() && region.bottom() > region.top())
            .sorted(Comparator.comparingInt(TextRegion::top)).toList();
        if (regions.isEmpty())
            return recognition.lines().stream().map(WarframeMarketScreenshotNames::clean).filter(knownName)
                .map(name -> new Cell(name, null, 0)).toList();

        int[] heights = regions.stream().mapToInt(region -> region.bottom() - region.top()).sorted().toArray();
        int lineHeight = heights[heights.length / 2];
        // 用本图字号区分同格换行与下一排玩家。先选物品行，再算列宽，避免旁边的聊天、头像和水印拉宽网格。
        List<List<TextRegion>> rows = rows(regions, lineHeight + lineHeight / 3);
        rows.removeIf(row -> rowScore(row, knownName) == 0);
        if (rows.isEmpty())
            return List.of();
        if (rewardSelection && rows.size() > 1) {
            // 奖励只出现一排。即使玩家昵称恰好等于商品名，也不能让它单独形成一行奖励。
            rows = List.of(rows.stream().max(Comparator.comparingInt(row -> rowScore(row, knownName))).orElseThrow());
        }
        regions = rows.stream().flatMap(List::stream).toList();
        List<Cell> best = regions.stream().map(region -> clean(region.text()))
            .filter(WarframeMarketScreenshotNames::hasName).map(name -> new Cell(name, null, 0)).toList();
        if (regions.size() == 1)
            return best;
        int left = regions.stream().mapToInt(TextRegion::left).min().orElseThrow();
        int right = regions.stream().mapToInt(TextRegion::right).max().orElseThrow();
        // 同分时保留可补读的网格位置，纯文本方案没有位置信息。
        int bestScore = score(best, knownName) - 1;
        for (int margin : new int[] {lineHeight / 2, lineHeight, 0}) {
            for (int columns = 1; columns <= Math.min(MAX_GRID_COLUMNS, regions.size()); columns++) {
                List<Cell> candidate = grid(rows, columns, left - margin, right + margin, lineHeight);
                int candidateScore = score(candidate, knownName);
                if (candidateScore > bestScore) {
                    best = candidate;
                    bestScore = candidateScore;
                }
            }
        }
        return best;
    }

    /** 未直接命中目录的格子只接收有部件特征的标签，不把整段界面文字送入商品纠错器。 */
    static boolean resemblesPart(String label) {
        return hasName(label) && PART_LABEL.matcher(label).find() && !REPEATED_PRIME.matcher(label).find();
    }

    /** 完整目录名称优先于仍需纠错的部件名。 */
    private static int rowScore(List<TextRegion> row, Predicate<String> knownName) {
        int score = 0;
        for (TextRegion region : row) {
            String label = clean(region.text());
            if (knownName.test(label))
                score += 2;
            else if (PART_LABEL.matcher(label).find())
                score++;
        }
        // 单件物品也可能在名称中间换行，不能要求某一行本身就是目录全名。
        if (score == 0 && row.size() > 1 && knownName.test(join(row, 0)))
            return 2;
        return score;
    }

    /** 按文本顶部间距合并同一物品行的文本带。 */
    private static List<List<TextRegion>> rows(List<TextRegion> regions, int tolerance) {
        List<List<TextRegion>> rows = new ArrayList<>();
        for (TextRegion region : regions) {
            if (rows.isEmpty() || region.top() - rows.getLast().getFirst().top() > tolerance)
                rows.add(new ArrayList<>());
            rows.getLast().add(region);
        }
        return rows;
    }

    /** 将跨行标签放回同一列，并为有相邻物品的空格保留待补读区域。 */
    private static List<Cell> grid(List<List<TextRegion>> rows, int columns, int left, int right, int lineHeight) {
        List<Cell> items = new ArrayList<>();
        double width = (right - left) / (double)columns;
        for (int rowIndex = 0; rowIndex < rows.size(); rowIndex++) {
            List<TextRegion> row = rows.get(rowIndex);
            Map<Integer, List<TextRegion>> cells = new LinkedHashMap<>();
            for (TextRegion region : row) {
                double center = (region.left() + (double)region.right()) / 2;
                int column = Math.min(columns - 1, (int)((center - left) / width));
                cells.computeIfAbsent(column, ignored -> new ArrayList<>()).add(region);
            }
            int minColumn = cells.keySet().stream().mapToInt(Integer::intValue).min().orElseThrow();
            int maxColumn = cells.keySet().stream().mapToInt(Integer::intValue).max().orElseThrow();
            if (rows.size() > 1 && rowIndex < rows.size() - 1 && cells.size() >= columns - 1) {
                minColumn = 0;
                maxColumn = columns - 1;
            }
            int top = row.getFirst().top() - lineHeight / 4;
            int bottom = Math.max(row.stream().mapToInt(TextRegion::bottom).max().orElseThrow(), top + lineHeight * 2)
                + lineHeight / 5;
            for (int column = minColumn; column <= maxColumn; column++) {
                LabelBounds bounds = new LabelBounds((int)Math.round(left + width * column), top,
                    (int)Math.round(left + width * (column + 1)), bottom);
                List<TextRegion> fragments = cells.getOrDefault(column, List.of());
                String label = gridLabel(fragments, bounds, Math.max(1, lineHeight / 3));
                items.add(new Cell(label, bounds, alignment(fragments, bounds)));
            }
        }
        return items;
    }

    /** 按行再按横向位置还原同格文字。 */
    static String join(List<TextRegion> regions, int tolerance) {
        List<TextRegion> sorted = regions.stream().filter(region -> nameText(clean(region.text())))
            .sorted(Comparator.comparingInt(TextRegion::top)).toList();
        return rows(sorted, tolerance).stream()
            .flatMap(line -> line.stream().sorted(Comparator.comparingInt(TextRegion::left)))
            .map(region -> clean(region.text())).collect(Collectors.joining(" "));
    }

    /** 偏在一侧的「蓝图」往往是被漏读的部件后半段，不能直接替代整条部件名。 */
    private static String gridLabel(List<TextRegion> fragments, LabelBounds bounds, int tolerance) {
        if (fragments.size() == 2 && clean(fragments.getLast().text()).equals("蓝图")) {
            TextRegion title = fragments.getFirst();
            TextRegion suffix = fragments.getLast();
            int offset = Math.abs(title.left() + title.right() - suffix.left() - suffix.right());
            if (title.text().strip().toLowerCase(Locale.ROOT).endsWith("prime")
                && offset > (bounds.right() - bounds.left()) / 3)
                return clean(title.text());
        }
        return join(fragments, tolerance);
    }

    /** 标准网格标签位于格子中间。短尾字不足以决定水平位置。 */
    private static int alignment(List<TextRegion> fragments, LabelBounds bounds) {
        int width = bounds.right() - bounds.left();
        int left = fragments.stream().mapToInt(TextRegion::left).min().orElse(0);
        int right = fragments.stream().mapToInt(TextRegion::right).max().orElse(0);
        if (width == 0 || right - left < width / 2)
            return 0;
        int centerOffset = Math.abs(left + right - bounds.left() - bounds.right());
        return 2 - centerOffset * 6 / width;
    }

    /** 优先选择更多目录命中，再按独立尾字、粘连物品和空格数量区分相近的排法。 */
    private static int score(List<Cell> cells, Predicate<String> knownName) {
        int score = 0;
        for (Cell cell : cells) {
            String label = cell.label();
            if (knownName.test(label))
                score += 12 + cell.alignment();
            else if (REPEATED_PRIME.matcher(label).find())
                score -= 4;
            else if (isPartFragment(label))
                score -= 2;
            else if (label.isEmpty())
                score--;
        }
        return score;
    }

    /** 去除识别引擎的字符分隔标记。 */
    private static String clean(String text) {
        return text.replace("\r", "").strip();
    }

    /** 先读取奖励选择标记，再从排版输入中剔除它，避免丢失禁止汇总的依据。 */
    static boolean rewardSelection(OcrTextResult recognition) {
        return recognition.lines().stream().anyMatch(line -> REWARD_STATUS.matcher(line).find())
            || recognition.regions().stream().anyMatch(region -> REWARD_STATUS.matcher(region.text()).find());
    }

    /** 排除纯数量标签、奖励状态和截图里的触发命令。 */
    private static boolean nameText(String text) {
        return !text.equals("查价") && !text.equals("批量查价") && !text.equals("批量查询价格")
            && !REWARD_STATUS.matcher(text).find() && LETTER.matcher(text).find();
    }

    /** @return 是否有物品名称的证据，可以进入目录匹配 */
    static boolean hasName(String label) {
        return nameText(label) && !isPartFragment(label);
    }

    /** @return 是否仅有部件通用名称或末尾字符 */
    static boolean isPartFragment(String label) {
        return PART_FRAGMENT.matcher(label.replaceAll("\\s+", "")).matches();
    }

    /** 单格摘录及原图上的标签区域。 */
    record Cell(String label, LabelBounds bounds, int alignment) {
    }

    /** 用于局部补读的原图坐标。 */
    record LabelBounds(int left, int top, int right, int bottom) {
    }
}
