package com.nnm.bot.warframe.runtime.client.worldstate;

import com.nnm.bot.warframe.runtime.constant.WarframeValenceElement;
import com.nnm.bot.warframe.runtime.constant.WarframeWeaponVendor;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiRotationRawData;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiRotationRawData.Bonus;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiRotationRawData.Floor;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiRotationRawData.Reward;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiSnapshotRawData.Level;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiSnapshotRawData.Report;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static com.nnm.bot.warframe.runtime.client.worldstate.WarframeRotationWikiSource.ACRITHIS;
import static com.nnm.bot.warframe.runtime.client.worldstate.WarframeRotationWikiSource.CODA;
import static com.nnm.bot.warframe.runtime.client.worldstate.WarframeRotationWikiSource.DESCENDIA;
import static com.nnm.bot.warframe.runtime.client.worldstate.WarframeRotationWikiSource.TENET;

/** 只接受目标页面本轮的结构化观测，静态商品身份由业务目录复核。 */
final class WikiRotationParser {
    private static final String WIKI = "https://wiki.warframe.com/w/";
    private static final Map<String, String> PAGES = Map.of(ACRITHIS, "Acrithis/Current_Offerings", DESCENDIA,
        "The_Descendia", TENET, "Ergo_Glast", CODA, "Eleanor");
    private static final DateTimeFormatter OFFER_DATE =
        DateTimeFormatter.ofPattern("MMMM d, uuuu", Locale.ENGLISH).withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter FLOOR_DATE =
        DateTimeFormatter.ofPattern("'Week Of: 'M/d/uuuu").withResolverStyle(ResolverStyle.STRICT);
    private static final int VENDOR_DAYS = 4;

    private WikiRotationParser() {}

    /** 检查来源、观察时间和有效期。缺项或错轮时拒绝整页。 */
    static WikiRotationRawData parse(Report report, Instant now) {
        String kind = report.kind();
        if (!PAGES.containsKey(kind) || !(WIKI + PAGES.get(kind)).equals(report.source()) || report.observedAt() == null
            || report.observedAt().isAfter(now) || report.data() == null || report.expiry() == null
            || !report.expiry().isAfter(now))
            throw new IllegalArgumentException("Invalid report identity or time");
        if (TENET.equals(kind) || CODA.equals(kind))
            return weapons(report, CODA.equals(kind) ? WarframeWeaponVendor.CODA : WarframeWeaponVendor.TENET);
        LocalDate day = LocalDate.parse(report.data().dateLabel(), ACRITHIS.equals(kind) ? OFFER_DATE : FLOOR_DATE);
        Instant label = day.atStartOfDay(ZoneOffset.UTC).toInstant();
        if (label.isAfter(report.observedAt()) || !WikiRotationRawData.nextMonday(label).equals(report.expiry()))
            throw new IllegalArgumentException("Invalid week");
        if (ACRITHIS.equals(kind)) {
            List<Reward> offers = report.data().offers();
            if (offers == null || offers.size() != 5 || offers.stream().anyMatch(item -> !valid(item))
                || offers.stream().map(Reward::name).distinct().count() != offers.size())
                throw new IllegalArgumentException("Invalid offers");
            return new WikiRotationRawData(report.expiry(), Map.of(), List.copyOf(offers), null, List.of());
        }
        Map<Integer, Floor> floors = new HashMap<>();
        for (Level level : report.data().floors()) {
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

    /** 检查有数量的可读物品名。 */
    private static boolean valid(Reward reward) {
        return reward != null && reward.name() != null && !reward.name().isBlank() && reward.count() > 0;
    }

    /** 两位商人的四日起点不同，终幕还要核对批次。 */
    private static WikiRotationRawData weapons(Report report, WarframeWeaponVendor vendor) {
        Instant anchor = vendor.getAnchor();
        long index = Math.floorDiv(ChronoUnit.DAYS.between(anchor, report.observedAt()), VENDOR_DAYS);
        boolean coda = vendor == WarframeWeaponVendor.CODA;
        String batch = coda ? (index % 2 == 0 ? "B" : "A") : null;
        List<Bonus> weapons = report.data().weapons();
        if (!anchor.plus((index + 1) * VENDOR_DAYS, ChronoUnit.DAYS).equals(report.expiry())
            || !Objects.equals(batch, report.data().batch()) || weapons == null || weapons.size() != (coda ? 7 : 5))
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
