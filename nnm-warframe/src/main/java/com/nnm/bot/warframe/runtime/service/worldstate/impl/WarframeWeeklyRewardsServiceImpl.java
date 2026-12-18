package com.nnm.bot.warframe.runtime.service.worldstate.impl;

import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldPriceVO;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.stream.Collectors;
import com.nnm.bot.warframe.runtime.mapper.worldstate.WarframeWorldStateMarkupCleaner;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.runtime.constant.WarframeValenceElement;
import com.nnm.bot.warframe.runtime.mapper.worldstate.WarframeWorldStateDisplayMapper;
import com.nnm.bot.warframe.runtime.mapper.worldstate.WarframeWorldStateProjector;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.WarframeWeaponVendorVO.VendorVO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.WarframeWeaponVendorVO.WeaponVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWeeklyRewardsVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWeeklyRewardsVO.GroupVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWeeklyRewardsVO.RewardVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateCommandVO;
import com.nnm.bot.warframe.runtime.service.vendor.WarframeVendorRotationService;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeDescendiaService;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeReferenceProjectionEnrichmentService;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeWeeklyRewardsService;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeWorldStateService;
import jakarta.annotation.Resource;
import java.time.Clock;
import java.time.Instant;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.AcrithisVO;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;

/** 各来源先校验自己的批次，再按白名单抽取奖项，避免任务和候选混入卡片。 */
@Service
public class WarframeWeeklyRewardsServiceImpl implements WarframeWeeklyRewardsService {
    private static final String NORMAL = "normal";
    private static final String STEEL = "steelPath";

    /** 当前官方快照。 */
    @Resource
    private WarframeWorldStateService warframeWorldStateService;
    /** 回廊和日历复用单项命令的名称与图标解析。 */
    @Resource
    private WarframeReferenceProjectionEnrichmentService warframeReferenceProjectionEnrichmentService;
    /** 钢铁之路和各轮换商人。 */
    @Resource
    private WarframeVendorRotationService warframeVendorRotationService;
    /** 分层确认结果和固定奖励。 */
    @Resource
    private WarframeDescendiaService warframeDescendiaService;
    /** 防止快照刷新滞后时跨轮展示。 */
    @Resource(name = "warframeClock")
    private Clock clock;

    /** 即使世界状态尚未就绪，独立的商人轮换仍可用。 */
    @Override
    public WarframeWeeklyRewardsVO current() {
        List<GroupVO> groups = new ArrayList<>();
        List<GroupVO> calendarDays = List.of();
        WorldStateDTO state = warframeWorldStateService.getCurrentState();
        Instant now = clock.instant();
        AcrithisVO offerings = warframeVendorRotationService.acrithis();
        // 先确定人工优先后的有效条目，再只为这些条目的原始业务键批量补图。
        List<Map<?, ?>> floors = state == null ? List.of() : activeFloors(warframeDescendiaService.project(state), now);
        Map<String, String> icons = missingIcons(offerings, floors);
        if (offerings != null && offerings.expiry().isAfter(now))
            add(groups, offerings.manual() ? "言录使 · 人工确认" : "言录使",
                offerings.selected().stream().map(item -> new RewardVO(item.name(),
                    image(item.imageUrl(), item.key(), icons), quantity(item.count()), null)).toList());
        addDescendia(groups, floors, icons);
        for (VendorVO vendor : warframeVendorRotationService.weapons().vendors()) {
            if (vendor.expiry().isAfter(now))
                add(groups, vendor.label() + " · 四日轮换",
                    vendor.weapons().stream().map(WarframeWeeklyRewardsServiceImpl::weapon).toList());
        }
        if (state != null) {
            calendarDays = calendarRewards(state, now);
            addClanRewards(groups, state);
            WarframeWorldStateCommandVO circuit = warframeReferenceProjectionEnrichmentService.enrichCommand(state,
                WarframeWorldStateProjector.circuit(state, (track, current) -> List.of()),
                WarframeCommandCodes.CIRCUIT);
            List<Map<?, ?>> current = rows(circuit.data().get("items")).stream()
                .filter(row -> Boolean.FALSE.equals(row.get("next")) && active(row, now)).toList();
            add(groups, "回廊 · 战甲", route(current, false));
            add(groups, "钢铁回廊 · 灵化武器", route(current, true));
            add(groups, "钢铁之路",
                enrichedRows(state, warframeVendorRotationService.steelPath(state), WarframeCommandCodes.STEEL_PATH)
                    .stream()
                    .filter(row -> "每周固定".equals(row.get("offeringStatus"))
                        || ("本周轮换".equals(row.get("offeringStatus")) || row.get("offeringStatus") == null)
                            && active(row, now))
                    .map(row -> reward(row, "reward", quantity(row.get("fusionPoints")))).toList());
            addSales(groups, state, now, WarframeWorldStateProjector.flashSales(state),
                WarframeCommandCodes.FLASH_SALES);
            addSales(groups, state, now, WarframeWorldStateProjector.dailyDeals(state),
                WarframeCommandCodes.DAILY_DEALS);
        }
        return new WarframeWeeklyRewardsVO(List.copyOf(groups), calendarDays);
    }

    /** 复用完整日历投影，筛选后只输出奖励。日期是游戏内日期，换季判断使用官方截止时间。 */
    private List<GroupVO> calendarRewards(WorldStateDTO state, Instant now) {
        WarframeWorldStateCommandVO raw = WarframeWorldStateProjector.calendar(state);
        if (rows(raw.data().get("items")).isEmpty())
            return List.of();
        WarframeWorldStateCommandVO calendar =
            warframeReferenceProjectionEnrichmentService.enrichCommand(state, raw, WarframeCommandCodes.CALENDAR_1999);
        List<GroupVO> days = new ArrayList<>();
        for (Map<?, ?> day : rows(calendar.data().get("items"))) {
            if (!active(day, now) || !(day.get("date") instanceof String date) || date.isBlank())
                continue;
            List<RewardVO> choices = new ArrayList<>();
            for (Map<?, ?> option : rows(day.get("rewards"))) {
                String name = Objects.toString(option.get("displayName"), "");
                if (name.isBlank())
                    name = Objects.toString(option.get("item"), "");
                name = WarframeWorldStateMarkupCleaner.clean(name);
                if (name.isBlank())
                    continue;
                if (option.get("fusionPoints") instanceof BigDecimal points)
                    name += " × " + points.stripTrailingZeros().toPlainString();
                choices.add(new RewardVO(name, Objects.toString(option.get("imageUrl"), null), "", null));
            }
            add(days, date.startsWith("1999-") ? date.substring("1999-".length()) : date, choices);
        }
        return List.copyOf(days);
    }

    /** 在分组前只保留本周已确认的奖励或单一固定奖励。 */
    private static List<Map<?, ?>> activeFloors(WarframeWorldStateCommandVO projection, Instant now) {
        return WarframeWorldStateDisplayMapper
            .from(WarframeCommandCodes.DESCENTS, projection.data(), projection.unresolvedReferences(), now)
            .visualItems().stream().filter(week -> active(week, now))
            .flatMap(week -> rows(week.get("challenges")).stream()).toList();
    }

    /** 沿用受管物品、配方产物及现金匣的图标查找规则，不通过中文名猜测。 */
    private Map<String, String> missingIcons(AcrithisVO offerings, List<Map<?, ?>> floors) {
        Map<String, String> icons = new LinkedHashMap<>();
        if (offerings != null)
            offerings.selected().forEach(item -> collectMissing(icons, item.key(), item.imageUrl()));
        for (Map<?, ?> floor : floors)
            for (String difficulty : List.of(NORMAL, STEEL))
                for (Map<?, ?> option : options(floor, difficulty))
                    collectMissing(icons, option.get("itemKey"), option.get("imageUrl"));
        if (icons.isEmpty())
            return Map.of();
        List<Map<String, String>> items = icons.keySet().stream().map(key -> Map.of("itemKey", key)).toList();
        WarframeWorldStateCommandVO projection = warframeReferenceProjectionEnrichmentService
            .enrich(new WarframeWorldStateCommandVO("", Map.of("title", "本期奖励", "items", items)));
        for (Map<?, ?> row : rows(projection.data().get("items")))
            if (row.get("itemKey") instanceof String key && row.get("imageUrl") instanceof String url)
                icons.replace(key, url);
        return icons;
    }

    /** 仅收集缺图且保留了原始路径的物品。 */
    private static void collectMissing(Map<String, String> icons, Object key, Object image) {
        if (key instanceof String path && path.startsWith("/") && Objects.toString(image, "").isBlank())
            icons.put(path, null);
    }

    /** 保留来源已有图标。 */
    private static String image(Object original, Object key, Map<String, String> icons) {
        if (original instanceof String url && !url.isBlank())
            return url;
        return key instanceof String path ? icons.get(path) : null;
    }

    /** 同一层先普通后钢铁，缺失的难度不展示候选池。 */
    private static void addDescendia(List<GroupVO> groups, List<Map<?, ?>> floors, Map<String, String> icons) {
        List<RewardVO> rewards = new ArrayList<>();
        for (Map<?, ?> floor : floors) {
            for (String difficulty : List.of(NORMAL, STEEL)) {
                for (Map<?, ?> option : options(floor, difficulty)) {
                    String count = quantity(option.get("count"));
                    String detail = "第 " + floor.get("index") + " 层 · " + (NORMAL.equals(difficulty) ? "普通" : "钢铁之路")
                        + (count.isEmpty() ? "" : " " + count)
                        + (Boolean.TRUE.equals(option.get("confirmed")) ? " · 人工确认" : "");
                    rewards.add(new RewardVO(Objects.toString(option.get("name"), ""),
                        image(option.get("imageUrl"), option.get("itemKey"), icons), detail, difficulty));
                }
            }
        }
        add(groups, "沉沦之地", rewards);
    }

    /** 从已过滤的命令图片投影读取某个难度的奖项。 */
    private static List<Map<?, ?>> options(Map<?, ?> floor, String difficulty) {
        return floor.get(difficulty + "Reward") instanceof Map<?, ?> group ? rows(group.get("options")) : List.of();
    }

    /** 复用氏族命令选择的当前周，按官方积分门槛展示。 */
    private void addClanRewards(List<GroupVO> groups, WorldStateDTO state) {
        for (Map<?, ?> week : enrichedRows(state, WarframeWorldStateProjector.clanInitiatives(state),
            WarframeCommandCodes.CLAN_INITIATIVE)) {
            List<RewardVO> rewards = new ArrayList<>();
            for (Map<?, ?> item : rows(week.get("rewards"))) {
                String points = item.get("points") == null ? "" : item.get("points") + " 积分";
                rewards.add(reward(item, "item", join(points, quantity(item.get("count")))));
            }
            add(groups, "氏族奖励", rewards);
        }
    }

    /** 复用商城计价结果。每日特惠保留售罄状态，过期商品不再展示。 */
    private void addSales(List<GroupVO> groups, WorldStateDTO state, Instant now, WarframeWorldStateCommandVO raw,
        String code) {
        boolean daily = WarframeCommandCodes.DAILY_DEALS.equals(code);
        List<RewardVO> offers = new ArrayList<>();
        for (Map<?, ?> row : enrichedRows(state, raw, code)) {
            if (!active(row, now))
                continue;
            String price = row.get("prices") instanceof List<?> prices ? prices.stream()
                .map(value -> value instanceof WarframeWorldPriceVO quote ? quote.displayText()
                    : value instanceof Map<?, ?> entry ? Objects.toString(entry.get("displayText"), "") : "")
                .filter(text -> !text.isBlank()).collect(Collectors.joining(" → ")) : "";
            String discount = Objects.toString(row.get("discount"), "");
            String stock = "";
            if (daily && row.get("stock") instanceof Number total && row.get("sold") instanceof Number sold) {
                long left = total.longValue() - sold.longValue();
                stock = left > 0 ? "剩余 " + left : "已售罄";
            }
            offers.add(reward(row, "item", join(price, discount.isBlank() ? "" : "优惠 " + discount, stock)));
        }
        add(groups, daily ? "每日特惠" : "限时促销", offers);
    }

    /** 空分区不进行引用和图片查询。 */
    private List<Map<?, ?>> enrichedRows(WorldStateDTO state, WarframeWorldStateCommandVO raw, String code) {
        if (rows(raw.data().get("items")).isEmpty())
            return List.of();
        return rows(warframeReferenceProjectionEnrichmentService.enrichCommand(state, raw, code).data().get("items"));
    }

    /** 仅在多件时标明数量。 */
    private static String quantity(Object value) {
        return value instanceof Number number && number.doubleValue() > 1
            ? "×" + new BigDecimal(number.toString()).stripTrailingZeros().toPlainString() : "";
    }

    /** 缺少价格或库存字段时不留空分隔符。 */
    private static String join(String... details) {
        return Arrays.stream(details).filter(text -> !text.isBlank()).collect(Collectors.joining(" · "));
    }

    /** 仅保留截止时间仍有效的已生效快照条目。 */
    private static boolean active(Map<?, ?> row, Instant now) {
        if (row.get("activationInstant") instanceof String start && !start.isBlank()
            && Instant.parse(start).isAfter(now))
            return false;
        return row.get("expiryInstant") instanceof String expiry && !expiry.isBlank()
            && Instant.parse(expiry).isAfter(now);
    }

    /** 显式区分战甲与灵化路线。 */
    private static List<RewardVO> route(List<Map<?, ?>> current, boolean incarnon) {
        return current.stream().filter(row -> Boolean.valueOf(incarnon).equals(row.get("incarnon")))
            .map(row -> reward(row, "item", "")).toList();
    }

    /** 缺少实测值时仅展示能确定的商品。 */
    private static RewardVO weapon(WeaponVO weaponVO) {
        WarframeValenceElement element =
            weaponVO.element() == null ? null : WarframeValenceElement.find(weaponVO.element());
        String detail = element == null || weaponVO.bonusPercent() == null ? ""
            : element.getLabel() + " " + weaponVO.bonusPercent().stripTrailingZeros().toPlainString() + "%"
                + ("人工确认".equals(weaponVO.bonusSource()) ? " · 人工确认" : "");
        return new RewardVO(weaponVO.name(), weaponVO.imageUrl(), detail, null);
    }

    /** 提取已解析名称与图标。 */
    private static RewardVO reward(Map<?, ?> row, String key, String detail) {
        return new RewardVO(Objects.toString(row.get(key), ""), Objects.toString(row.get("imageUrl"), null), detail,
            null);
    }

    /** 仅接受列表中的结构化行。 */
    private static List<Map<?, ?>> rows(Object value) {
        List<Map<?, ?>> rows = new ArrayList<>();
        if (value instanceof List<?> values)
            for (Object entry : values)
                if (entry instanceof Map<?, ?> row)
                    rows.add(row);
        return rows;
    }

    /** 省略缺报来源。 */
    private static void add(List<GroupVO> groups, String title, List<RewardVO> rewards) {
        if (!rewards.isEmpty())
            groups.add(new GroupVO(title, List.copyOf(rewards)));
    }
}
