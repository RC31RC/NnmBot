package com.nnm.bot.warframe.plugin.runtime.market;

import com.nnm.bot.core.plugin.annotation.CommandTextHidden;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframePricePointVO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;
import javax.imageio.ImageIO;

/** 给两类价格走势共用的位图，兼容 Playwright 和 PDF 图片引擎。 */
public final class WarframePriceTrendChart {
    private static final int WIDTH = 840;
    private static final int HEIGHT = 326;
    private static final int DEVICE_SCALE = 2;
    private static final int LEFT = 64;
    private static final int TOP = 21;
    private static final int RIGHT = WIDTH - 78;
    private static final int BOTTOM = HEIGHT - 36;
    private static final Color GRID = new Color(0xdce1e8);
    private static final Color AXIS = new Color(0x49576b);
    private static final BasicStroke GUIDE =
        new BasicStroke(.8f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 10, new float[] {3, 3}, 0);
    private static final CurveStyle AVERAGE = new CurveStyle(new Color(0xbd3d30),
        new BasicStroke(1.85f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND), true);
    private static final CurveStyle MEDIAN = new CurveStyle(new Color(0x235fb0),
        new BasicStroke(2.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10, new float[] {5, 3.5f}, 0), false);
    private static final double[] TICK_STEPS = {1, 2, 2.5, 5, 10};
    private static final ZoneId DISPLAY_ZONE = ZoneId.of("Asia/Shanghai");

    /** 此类型通过静态成员使用，无需创建实例。 */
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
        Instant start = points.getFirst().time();
        long duration = Duration.between(start, points.getLast().time()).toSeconds();
        PriceTrendChartScale scale =
            new PriceTrendChartScale(start, Math.max(1, Math.max(interval.toSeconds(), duration)), priceAxis(prices));
        boolean hasAverage = points.stream().anyMatch(row -> available(row.average()));
        boolean hasMedian = points.stream().anyMatch(row -> available(row.median()));
        boolean sparse = points.size() <= 7 && !(hasAverage && hasMedian);
        BufferedImage canvas =
            new BufferedImage(WIDTH * DEVICE_SCALE, HEIGHT * DEVICE_SCALE, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = canvas.createGraphics();
        try {
            graphics.scale(DEVICE_SCALE, DEVICE_SCALE);
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, WIDTH, HEIGHT);
            drawGrid(graphics, scale, points, interval);
            List<PriceLabel> labels = new ArrayList<>();
            drawPriceSeries(graphics, scale, points, interval, WarframePricePointVO::average, AVERAGE, sparse, labels);
            CurveStyle medianStyle = hasAverage ? MEDIAN : new CurveStyle(MEDIAN.color(), AVERAGE.stroke(), false);
            drawPriceSeries(graphics, scale, points, interval, WarframePricePointVO::median, medianStyle, sparse,
                labels);
            drawLabels(graphics, labels);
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

    /** 在真实价格范围外留出少量空间，再取易读的十进制刻度。 */
    private static PriceAxis priceAxis(double[] prices) {
        double minimum = Arrays.stream(prices).min().orElseThrow();
        double maximum = Arrays.stream(prices).max().orElseThrow();
        double padding =
            minimum == maximum ? Math.max(1, Math.abs(minimum) * .02) : Math.max(.1, (maximum - minimum) * .08);
        double low = minimum < 0 ? minimum - padding : Math.max(0, minimum - padding);
        double high = maximum + padding;
        double desired = (high - low) / 7;
        int magnitude = (int)Math.floor(Math.log10(desired));
        double ratio = desired / Math.pow(10, magnitude);
        double factor = Arrays.stream(TICK_STEPS).boxed()
            .min(Comparator.comparingDouble(step -> Math.abs(Math.log(step / ratio)))).orElseThrow();
        BigDecimal tick = BigDecimal.valueOf(factor).scaleByPowerOfTen(magnitude);
        BigDecimal first = BigDecimal.valueOf(low).divide(tick, 0, RoundingMode.FLOOR);
        BigDecimal last = BigDecimal.valueOf(high).divide(tick, 0, RoundingMode.CEILING);
        return new PriceAxis(first.multiply(tick), tick, last.subtract(first).intValueExact());
    }

    /** 绘制淡色网格和按时间对齐的刻度，时间标签过近时优先留出最后一项。 */
    private static void drawGrid(Graphics2D graphics, PriceTrendChartScale scale, List<WarframePricePointVO> points,
        Duration interval) {
        graphics.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 15));
        FontMetrics font = graphics.getFontMetrics();
        graphics.setStroke(GUIDE);
        PriceAxis axis = scale.axis();
        for (int index = 0; index <= axis.intervals(); index++) {
            BigDecimal price = axis.first().add(axis.tick().multiply(BigDecimal.valueOf(index)));
            int y = scale.yForPrice(price);
            graphics.setColor(GRID);
            graphics.drawLine(LEFT, y, RIGHT, y);
            graphics.setColor(AXIS);
            String label = price.stripTrailingZeros().toPlainString();
            graphics.drawString(label, LEFT - 9 - font.stringWidth(label), y + 4);
        }
        boolean daily = interval.compareTo(Duration.ofDays(1)) >= 0;
        DateTimeFormatter formatter =
            DateTimeFormatter.ofPattern(daily ? "MM-dd" : "MM-dd HH:mm").withZone(DISPLAY_ZONE);
        int labelCount = Math.min(daily ? 9 : 6, points.size());
        WarframePricePointVO last = points.getLast();
        long duration = Duration.between(points.getFirst().time(), last.time()).toSeconds();
        long bucket = Math.max(1, interval.toSeconds());
        int lastLabelStart = scale.xForTime(last.time()) - font.stringWidth(formatter.format(last.time())) / 2;
        int previousEnd = -12;
        for (int index = 0; index < labelCount; index++) {
            long offset = index == labelCount - 1 ? duration
                : Math.round((double)duration * index / Math.max(1, labelCount - 1) / bucket) * bucket;
            Instant time = scale.start().plusSeconds(offset);
            int x = scale.xForTime(time);
            String label = formatter.format(time);
            int width = font.stringWidth(label);
            int left = Math.clamp(x - width / 2, 2, WIDTH - width - 2);
            if (index < labelCount - 1 && (left < previousEnd + 8 || left + width > lastLabelStart - 8))
                continue;
            graphics.setColor(GRID);
            graphics.drawLine(x, TOP, x, BOTTOM);
            graphics.setColor(AXIS);
            graphics.drawString(label, left, BOTTOM + 20);
            previousEnd = left + width;
        }
    }

    /** 折线按整段绘制以保持虚线节奏，只有孤立采样和标注位置显示数据点。 */
    private static void drawPriceSeries(Graphics2D graphics, PriceTrendChartScale scale,
        List<WarframePricePointVO> points, Duration interval, Function<WarframePricePointVO, BigDecimal> value,
        CurveStyle style, boolean sparse, List<PriceLabel> labels) {
        Path2D.Double path = new Path2D.Double();
        List<PlotPoint> visiblePoints = new ArrayList<>();
        PlotPoint previous = null;
        boolean joinedBefore = false;
        graphics.setColor(style.color());
        for (WarframePricePointVO row : points) {
            BigDecimal price = value.apply(row);
            PlotPoint point = available(price)
                ? new PlotPoint(row.time(), price, scale.xForTime(row.time()), scale.yForPrice(price)) : null;
            boolean joins = previous != null && point != null
                && Duration.between(previous.time(), point.time()).compareTo(interval) <= 0;
            if (previous != null && !joinedBefore && !joins)
                dot(graphics, previous);
            if (point != null) {
                visiblePoints.add(point);
                if (joins)
                    path.lineTo(point.x(), point.y());
                else
                    path.moveTo(point.x(), point.y());
            }
            previous = point;
            joinedBefore = joins;
        }
        if (previous != null && !joinedBefore)
            dot(graphics, previous);
        if (visiblePoints.isEmpty())
            return;
        graphics.setStroke(style.stroke());
        graphics.draw(path);
        collectLabels(visiblePoints, style, sparse, labels);
    }

    /** 普通图只标首末与极值，保留七日单曲线的稀疏日价。 */
    private static void collectLabels(List<PlotPoint> points, CurveStyle style, boolean sparse,
        List<PriceLabel> labels) {
        PlotPoint first = points.getFirst();
        PlotPoint last = points.getLast();
        Comparator<PlotPoint> byPrice = Comparator.comparing(PlotPoint::price);
        PlotPoint low = points.stream().min(byPrice).orElseThrow();
        PlotPoint high = points.stream().max(byPrice).orElseThrow();
        boolean flat = low.price().compareTo(high.price()) == 0;
        Set<PlotPoint> marked = new LinkedHashSet<>(sparse ? points : List.of(last, low, high, first));
        if (flat && !sparse)
            marked = Set.of(last);
        for (PlotPoint point : marked) {
            String amount = point.price().setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
            String suffix = flat || sparse ? "" : point.equals(high) ? " ▲" : point.equals(low) ? " ▼" : "";
            labels.add(new PriceLabel(point, amount + suffix, style, point.equals(last)));
        }
    }

    /** 先放置末端数值，再放置极值与起点；两条曲线的标注共用避让位置。 */
    private static void drawLabels(Graphics2D graphics, List<PriceLabel> labels) {
        graphics.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 15));
        FontMetrics font = graphics.getFontMetrics();
        graphics.setStroke(new BasicStroke(.9f));
        List<Rectangle> occupied = new ArrayList<>();
        labels.sort(Comparator.comparing(PriceLabel::latest).reversed());
        for (PriceLabel label : labels) {
            PlotPoint point = label.point();
            Rectangle box = labelPosition(label, font, occupied);
            graphics.setColor(label.style().color());
            dot(graphics, point);
            if (box == null)
                continue;
            occupied.add(new Rectangle(box.x - 2, box.y - 2, box.width + 4, box.height + 4));
            graphics.drawLine(point.x(), point.y(), Math.clamp(point.x(), box.x, box.x + box.width),
                Math.clamp(point.y(), box.y, box.y + box.height));
            graphics.setColor(Color.WHITE);
            graphics.fillRoundRect(box.x, box.y, box.width, box.height, 6, 6);
            graphics.setColor(label.style().color());
            graphics.drawRoundRect(box.x, box.y, box.width, box.height, 6, 6);
            graphics.drawString(label.text(), box.x + 5, box.y + 2 + font.getAscent());
        }
    }

    /** 在点旁寻找标注空间，末端数值优先放进右侧留白。 */
    private static Rectangle labelPosition(PriceLabel label, FontMetrics font, List<Rectangle> occupied) {
        PlotPoint point = label.point();
        int width = font.stringWidth(label.text()) + 10;
        int height = font.getHeight() + 4;
        int x = Math.clamp(label.latest() ? point.x() + 8 : point.x() - width / 2, LEFT, WIDTH - width - 4);
        int above = point.y() - height - 7;
        int below = point.y() + 7;
        int first = label.style().above() ? above : below;
        int second = label.style().above() ? below : above;
        int centered = point.y() - height / 2;
        int spread = label.style().above() ? -(height + 4) : height + 4;
        int[] positions = label.latest() ? new int[] {centered, centered + spread, centered - spread}
            : new int[] {first, second, above - height - 4, below + height + 4};
        for (int y : positions) {
            Rectangle candidate = new Rectangle(x, Math.clamp(y, 1, BOTTOM + 4 - height), width, height);
            if (occupied.stream().noneMatch(candidate::intersects))
                return candidate;
        }
        return null;
    }

    /** 在真实坐标处画出被标注或没能连线的采样点。 */
    private static void dot(Graphics2D graphics, PlotPoint point) {
        graphics.fillOval(point.x() - 2, point.y() - 2, 5, 5);
    }

    /** 确认报价可用于位图坐标转换。 */
    private static boolean available(BigDecimal price) {
        return price != null && Double.isFinite(price.doubleValue());
    }

    /** 图片字段不会进入同一命令的文本回复。 */
    public record ChartedVO<T>(T data, @CommandTextHidden String chart, @CommandTextHidden String platinumIcon) {
    }

    /** 报价轴的首个刻度、步长与间隔数。 */
    private record PriceAxis(BigDecimal first, BigDecimal tick, int intervals) {
    }

    /** 每条曲线的颜色、线型和优先标注方向。 */
    private record CurveStyle(Color color, BasicStroke stroke, boolean above) {
    }

    /** 已换算到绘图区的原始时间与报价。 */
    private record PlotPoint(Instant time, BigDecimal price, int x, int y) {
    }

    /** 待避让的价格标注，末端标注优先。 */
    private record PriceLabel(PlotPoint point, String text, CurveStyle style, boolean latest) {
    }

    /** 按实际时间和价格的比例映射到绘图区。 */
    private record PriceTrendChartScale(Instant start, long seconds, PriceAxis axis) {
        /** 返回统计时刻的横坐标。 */
        int xForTime(Instant time) {
            return LEFT + (int)((RIGHT - LEFT) * Duration.between(start, time).toSeconds() / seconds);
        }

        /** 返回挂牌或成交价格的纵坐标。 */
        int yForPrice(BigDecimal price) {
            double proportion =
                price.subtract(axis.first()).doubleValue() / (axis.tick().doubleValue() * axis.intervals());
            return BOTTOM - (int)Math.round((BOTTOM - TOP) * proportion);
        }
    }
}
