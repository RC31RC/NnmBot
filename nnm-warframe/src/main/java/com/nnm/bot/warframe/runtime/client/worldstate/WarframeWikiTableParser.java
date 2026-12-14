package com.nnm.bot.warframe.runtime.client.worldstate;

import java.time.DateTimeException;
import com.nnm.bot.warframe.runtime.constant.WarframeValenceElement;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiRotationRawData;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiRotationRawData.Bonus;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiRotationRawData.Floor;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiRotationRawData.Reward;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;

/** 仅识别明确标注轮次的固定列。忽略任务叙述、静态商品池和页面更新时间。 */
final class WarframeWikiTableParser {
    private static final Pattern WEEK = Pattern.compile("(?i)Week Of:\\s*(\\d{1,2}/\\d{1,2}/\\d{4})");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("M/d/uuuu", Locale.ROOT)
        .withResolverStyle(ResolverStyle.STRICT);
    private static final Pattern COUNT = Pattern.compile("^(\\d[\\d,]*)\\s*[x×]\\s*(.+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern WEAPON = Pattern.compile("Weapon(?: \\(Batch ([AB])\\))?");
    private static final Pattern BONUS = Pattern.compile("(\\d{1,2}(?:\\.\\d{1,2})?)%");
    private static final int WEEK_DAYS = 7;
    private static final int VENDOR_DAYS = 4;

    private WarframeWikiTableParser() {
    }

    /** 只允许一个当前有效的表。同页重复上报不能任意取一份。 */
    static Optional<WikiRotationRawData> read(String html, String page, Instant now) {
        WikiRotationRawData found = null;
        if (html == null || html.isBlank())
            return Optional.empty();
        if (AcrithisOfferingsParser.PAGE.equals(page))
            return AcrithisOfferingsParser.read(html, now);
        for (Element table : Jsoup.parse(html).select("table")) {
            boolean vendor = page.equals("Ergo_Glast") || page.equals("Eleanor_Nightingale");
            Instant end;
            try {
                end = expiry(table, vendor);
            } catch (DateTimeException invalidDate) {
                continue;
            }
            if (end == null || !end.isAfter(now) || end.minus(vendor ? VENDOR_DAYS : WEEK_DAYS, ChronoUnit.DAYS).isAfter(now))
                continue;
            List<List<String>> rows = table.select("tr").stream().filter(row -> row.closest("table") == table)
                .map(row -> row.children().stream().map(WarframeWikiTableParser::cell).toList()).toList();
            WikiRotationRawData parsed = switch (page) {
                case "Descendia" -> floors(end, rows);
                case "Ergo_Glast", "Eleanor_Nightingale" -> bonuses(end, rows, page.equals("Eleanor_Nightingale"));
                default -> null;
            };
            if (parsed != null) {
                if (found != null)
                    return Optional.empty();
                found = parsed;
            }
        }
        return Optional.ofNullable(found);
    }

    /** 显式截止时间使用带时区的时间戳。周报日期允许以北美周日或 UTC 周一标记同一轮。 */
    private static Instant expiry(Element table, boolean vendor) {
        if (table.hasAttr("data-expiry")) {
            Instant expiry = Instant.parse(table.attr("data-expiry"));
            LocalDate date = expiry.atZone(ZoneOffset.UTC).toLocalDate();
            return expiry.equals(date.atStartOfDay(ZoneOffset.UTC).toInstant())
                && (vendor || date.getDayOfWeek() == DayOfWeek.MONDAY) ? expiry : null;
        }
        if (vendor)
            return null;
        for (Element field : table.select("caption, th, tr:first-child > td")) {
            if (field.closest("table") != table)
                continue;
            Matcher date = WEEK.matcher(cell(field));
            if (date.matches()) {
                LocalDate start = LocalDate.parse(date.group(1), DATE);
                if (start.getDayOfWeek() == DayOfWeek.SUNDAY)
                    start = start.plusDays(1);
                return start.getDayOfWeek() == DayOfWeek.MONDAY
                    ? start.plusDays(WEEK_DAYS).atStartOfDay(ZoneOffset.UTC).toInstant() : null;
            }
        }
        return null;
    }

    /** 统一表格中的不换行空格，保留物品名标点。 */
    private static String cell(Element element) {
        return element.text().replace('\u00a0', ' ').strip();
    }

    /** 按标题定位两列，排除顶层表头、列合并和重复层号。 */
    private static WikiRotationRawData floors(Instant end, List<List<String>> rows) {
        Map<Integer, Floor> floors = new HashMap<>();
        int normal = -1;
        int steel = -1;
        for (List<String> row : rows) {
            if (row.isEmpty())
                continue;
            if (row.getFirst().equals("#")) {
                normal = row.indexOf("Normal Reward");
                steel = row.indexOf("Steel Path Reward");
            } else if (normal > 0 && steel > 0 && row.size() > Math.max(normal, steel)
                && row.getFirst().matches("[1-9][0-9]?")) {
                Floor floor = new Floor(reward(row.get(normal)), reward(row.get(steel)));
                if (floors.putIfAbsent(Integer.parseInt(row.getFirst()), floor) != null)
                    return null;
            }
        }
        return floors.isEmpty() ? null : new WikiRotationRawData(end, Map.copyOf(floors), List.of(), null, List.of());
    }

    /** 带数量的物品按原值匹配，空格和缺报符号不生成奖励。 */
    private static Reward reward(String text) {
        if (text.isBlank() || text.equals("—") || text.equals("?"))
            return null;
        Matcher counted = COUNT.matcher(text);
        return counted.matches() ? new Reward(counted.group(2), Integer.parseInt(counted.group(1).replace(",", "")))
            : new Reward(text, 1);
    }

    /** 元素加成表必须同时匹配武器、元素、百分比和批次。 */
    private static WikiRotationRawData bonuses(Instant end, List<List<String>> rows, boolean coda) {
        List<Bonus> bonuses = new ArrayList<>();
        String batch = null;
        boolean started = false;
        for (List<String> row : rows) {
            if (row.size() != 3)
                continue;
            Matcher header = WEAPON.matcher(row.getFirst());
            if (header.matches() && row.get(1).equals("Element") && row.getLast().equals("Bonus %")) {
                batch = header.group(1);
                started = coda == (batch != null);
            } else if (started) {
                Matcher percent = BONUS.matcher(row.getLast());
                String element = row.get(1).toUpperCase(Locale.ROOT);
                if (!percent.matches() || WarframeValenceElement.find(element) == null)
                    return null;
                bonuses.add(new Bonus(row.getFirst(), element, new BigDecimal(percent.group(1))));
            }
        }
        return bonuses.isEmpty() ? null : new WikiRotationRawData(end, Map.of(), List.of(), batch, List.copyOf(bonuses));
    }
}
