package com.nnm.bot.warframe.plugin.runtime.market;

import com.nnm.bot.core.plugin.annotation.CommandTextHidden;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframePricePointVO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Stream;
import javax.imageio.ImageIO;

/** 给两类价格走势共用的位图，兼容 Playwright 和 PDF 图片引擎。 */
public final class WarframePriceTrendChart {
    private static final int WIDTH = 840;
    private static final int HEIGHT = 270;
    private static final int LEFT = 64;
    private static final int TOP = 26;
    private static final int RIGHT = WIDTH - 34;
    private static final int BOTTOM = HEIGHT - 36;
    private static final Color GRID = new Color(0xe3e7ee);
    private static final Color AXIS = new Color(0x4d5d76);
    private static final Color AVERAGE = new Color(0x8a43e1);
    private static final Color MEDIAN = new Color(0x2d69be);
    private static final ZoneId DISPLAY_ZONE = ZoneId.of("Asia/Shanghai");

    private WarframePriceTrendChart() {}

    /**
     * 绘制真实时间轴，价格未采集的日期或时段留出断点。
     *
     * @param points 有序价格点
     * @param interval 统计桶的时间跨度
     * @return 可作为模板图片的 Data URI；无价格时为空字符串
     */
    public static String dataUri(List<WarframePricePointVO> points, Duration interval) {
        double[] prices = points.stream().flatMap(row -> Stream.of(row.average(), row.median()))
            .filter(Objects::nonNull).mapToDouble(BigDecimal::doubleValue).filter(Double::isFinite).toArray();
        if (prices.length == 0)
            return "";
        double min = Arrays.stream(prices).min().orElseThrow();
        double max = Arrays.stream(prices).max().orElseThrow();
        double padding = Math.max(1, (max - min) * 0.12);
        ChartScale scale = new ChartScale(points.getFirst().time().getEpochSecond(),
            Math.max(interval.toSeconds(),
                Duration.between(points.getFirst().time(), points.getLast().time()).toSeconds()),
            Math.max(0, min - padding), max + padding);
        BufferedImage canvas = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = canvas.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, WIDTH, HEIGHT);
            graphics.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 13));
            for (int index = 0; index <= 4; index++) {
                int y = TOP + (BOTTOM - TOP) * index / 4;
                graphics.setColor(GRID);
                graphics.drawLine(LEFT, y, RIGHT, y);
                graphics.setColor(AXIS);
                graphics.drawString(String.format(Locale.ROOT, "%.1f", scale.max() - scale.span() * index / 4), 8,
                    y + 5);
            }
            DateTimeFormatter label = DateTimeFormatter
                .ofPattern(interval.compareTo(Duration.ofDays(1)) < 0 ? "MM-dd HH:mm" : "MM-dd").withZone(DISPLAY_ZONE);
            int labelCount = Math.min(6, points.size());
            for (int index = 0; index < labelCount; index++) {
                WarframePricePointVO point = points.get(index * (points.size() - 1) / Math.max(1, labelCount - 1));
                int x = scale.x(point);
                graphics.setColor(GRID);
                graphics.drawLine(x, TOP, x, BOTTOM);
                graphics.setColor(AXIS);
                String date = label.format(point.time());
                int width = graphics.getFontMetrics().stringWidth(date);
                graphics.drawString(date, Math.clamp(x - width / 2, 0, WIDTH - width - 3), BOTTOM + 21);
            }
            series(graphics, scale, points, interval, WarframePricePointVO::average, AVERAGE);
            series(graphics, scale, points, interval, WarframePricePointVO::median, MEDIAN);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            ImageIO.write(canvas, "png", bytes);
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(bytes.toByteArray());
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        } finally {
            graphics.dispose();
            canvas.flush();
        }
    }

    private static void series(Graphics2D graphics, ChartScale scale, List<WarframePricePointVO> points,
        Duration interval, Function<WarframePricePointVO, BigDecimal> value, Color color) {
        WarframePricePointVO previous = null;
        graphics.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        graphics.setColor(color);
        for (WarframePricePointVO point : points) {
            BigDecimal amount = value.apply(point);
            if (amount == null) {
                previous = null;
                continue;
            }
            int x = scale.x(point);
            int y = scale.y(amount);
            if (previous != null && Duration.between(previous.time(), point.time()).compareTo(interval) <= 0)
                graphics.drawLine(scale.x(previous), scale.y(value.apply(previous)), x, y);
            graphics.fillOval(x - 3, y - 3, 6, 6);
            previous = point;
        }
        List<WarframePricePointVO> available = points.stream().filter(row -> value.apply(row) != null).toList();
        if (available.isEmpty())
            return;
        BigDecimal minimum = available.stream().map(value).min(BigDecimal::compareTo).orElseThrow();
        BigDecimal maximum = available.stream().map(value).max(BigDecimal::compareTo).orElseThrow();
        boolean paintedMin = false;
        boolean paintedMax = false;
        for (WarframePricePointVO row : available) {
            BigDecimal price = value.apply(row);
            boolean low = !paintedMin && price.compareTo(minimum) == 0;
            boolean high = !paintedMax && price.compareTo(maximum) == 0;
            if (available.size() <= 7 || low || high || row == available.getLast()) {
                String label = price.setScale(1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
                int width = graphics.getFontMetrics().stringWidth(label);
                int x = Math.clamp(scale.x(row) - width / 2, LEFT, WIDTH - width - 4);
                int y = scale.y(price) + (AVERAGE.equals(color) ? -8 : 16);
                graphics.setColor(new Color(255, 255, 255, 220));
                graphics.fillRect(x - 2, y - 12, width + 4, 15);
                graphics.setColor(color);
                graphics.drawString(label, x, y);
            }
            paintedMin |= low;
            paintedMax |= high;
        }
    }

    /** 图片字段不会进入同一命令的文本回复。 */
    public record ChartedVO<T>(T data, @CommandTextHidden String chart) {
    }

    private record ChartScale(long start, long seconds, double min, double max) {
        int x(WarframePricePointVO point) {
            return LEFT + (int)((RIGHT - LEFT) * (point.time().getEpochSecond() - start) / seconds);
        }

        int y(BigDecimal value) {
            return BOTTOM - (int)((BOTTOM - TOP) * (value.doubleValue() - min) / span());
        }

        double span() {
            return max - min;
        }
    }
}
