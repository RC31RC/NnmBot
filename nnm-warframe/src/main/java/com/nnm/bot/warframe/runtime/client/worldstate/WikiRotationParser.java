package com.nnm.bot.warframe.runtime.client.worldstate;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.util.TokenBuffer;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nnm.bot.warframe.runtime.constant.WarframeValenceElement;
import com.nnm.bot.warframe.runtime.constant.WarframeWeaponVendor;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiRotationRawData;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiRotationRawData.Bonus;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiRotationRawData.Floor;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiRotationRawData.Reward;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiSnapshotRawData.Data;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiSnapshotRawData.Level;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiSnapshotRawData.Observation;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiSnapshotRawData.Report;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiSnapshotRawData.Ware;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiSnapshotRawData.Wares;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiSnapshotRawData.WaresPage;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.nnm.bot.warframe.runtime.client.worldstate.WarframeRotationWikiSource.ACRITHIS;
import static com.nnm.bot.warframe.runtime.client.worldstate.WarframeRotationWikiSource.CODA;
import static com.nnm.bot.warframe.runtime.client.worldstate.WarframeRotationWikiSource.DESCENDIA;
import static com.nnm.bot.warframe.runtime.client.worldstate.WarframeRotationWikiSource.NATAHGASA;
import static com.nnm.bot.warframe.runtime.client.worldstate.WarframeRotationWikiSource.TENET;

/** 只接受目标页面本轮的结构化观测，静态商品身份由业务目录复核。 */
final class WikiRotationParser {
    private static final String WIKI = "https://wiki.warframe.com/w/";
    private static final Map<String, String> PAGES = Map.of(ACRITHIS, "Acrithis/Current_Offerings", DESCENDIA,
        "The_Descendia", TENET, "Ergo_Glast", CODA, "Eleanor", NATAHGASA, "Natahgasa");
    private static final Pattern WARES_DATE =
        Pattern.compile("([A-Za-z]+),? ([0-9]{1,2})(?:st|nd|rd|th)?(?:,? ([0-9]{4}))?");
    private static final Set<String> REGULAR_WARES = Set.of("Vosfor Cache", "Kuva");
    private static final int MAX_QUANTITY = 999_999_999;
    private static final int MAX_NAME_LENGTH = 120;
    private static final DateTimeFormatter OFFER_DATE =
        DateTimeFormatter.ofPattern("MMMM d, uuuu", Locale.ENGLISH).withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter FLOOR_DATE =
        DateTimeFormatter.ofPattern("'Week Of: 'M/d/uuuu").withResolverStyle(ResolverStyle.STRICT);
    private static final int VENDOR_DAYS = 4;

    private WikiRotationParser() {}

    /** 仅绑定已经接入的页面，新增未知分组不阻塞其他轮换。 */
    static boolean supports(String kind) {
        return PAGES.containsKey(kind);
    }

    /** 每次只解码当前页的令牌，按明确的协议类型独立校验，不构建整份 JSON 树。 */
    static <T> T bind(ObjectMapper objectMapper, TokenBuffer fields, Class<T> type) throws IOException {
        try (JsonParser parser = fields.asParser(objectMapper)) {
            return objectMapper.readValue(parser, type);
        }
    }

    /** 检查来源、观察时间和有效期。缺项或错轮时拒绝整页。 */
    static Observation parse(Report report, Instant now, ObjectMapper objectMapper) throws IOException {
        String kind = report.kind();
        if (!PAGES.containsKey(kind) || !(WIKI + PAGES.get(kind)).equals(report.source()) || report.observedAt() == null
            || report.observedAt().isAfter(now) || report.data() == null || report.expiry() == null
            || !report.expiry().isAfter(now))
            throw new IllegalArgumentException("Invalid report identity or time");
        if (NATAHGASA.equals(kind)) {
            WaresPage page = bind(objectMapper, report.data(), WaresPage.class);
            return wares(report, page);
        }
        Data data = bind(objectMapper, report.data(), Data.class);
        if (TENET.equals(kind) || CODA.equals(kind))
            return weapons(report, data, CODA.equals(kind) ? WarframeWeaponVendor.CODA : WarframeWeaponVendor.TENET);
        LocalDate day = LocalDate.parse(data.dateLabel(), ACRITHIS.equals(kind) ? OFFER_DATE : FLOOR_DATE);
        Instant label = day.atStartOfDay(ZoneOffset.UTC).toInstant();
        if (label.isAfter(report.observedAt()) || !WikiRotationRawData.nextMonday(label).equals(report.expiry()))
            throw new IllegalArgumentException("Invalid week");
        if (ACRITHIS.equals(kind)) {
            List<Reward> offers = data.offers();
            if (offers == null || offers.size() != 5 || offers.stream().anyMatch(item -> !valid(item))
                || offers.stream().map(Reward::name).distinct().count() != offers.size())
                throw new IllegalArgumentException("Invalid offers");
            return new WikiRotationRawData(report.expiry(), Map.of(), List.copyOf(offers), null, List.of());
        }
        Map<Integer, Floor> floors = new HashMap<>();
        for (Level level : data.floors()) {
            if (level.floor() < 1 || level.floor() > 21 || floors.containsKey(level.floor())
                || level.normal() == null && level.steelPath() == null
                || level.normal() != null && !valid(level.normal())
                || level.steelPath() != null && !valid(level.steelPath()))
                throw new IllegalArgumentException("Invalid floor");
            floors.put(level.floor(), new Floor(level.normal(), level.steelPath()));
        }
        if (floors.isEmpty())
            throw new IllegalArgumentException("Missing rewards");
        return new WikiRotationRawData(report.expiry(), Map.copyOf(floors), List.of(), null, List.of());
    }

    /** 年份缺失时仅在观测周已过去的日期内匹配，跨年时也不猜测周次。 */
    private static boolean currentLabel(String label, Instant observedAt) {
        Matcher matcher = WARES_DATE.matcher(label);
        if (!matcher.matches())
            return false;
        LocalDate today = observedAt.atZone(ZoneOffset.UTC).toLocalDate();
        for (int offset = 0; offset < today.getDayOfWeek().getValue(); offset++) {
            LocalDate date = today.minusDays(offset);
            if (date.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH).equals(matcher.group(1))
                && date.getDayOfMonth() == Integer.parseInt(matcher.group(2))
                && (matcher.group(3) == null || date.getYear() == Integer.parseInt(matcher.group(3))))
                return true;
        }
        return false;
    }

    /** 常驻商品只用于识别残缺页面。缺材料时拒绝该组，不补全价格。 */
    private static Wares wares(Report report, WaresPage page) {
        List<Ware> offers = page.offers();
        if (!WikiRotationRawData.nextMonday(report.observedAt()).equals(report.expiry())
            || !currentLabel(page.dateLabel(), report.observedAt()) || offers == null || offers.size() < 3
            || offers.size() > 9)
            throw new IllegalArgumentException("Invalid weekly wares");
        Set<String> names = new HashSet<>();
        for (Ware ware : offers) {
            if (!validQuantity(ware.name(), ware.count()) || !names.add(ware.name()) || ware.multiplier() < 1
                || ware.multiplier() > MAX_QUANTITY || ware.costs().isEmpty()
                || ware.costs().stream().anyMatch(cost -> !validQuantity(cost.name(), cost.count()))
                || ware.costs().stream().map(Reward::name).distinct().count() != ware.costs().size())
                throw new IllegalArgumentException("Invalid ware or cost");
        }
        if (!names.containsAll(REGULAR_WARES))
            throw new IllegalArgumentException("Incomplete weekly wares");
        return new Wares(report.expiry(), List.copyOf(offers));
    }

    /** 对齐上游的名称长度和正整数范围。 */
    private static boolean validQuantity(String name, int count) {
        return name != null && !name.isBlank() && name.length() <= MAX_NAME_LENGTH && count > 0
            && count <= MAX_QUANTITY;
    }

    /** 检查有数量的可读物品名。 */
    private static boolean valid(Reward reward) {
        return reward != null && reward.name() != null && !reward.name().isBlank() && reward.count() > 0;
    }

    /** 两位商人的四日起点不同，终幕还要核对批次。 */
    private static WikiRotationRawData weapons(Report report, Data data, WarframeWeaponVendor vendor) {
        Instant anchor = vendor.getAnchor();
        long index = Math.floorDiv(ChronoUnit.DAYS.between(anchor, report.observedAt()), VENDOR_DAYS);
        boolean coda = vendor == WarframeWeaponVendor.CODA;
        String batch = coda ? (index % 2 == 0 ? "B" : "A") : null;
        List<Bonus> weapons = data.weapons();
        if (!anchor.plus((index + 1) * VENDOR_DAYS, ChronoUnit.DAYS).equals(report.expiry())
            || !Objects.equals(batch, data.batch()) || weapons == null || weapons.size() != (coda ? 7 : 5))
            throw new IllegalArgumentException("Invalid vendor rotation");
        Set<String> names = new HashSet<>();
        for (Bonus weapon : weapons) {
            BigDecimal percent = weapon.bonusPercent();
            // 双持终幕的系列标记位于 Dual 后，具体名称仍由当批官方 Vendor 唯一匹配。
            String name = weapon.name();
            if (name == null
                || !(coda ? name.startsWith("Coda ") || name.startsWith("Dual Coda ") : name.startsWith("Tenet "))
                || !names.add(weapon.name()) || WarframeValenceElement.find(weapon.element()) == null || percent == null
                || percent.scale() > 2 || percent.compareTo(BigDecimal.valueOf(25)) < 0
                || percent.compareTo(BigDecimal.valueOf(60)) > 0)
                throw new IllegalArgumentException("Invalid weapon bonus");
        }
        return new WikiRotationRawData(report.expiry(), Map.of(), List.of(), batch, List.copyOf(weapons));
    }
}
