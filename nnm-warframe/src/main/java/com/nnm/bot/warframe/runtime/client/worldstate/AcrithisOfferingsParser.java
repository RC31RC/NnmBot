package com.nnm.bot.warframe.runtime.client.worldstate;

import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiRotationRawData;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiRotationRawData.Reward;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

/** 只读取言录使专页的观测字段或固定格式报告，物品身份交给周商品池核对。 */
final class AcrithisOfferingsParser {
    static final String PAGE = "Acrithis/Current_Offerings";
    private static final int SIZE = 5;
    private static final Pattern FIELD = Pattern.compile(
        "\\{\\{\\s*#vardefine\\s*:\\s*Acrithis(Observed|Item[0-9]+)\\s*\\|([^{}]{1,160})}}");
    private static final Pattern LINE = Pattern.compile(
        "Currently reported \\(as of ([^)]{1,40})\\)\\s*:\\s*(.{1,800})", Pattern.CASE_INSENSITIVE);
    private static final Pattern COUNT = Pattern.compile("([1-9]\\d{0,2}(?:,\\d{3}){1,2}|[1-9]\\d{0,8})\\s+(?:[x×]\\s*)?(.+)");
    private static final List<DateTimeFormatter> DATES = List.of(DateTimeFormatter.ISO_LOCAL_DATE,
        dateFormat("MMMM d, uuuu"), dateFormat("MMM d, uuuu"), dateFormat("d MMMM uuuu"), dateFormat("M/d/uuuu"));

    private AcrithisOfferingsParser() {}

    /** 英文月份和美式日期都要通过严格的日历校验。 */
    private static DateTimeFormatter dateFormat(String pattern) {
        return DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH).withResolverStyle(ResolverStyle.STRICT);
    }

    /** 只接受本周已发生的观测，不使用页面修改时间推定周次。 */
    static Optional<WikiRotationRawData> read(String body, Instant now) {
        String source = body.replaceAll("(?s)<!--.*?-->", "");
        Map<String, String> fields = new HashMap<>();
        Matcher field = FIELD.matcher(source);
        while (field.find()) {
            if (fields.putIfAbsent(field.group(1), field.group(2).strip()) != null)
                return Optional.empty();
        }
        if (!fields.isEmpty())
            return build(fields, now);
        Document document = Jsoup.parse(source);
        Element content = document.selectFirst(".mw-parser-output");
        if (content == null)
            content = document.body();
        content.select("script,style,pre,code,template,[hidden]").remove();
        String report = null;
        for (Element paragraph : content.select("p,li,td")) {
            if (LINE.matcher(paragraph.text()).matches()) {
                if (report != null)
                    return Optional.empty();
                report = paragraph.text();
            }
        }
        Matcher line = LINE.matcher(report == null ? content.text() : report);
        if (!line.matches())
            return Optional.empty();
        fields.put("Observed", line.group(1));
        String[] names = line.group(2).replaceFirst("[.]$", "").split(",\\s+", -1);
        for (int i = 0; i < names.length; i++)
            fields.put("Item" + (i + 1), names[i]);
        return build(fields, now);
    }

    /** 千位分隔符保留到数量校验完成，缺项、重名或非正数量均不产生报告。 */
    private static Optional<WikiRotationRawData> build(Map<String, String> fields, Instant now) {
        if (fields.size() != SIZE + 1 || !fields.containsKey("Observed"))
            return Optional.empty();
        LocalDate today = LocalDate.ofInstant(now, ZoneOffset.UTC);
        LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        for (DateTimeFormatter format : DATES) {
            LocalDate observed;
            try {
                observed = LocalDate.parse(fields.get("Observed").strip(), format);
            } catch (DateTimeParseException invalid) {
                continue;
            }
            if (observed.isBefore(monday) || observed.isAfter(today))
                return Optional.empty();
            List<Reward> offers = new ArrayList<>();
            for (int i = 1; i <= SIZE; i++) {
                String value = fields.getOrDefault("Item" + i, "").strip();
                Matcher count = COUNT.matcher(value);
                boolean counted = count.matches();
                String name = counted ? count.group(2) : value;
                if (!name.matches("[A-Za-z][A-Za-z0-9 '/&.()-]{0,119}")
                    || offers.stream().anyMatch(item -> item.name().equalsIgnoreCase(name)))
                    return Optional.empty();
                offers.add(new Reward(name, counted ? Integer.parseInt(count.group(1).replace(",", "")) : 1));
            }
            Instant expiry = monday.plusWeeks(1).atStartOfDay(ZoneOffset.UTC).toInstant();
            return Optional.of(new WikiRotationRawData(expiry, Map.of(), List.copyOf(offers), null, List.of()));
        }
        return Optional.empty();
    }
}
