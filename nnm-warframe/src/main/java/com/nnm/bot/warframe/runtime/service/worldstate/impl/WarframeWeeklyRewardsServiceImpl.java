package com.nnm.bot.warframe.runtime.service.worldstate.impl;

import java.math.BigDecimal;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;

/** 各来源先校验自己的批次，再按白名单抽取奖项，避免任务和候选混入卡片。 */
@Service
public class WarframeWeeklyRewardsServiceImpl implements WarframeWeeklyRewardsService {
    /** 当前官方快照。 */
    @Resource
    private WarframeWorldStateService worldStateService;
    /** 回廊和日历复用单项命令的名称与图标解析。 */
    @Resource
    private WarframeReferenceProjectionEnrichmentService enrichment;
    /** 钢铁之路和各轮换商人。 */
    @Resource
    private WarframeVendorRotationService vendors;
    /** 分层确认结果和固定奖励。 */
    @Resource
    private WarframeDescendiaService descendia;
    /** 防止快照刷新滞后时跨轮展示。 */
    @Resource(name = "warframeClock")
    private Clock clock;

    /** 即使世界状态尚未就绪，独立的商人轮换仍可用。 */
    @Override
    public WarframeWeeklyRewardsVO current() {
        List<GroupVO> groups = new ArrayList<>();
        List<GroupVO> calendarDays = List.of();
        WorldStateDTO state = worldStateService.getCurrentState();
        Instant now = clock.instant();
        add(groups, "言录使 · 社区上报", vendors.acrithis());
        if (state != null) {
            addDescendia(groups, descendia.project(state), now);
            calendarDays = calendarRewards(state, now);
            WarframeWorldStateCommandVO circuit = enrichment.enrichCommand(state,
                WarframeWorldStateProjector.circuit(state, (track, current) -> List.of()), WarframeCommandCodes.CIRCUIT);
            List<Map<?, ?>> current = rows(circuit.data().get("items")).stream()
                .filter(row -> Boolean.FALSE.equals(row.get("next")) && active(row, now)).toList();
            add(groups, "回廊 · 战甲", route(current, false));
            add(groups, "钢铁回廊 · 灵化武器", route(current, true));
            add(groups, "钢铁之路", rows(vendors.steelPath(state).data().get("items")).stream()
                .filter(row -> "每周固定".equals(row.get("offeringStatus"))
                    || ("本周轮换".equals(row.get("offeringStatus")) || row.get("offeringStatus") == null)
                        && active(row, now))
                .map(row -> reward(row, "reward", "")).toList());
        }
        for (VendorVO vendor : vendors.weapons().vendors()) {
            if (vendor.expiry().isAfter(now))
                add(groups, vendor.label() + " · 四日轮换", vendor.weapons().stream()
                    .map(WarframeWeeklyRewardsServiceImpl::weapon).toList());
        }
        return new WarframeWeeklyRewardsVO(List.copyOf(groups), calendarDays);
    }

    /** 复用完整日历投影，筛选后只输出奖励。日期是游戏内日期，换季判断使用官方截止时间。 */
    private List<GroupVO> calendarRewards(WorldStateDTO state, Instant now) {
        WarframeWorldStateCommandVO raw = WarframeWorldStateProjector.calendar(state);
        if (rows(raw.data().get("items")).isEmpty())
            return List.of();
        WarframeWorldStateCommandVO calendar = enrichment.enrichCommand(state, raw, WarframeCommandCodes.CALENDAR_1999);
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
                choices.add(new RewardVO(name, Objects.toString(option.get("imageUrl"), null), ""));
            }
            add(days, date.startsWith("1999-") ? date.substring("1999-".length()) : date, choices);
        }
        return List.copyOf(days);
    }

    /** 复用沉沦命令对单项固定、人工确认和社区上报的筛选。 */
    private static void addDescendia(List<GroupVO> groups, WarframeWorldStateCommandVO projection, Instant now) {
        for (Map<?, ?> week : WarframeWorldStateDisplayMapper.from(WarframeCommandCodes.DESCENTS,
                projection.data(), projection.unresolvedReferences()).visualItems()) {
            if (!active(week, now))
                continue;
            for (String field : List.of("normalReward", "steelPathReward")) {
                List<RewardVO> rewards = new ArrayList<>();
                for (Map<?, ?> floor : rows(week.get("challenges"))) {
                    if (!(floor.get(field) instanceof Map<?, ?> group))
                        continue;
                    for (Map<?, ?> option : rows(group.get("options"))) {
                        String count = Objects.toString(option.get("count"), "1");
                        String detail = "第 " + floor.get("index") + " 层" + ("1".equals(count) ? "" : " × " + count)
                            + (Boolean.TRUE.equals(option.get("reported")) ? " · 社区上报" : "");
                        rewards.add(reward(option, "name", detail));
                    }
                }
                add(groups, "沉沦之地 · " + ("normalReward".equals(field) ? "普通" : "钢铁之路"), rewards);
            }
        }
    }

    /** 仅保留截止时间仍有效的已生效快照条目。 */
    private static boolean active(Map<?, ?> row, Instant now) {
        return row.get("expiryInstant") instanceof String expiry && !expiry.isBlank() && Instant.parse(expiry).isAfter(now);
    }

    /** 显式区分战甲与灵化路线。 */
    private static List<RewardVO> route(List<Map<?, ?>> current, boolean incarnon) {
        return current.stream().filter(row -> Boolean.valueOf(incarnon).equals(row.get("incarnon")))
            .map(row -> reward(row, "item", "")).toList();
    }

    /** 缺少实测值时仅展示能确定的商品。 */
    private static RewardVO weapon(WeaponVO item) {
        WarframeValenceElement element = item.element() == null ? null : WarframeValenceElement.find(item.element());
        String detail = element == null || item.bonusPercent() == null ? ""
            : element.getLabel() + " " + item.bonusPercent().stripTrailingZeros().toPlainString() + "% · " + item.bonusSource();
        return new RewardVO(item.name(), item.imageUrl(), detail);
    }

    /** 提取已解析名称与图标。 */
    private static RewardVO reward(Map<?, ?> row, String key, String detail) {
        return new RewardVO(Objects.toString(row.get(key), ""), Objects.toString(row.get("imageUrl"), null), detail);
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
