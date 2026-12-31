package com.nnm.bot.warframe.runtime.service.vendor.impl;

import cn.hutool.core.util.StrUtil;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeCommunityMappingScope;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeCommunityCatalogService;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeItemResolverService;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialReferenceKeys;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameIndexDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.reference.OfficialItemLocalizationDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.world.OfficialVendorDTO.ItemsDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.world.OfficialVendorDTO.RandomItemPricesPerBinDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.world.OfficialVendorDTO.RandomItemPricesPerBinItemReferencesDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.world.OfficialVendorDTO.ItemsItemPricesItemReferencesDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.world.OfficialVendorDTO.ItemsItemReferencesDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.world.OfficialVendorDTO;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialLookupService;
import com.nnm.bot.warframe.runtime.cache.WarframeRotationConfirmationCache;
import com.nnm.bot.warframe.runtime.client.worldstate.WarframeRotationWikiSource;
import com.nnm.bot.warframe.runtime.constant.WarframeValenceElement;
import com.nnm.bot.warframe.runtime.constant.WarframeWeaponVendor;
import com.nnm.bot.warframe.runtime.constant.WarframeWorldStateErrorCode;
import com.nnm.bot.warframe.runtime.constant.WeeklyShopSource;
import com.nnm.bot.warframe.runtime.constant.WikiRefreshStatus;
import com.nnm.bot.warframe.runtime.mapper.WarframeTimeDisplay;
import com.nnm.bot.warframe.runtime.mapper.worldstate.WarframeWorldStateMarkupCleaner;
import com.nnm.bot.warframe.runtime.mapper.worldstate.WarframeWorldStateProjector;
import com.nnm.bot.warframe.runtime.ocr.WarframeRotationScreenshot;
import com.nnm.bot.warframe.runtime.pojo.dto.vendor.AcrithisSelectionDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.vendor.WeeklyShopDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.vendor.WeeklyVendorPriceDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.vendor.WarframeVendorObservationDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.RotationProposalDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.AcrithisVO.OfferVO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.AcrithisVO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.NatahgasaCardVO.CostVO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.NatahgasaCardVO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.WarframeWeaponVendorVO.ElementVO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.WarframeWeaponVendorVO.VendorVO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.WarframeWeaponVendorVO.WeaponVO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.WarframeWeaponVendorVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldPriceVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateCommandVO;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiRotationRawData.Reward;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiRotationRawData;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiSnapshotRawData.Ware;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiSnapshotRawData.Wares;
import com.nnm.bot.warframe.runtime.service.vendor.WarframeVendorRotationService;
import io.github.rdt.lock.DistributedLockManager;
import io.github.rdt.lock.LockKey;
import io.github.rdt.lock.RdtLock;
import jakarta.annotation.Resource;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;

/** 官方商品顺序和分组按采用版本读取，人工加成只保留当前四日窗口。 */
@Service
public class WarframeVendorRotationServiceImpl implements WarframeVendorRotationService {
    /** 同一商人的后台改价、选品和命令补录串行读改写。查询与 GitHub 下载不持锁。 */
    @Resource
    private DistributedLockManager distributedLockManager;

    private static final LockKey ACRITHIS_LOCK = LockKey.named(WarframeVendorRotationService.class, "acrithis");
    private static final LockKey NATAHGASA_LOCK = LockKey.named(WarframeVendorRotationService.class, "natahgasa");
    private static final String WARE_IMAGE_PREFIX = "natahgasa:";
    /** 只在官方本地化记录无图时读取已审核的商品配图，不替换官方名称。 */
    @Resource
    private WarframeCommunityCatalogService warframeCommunityCatalogService;

    private static final String ACRITHIS_VENDOR = "/Lotus/Types/Game/VendorManifests/Duviri/AcrithisVendorManifest";
    private static final BigDecimal WEEK_HOURS = BigDecimal.valueOf(168);
    /** 查询后台采集的社区数据，人工结果优先。 */
    @Resource
    private WarframeRotationWikiSource warframeRotationWikiSource;

    private static final String STEEL_VENDOR = "/Lotus/Types/Game/VendorManifests/Hubs/TeshinHardModeVendorManifest";
    // WFCD 2020-11-16 周的起始商品，只标定 Vendor 序列的起点。
    private static final Instant STEEL_ANCHOR = Instant.parse("2020-11-16T00:00:00Z");
    private static final String STEEL_ANCHOR_ITEM = "/Lotus/StoreItems/Types/Recipes/Components/UmbraFormaBlueprint";
    private static final int STEEL_ROTATION_LENGTH = 8;
    private static final int WEEK_DAYS = 7;
    private static final String CURRENT_STEEL_OFFER = "本周轮换";
    private static final int WEAPON_ROTATION_DAYS = 4;
    private static final String MANUAL_SOURCE = "人工确认";
    private static final BigDecimal MIN_BONUS = BigDecimal.valueOf(25);
    private static final BigDecimal MAX_BONUS = BigDecimal.valueOf(60);

    /** 读取每个商人的已采纳完整清单和物品引用。 */
    @Resource
    private WarframeOfficialLookupService warframeOfficialLookupService;

    /** 四日周期分别按各商人的 UTC 起点计算。 */
    @Resource(name = "warframeClock")
    private Clock clock;

    /** 按轮次读取和写入各实例共用的人工确认。 */
    @Resource
    private WarframeRotationConfirmationCache warframeRotationConfirmationCache;

    /** 只对精确公开名称未命中的输入查受管别名，不使用模糊纠错写入。 */
    @Resource
    private WarframeItemResolverService warframeItemResolverService;

    /** {@inheritDoc} */
    @Override
    public RotationProposalDTO<Wares> prepareNatahgasa(String monday, List<Ware> offers) {
        Instant expiry = WikiRotationRawData.nextMonday(clock.instant());
        BusinessAssert.isTrue(expiry.atZone(ZoneOffset.UTC).toLocalDate().minusWeeks(1).toString().equals(monday),
            WarframeWorldStateErrorCode.NATAHGASA_WEEK_CHANGED);
        Wares wares = canonicalWares(expiry, offers);
        int unmatched = offers.size() - wares.offers().size();
        Wares current = warframeRotationConfirmationCache.natahgasaShop(expiry).selection();
        Wares github = warframeRotationWikiSource.natahgasa().filter(row -> row.expiry().equals(expiry)).orElse(null);
        Wares existing = mergeWares(current, github, false);
        if (existing != null) {
            Map<String, Ware> known = existing.offers().stream()
                .collect(Collectors.toMap(item -> WarframeNameNormalizer.item(item.name()), item -> item));
            List<Ware> additions = wares.offers().stream().filter(item -> {
                Ware old = known.get(WarframeNameNormalizer.item(item.name()));
                return old == null || old.count() == 0 && item.count() > 0
                    || old.costs().isEmpty() && !item.costs().isEmpty();
            }).toList();
            BusinessAssert.isTrue(!additions.isEmpty(), WarframeWorldStateErrorCode.VENDOR_ALREADY_CONFIRMED);
            wares = new Wares(expiry, additions);
            mergeWares(existing, wares, true);
        }
        String summary = wares.offers().stream()
            .map(ware -> ware.name()
                + (ware.count() == 0 ? " 数量待补" : " ×" + ware.count() + " ×" + ware.multiplier() + "份")
                + (ware.costs().isEmpty() ? " 材料待补" : "  " + ware.costs().stream()
                    .map(cost -> cost.name() + " ×" + cost.count()).collect(Collectors.joining(" + "))))
            .collect(Collectors.joining("\n"));
        return new RotationProposalDTO<>(wares, monday + " 娜塔喀萨新增 · " + wares.offers().size() + " 件\n" + summary
            + (unmatched > 0 ? "\n未唯一匹配，已跳过 " + unmatched + " 件" : ""));
    }

    /** 按规范商品名合并。人工只能追加，GitHub 可以为已报名称补上报价，不覆盖人工确认。 */
    private static Wares mergeWares(Wares first, Wares supplement, boolean validating) {
        if (first == null || supplement == null)
            return first == null ? supplement : first;
        Map<String, Ware> merged = new LinkedHashMap<>();
        first.offers().forEach(item -> merged.put(WarframeNameNormalizer.item(item.name()), item));
        for (Ware item : supplement.offers()) {
            String key = WarframeNameNormalizer.item(item.name());
            Ware previous = merged.get(key);
            if (previous == null) {
                if (validating || merged.size() < 9)
                    merged.put(key, item);
                continue;
            }
            boolean compatible =
                previous.count() == 0 || previous.count() == item.count() && previous.multiplier() == item.multiplier();
            boolean improves = compatible && previous.costs().isEmpty()
                && (previous.count() == 0 && item.count() > 0 || !item.costs().isEmpty());
            BusinessAssert.isTrue(!validating || improves, WarframeWorldStateErrorCode.VENDOR_ALREADY_CONFIRMED);
            if (improves)
                merged.put(key, item);
        }
        BusinessAssert.isTrue(merged.size() <= 9, WarframeWorldStateErrorCode.NATAHGASA_INCOMPLETE);
        return new Wares(first.expiry(), List.copyOf(merged.values()));
    }

    /** {@inheritDoc} */
    @Override
    @RdtLock
    public void confirmMissingNatahgasa(Wares wares, WeeklyShopSource origin) {
        distributedLockManager.lock(NATAHGASA_LOCK);
        BusinessAssert.isTrue(WikiRotationRawData.nextMonday(clock.instant()).equals(wares.expiry()),
            WarframeWorldStateErrorCode.NATAHGASA_WEEK_CHANGED);
        BusinessAssert.isTrue(wares.equals(canonicalWares(wares.expiry(), wares.offers())),
            WarframeWorldStateErrorCode.NATAHGASA_INCOMPLETE);
        WeeklyShopDTO<Wares> shop = warframeRotationConfirmationCache.natahgasaShop(wares.expiry());
        Wares previous = shop.selection();
        Wares github =
            warframeRotationWikiSource.natahgasa().filter(row -> row.expiry().equals(wares.expiry())).orElse(null);
        mergeWares(mergeWares(previous, github, false), wares, true);
        Wares merged = mergeWares(previous, wares, true);
        warframeRotationConfirmationCache.saveNatahgasa(wares.expiry(), shop.withSelection(merged, origin));
    }

    /** 数量与份数均为零只表示尚未提供，两者和报价都不能从商品名推断。 */
    private Wares canonicalWares(Instant expiry, List<Ware> offers) {
        BusinessAssert.isTrue(!offers.isEmpty() && offers.size() <= 9,
            WarframeWorldStateErrorCode.NATAHGASA_INCOMPLETE);
        WarframeOfficialNameIndexDTO index =
            warframeOfficialLookupService.nameIndex(WarframeOfficialDataDomain.ITEM_LOCALIZATION);
        List<Ware> normalized = new ArrayList<>();
        Set<String> products = new HashSet<>();
        for (Ware offer : offers) {
            String product = wareName(index, offer.name());
            // 未收录的俗称不阻断同批其它商品，确认时要求规范化结果与预览完全一致。
            if (product == null)
                continue;
            BusinessAssert.isTrue(
                products.add(product)
                    && (offer.count() == 0 && offer.multiplier() == 0 && offer.costs().isEmpty() || offer.count() > 0
                        && offer.multiplier() > 0 && (offer.costs().isEmpty() || offer.costs().size() >= 2)),
                WarframeWorldStateErrorCode.NATAHGASA_INCOMPLETE);
            List<Reward> materials = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            for (Reward material : offer.costs()) {
                String name = wareName(index, material.name());
                if (name == null)
                    break;
                BusinessAssert.isTrue(material.count() > 0 && seen.add(name) && !name.equals(product),
                    WarframeWorldStateErrorCode.NATAHGASA_INCOMPLETE);
                materials.add(new Reward(name, material.count()));
            }
            if (materials.size() == offer.costs().size())
                normalized.add(new Ware(product, offer.count(), offer.multiplier(), materials));
        }
        BusinessAssert.isTrue(!normalized.isEmpty(), WarframeWorldStateErrorCode.NATAHGASA_INCOMPLETE);
        return new Wares(expiry, List.copyOf(normalized));
    }

    /** 只认公开名称，忽略游戏图标标记。同名礼包仅记录一致的英文名，不选择具体内部物品。 */
    private String wareName(WarframeOfficialNameIndexDTO index, String name) {
        List<String> matches = wareNames(index, List.of(WarframeNameNormalizer.item(name)));
        if (matches.isEmpty())
            matches = wareNames(index, warframeItemResolverService.resolveName(name).keys());
        return matches.size() == 1 ? matches.getFirst() : null;
    }

    /** 索引同时包含内部路径，必须再按清理过的公开英文或中文全名复核。 */
    private static List<String> wareNames(WarframeOfficialNameIndexDTO index, List<String> keys) {
        return keys.stream().filter(key -> !key.isBlank()).flatMap(key -> index.names().getOrDefault(key, List.of())
            .stream().map(index.items()::get)
            .filter(row -> Stream.of(row.officialName(), row.localizedName())
                .map(WarframeWorldStateMarkupCleaner::clean).map(WarframeNameNormalizer::item).anyMatch(key::equals)))
            .map(row -> WarframeWorldStateMarkupCleaner.clean(row.officialName())).filter(StrUtil::isNotBlank)
            .distinct().limit(2).toList();
    }

    /** 合并商品和材料后一次批量补图。人工确认只在当前周内优先，Wiki 仍独立刷新。 */
    @Override
    public NatahgasaCardVO natahgasa() {
        Instant expiry = WikiRotationRawData.nextMonday(clock.instant());
        return natahgasaView(expiry, warframeRotationConfirmationCache.natahgasaShop(expiry));
    }

    /** 保留未编辑的来源材料、数量和份数。 */
    private NatahgasaCardVO natahgasaView(Instant expiry, WeeklyShopDTO<Wares> shop) {
        Wares manual = shop.selection();
        Wares github = warframeRotationWikiSource.natahgasa().filter(row -> row.expiry().equals(expiry)).orElse(null);
        Wares wares = mergeWares(manual, github, false);
        if (wares == null)
            return new NatahgasaCardVO(expiry, WarframeTimeDisplay.formatMinute(expiry), "本周商品待确认", List.of());
        Set<String> names = new HashSet<>();
        for (Ware ware : wares.offers()) {
            names.add(ware.name());
            ware.costs().forEach(cost -> names.add(cost.name()));
        }
        Map<String, WareLabel> labels = wareLabels(names);
        List<NatahgasaCardVO.OfferVO> offers = new ArrayList<>();
        for (Ware ware : wares.offers()) {
            WareLabel item = labels.get(ware.name());
            List<CostVO> costs = ware.costs().stream().map(cost -> {
                WareLabel material = labels.get(cost.name());
                Integer amount = shop.quantity(ware.name(), cost.name());
                return new CostVO(cost.name(), material.name(), material.iconUrl(),
                    amount == null ? cost.count() : amount, amount != null);
            }).toList();
            offers.add(new NatahgasaCardVO.OfferVO(ware.name(), item.name(), item.iconUrl(),
                ware.count() == 0 ? null : ware.count(), ware.multiplier() == 0 ? null : ware.multiplier(), costs));
        }
        return new NatahgasaCardVO(expiry, WarframeTimeDisplay.formatMinute(expiry), shop.source().label(),
            List.copyOf(offers));
    }

    /** 只有英文全名唯一命中时才绑定图标。同名不同礼包仅使用一致的译名，不指定具体业务键。 */
    private Map<String, WareLabel> wareLabels(Set<String> names) {
        WarframeOfficialDataDomain domain = WarframeOfficialDataDomain.ITEM_LOCALIZATION;
        WarframeOfficialNameIndexDTO index = warframeOfficialLookupService.nameIndex(domain);
        Map<String, WareLabel> labels = new LinkedHashMap<>();
        Map<String, String> keys = new LinkedHashMap<>();
        for (String name : names) {
            List<WarframeOfficialNameDTO> matches =
                index.matches(domain, name).stream().map(index.items()::get).filter(Objects::nonNull)
                    .filter(row -> name.equalsIgnoreCase(WarframeWorldStateMarkupCleaner.clean(row.officialName())))
                    .toList();
            List<String> translations = matches.stream()
                .map(row -> WarframeWorldStateMarkupCleaner.clean(row.localizedName())).distinct().toList();
            String label = translations.size() == 1 && StrUtil.isNotBlank(translations.getFirst())
                ? translations.getFirst() : name;
            labels.put(name, new WareLabel(label, null));
            if (matches.size() == 1)
                keys.put(name, matches.getFirst().bkey().toLowerCase(Locale.ROOT));
        }
        if (!keys.isEmpty()) {
            Map<String, WarframeOfficialRecordReadDTO> records =
                warframeOfficialLookupService.records(domain, keys.values());
            keys.forEach((name, key) -> {
                WarframeOfficialRecordReadDTO record = records.get(key);
                if (record != null && record.data() instanceof OfficialItemLocalizationDTO item)
                    labels.put(name, new WareLabel(labels.get(name).name(), item.getIconUrl()));
            });
        }
        // 同名礼包也可以共用一种配图；只允许显式的商人作用域映射，不用模糊名称猜图。
        if (labels.values().stream().anyMatch(label -> StrUtil.isBlank(label.iconUrl()))) {
            Map<WarframeCommunityMappingScope, Map<String, List<String>>> mappings =
                warframeCommunityCatalogService.mappingTargets();
            labels.replaceAll((name, label) -> StrUtil.isNotBlank(label.iconUrl()) ? label : new WareLabel(label.name(),
                warframeCommunityCatalogService.imageUrl(mappings, WARE_IMAGE_PREFIX + name)));
        }
        return labels;
    }

    /** 当次查询内复用的展示信息，不缓存官方资料实体。 */
    private record WareLabel(String name, String iconUrl) {
    }

    /**
     * 返回钢铁之路。
     *
     * @param state 状态
     * @return Warframe世界状态命令
     */
    @Override
    public WarframeWorldStateCommandVO steelPath(WorldStateDTO state) {
        WarframeWorldStateCommandVO supplied = WarframeWorldStateProjector.steelPath(state);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> suppliedItems = (List<Map<String, Object>>)supplied.data().get("items");
        List<ItemsDTO> weekly =
            items(vendor(STEEL_VENDOR)).stream().filter(item -> Boolean.TRUE.equals(item.getRotatedWeekly())).toList();
        // 概率为 1 的每周限购商品随每轮一起展示，例如裂罅破解器。
        List<Product> fixed = weekly.stream().filter(item -> hasProbability(item, BigDecimal.ONE))
            .map(WarframeVendorRotationServiceImpl::product).toList();
        List<Product> candidates = weekly.stream().filter(item -> !hasProbability(item, BigDecimal.ONE))
            .map(WarframeVendorRotationServiceImpl::product).toList();
        LinkedHashMap<String, Object> linkedHashMap = new LinkedHashMap<>(supplied.data());
        List<Product> ordered = orderedSteelItems(candidates);
        if (ordered.isEmpty()) {
            if (!suppliedItems.isEmpty())
                return supplied;
            List<Map<String, Object>> rows = new ArrayList<>();
            candidates.forEach(item -> rows.add(steelItem(item, null, "轮换候选")));
            fixed.forEach(item -> rows.add(steelItem(item, null, "每周固定")));
            linkedHashMap.put("items", rows);
            linkedHashMap.put("itemCount", rows.size());
            return new WarframeWorldStateCommandVO(supplied.text(), linkedHashMap);
        }
        List<Map<String, Object>> cycle = new ArrayList<>();
        for (int i = 0; i < ordered.size(); i++)
            cycle.add(steelItem(ordered.get(i), i + 1, null));
        Instant now = clock.instant();
        Instant nextWeek;
        int currentIndex;
        Map<String, Object> current;
        if (suppliedItems.isEmpty()) {
            long week = elapsedWindows(STEEL_ANCHOR, now, WEEK_DAYS);
            currentIndex = Math.floorMod(week, ordered.size());
            Instant start = STEEL_ANCHOR.plus(week * WEEK_DAYS, ChronoUnit.DAYS);
            nextWeek = start.plus(WEEK_DAYS, ChronoUnit.DAYS);
            current = new LinkedHashMap<>();
            current.put("activationInstant", start.toString());
            current.put("activation", WarframeTimeDisplay.format(start));
            current.put("expiryInstant", nextWeek.toString());
            current.put("expiry", WarframeTimeDisplay.format(nextWeek));
            current.put("rotationNotice", "按官方商人顺序与周次锚点计算");
        } else {
            // 快照决定当前商品及时间，Vendor 仅按完整身份补价格和图片。
            current = new LinkedHashMap<>(suppliedItems.getFirst());
            currentIndex = matchingSteelIndex(ordered, Objects.toString(current.get("reward"), ""));
            nextWeek = current.get("expiryInstant") instanceof String expiry && !expiry.isBlank()
                ? Instant.parse(expiry) : null;
        }
        boolean hasNextWeek = nextWeek != null && nextWeek.isAfter(now);
        if (currentIndex >= 0) {
            cycle.get(currentIndex).put("offeringStatus", CURRENT_STEEL_OFFER);
            if (hasNextWeek) {
                for (int index = 0; index < cycle.size(); index++) {
                    int weeksAfterNext = Math.floorMod(index - currentIndex - 1, cycle.size());
                    putNextSteelAppearance(cycle.get(index),
                        nextWeek.plus((long)weeksAfterNext * WEEK_DAYS, ChronoUnit.DAYS));
                }
            }
            current.putAll(cycle.get(currentIndex));
        }
        current.put("rotation", cycle);
        current.put("offeringStatus", CURRENT_STEEL_OFFER);
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(current);
        for (Product item : fixed) {
            Map<String, Object> offer = steelItem(item, null, "每周固定");
            offer.put("expiryInstant", current.get("expiryInstant"));
            offer.put("expiry", current.get("expiry"));
            if (hasNextWeek)
                putNextSteelAppearance(offer, nextWeek);
            rows.add(offer);
        }
        linkedHashMap.put("items", rows);
        linkedHashMap.put("itemCount", rows.size());
        return new WarframeWorldStateCommandVO("本周钢铁奖励：" + current.get("reward"), linkedHashMap);
    }

    /** 按完整官方商品身份匹配轮换位置，未命中或存在多个候选时不能推算档期。 */
    private static int matchingSteelIndex(List<Product> ordered, String rewardKey) {
        List<String> identities = WarframeOfficialReferenceKeys.candidates(rewardKey);
        int match = -1;
        for (int index = 0; index < ordered.size(); index++) {
            List<String> candidateKeys = WarframeOfficialReferenceKeys.candidates(ordered.get(index).key());
            if (identities.stream().noneMatch(key -> candidateKeys.stream().anyMatch(key::equalsIgnoreCase)))
                continue;
            if (match >= 0)
                return -1;
            match = index;
        }
        return match;
    }

    /** 保留可比较的上架瞬间，并向图片提供北京时间。 */
    private static void putNextSteelAppearance(Map<String, Object> row, Instant nextAppearance) {
        row.put("nextAppearanceInstant", nextAppearance.toString());
        row.put("nextAppearance", WarframeTimeDisplay.format(nextAppearance));
    }

    /** 言录使上报可省略蓝图后缀，仅在周商品池内比较，成品和蓝图并存时仍须拒绝歧义。 */
    private static boolean matchesOffering(String name, String officialName) {
        return name.equalsIgnoreCase(officialName) || (name + " Blueprint").equalsIgnoreCase(officialName);
    }

    /** 价格池只能给出材料与参考数量。已知区间时保留两端，不将其中任何数值当成当周实报。 */
    private static List<WarframeWorldPriceVO> weeklyReferencePrices(OfficialVendorDTO manifest, int bin,
        WeeklyShopDTO<AcrithisSelectionDTO> shop, String offerKey) {
        List<List<RandomItemPricesPerBinDTO>> bins = manifest.getRandomItemPricesPerBin();
        if (bins == null || bin >= bins.size() || bins.get(bin) == null)
            return List.of();
        List<WarframeWorldPriceVO> prices = new ArrayList<>();
        for (RandomItemPricesPerBinDTO payment : bins.get(bin)) {
            if (payment == null || StrUtil.isBlank(payment.getType()))
                return List.of();
            List<RandomItemPricesPerBinItemReferencesDTO> matches = payment.getItemReferences() == null ? List.of()
                : payment.getItemReferences().stream().filter(Objects::nonNull)
                    .filter(ref -> payment.getType().equalsIgnoreCase(ref.getUniqueName())).toList();
            RandomItemPricesPerBinItemReferencesDTO material = matches.size() == 1 ? matches.getFirst() : null;
            String label = material == null ? payment.getType() : StrUtil.firstNonBlank(material.getNameZh(),
                material.getNameEn(), material.getName(), payment.getType());
            String icon = material == null ? null : material.getIconUrl();
            Integer amount = shop.quantity(offerKey, payment.getType());
            if (amount != null) {
                prices.add(
                    WarframeWorldPriceVO.of(payment.getType(), BigDecimal.valueOf(amount), icon, label, MANUAL_SOURCE));
                continue;
            }
            BigDecimal min = payment.getCountMinValue();
            BigDecimal max = payment.getCountMaxValue();
            if (min == null || max == null || min.signum() <= 0 || min.compareTo(max) > 0) {
                prices.add(new WarframeWorldPriceVO(payment.getType(), null, icon, label + "（数量待补）", null));
            } else if (min.compareTo(max) == 0) {
                prices.add(WarframeWorldPriceVO.of(payment.getType(), min, icon, label + "（参考）", "参考"));
            } else {
                String range =
                    min.stripTrailingZeros().toPlainString() + "–" + max.stripTrailingZeros().toPlainString();
                prices.add(new WarframeWorldPriceVO(payment.getType(), null, icon, range + " " + label + "（参考）", null));
            }
        }
        return List.copyOf(prices);
    }

    /** 同一套目录用于展示、核对和人工选择，未知条目不影响其他已识别商品。 */
    @Override
    public AcrithisVO acrithis() {
        Instant expiry = WikiRotationRawData.nextMonday(clock.instant());
        return acrithisView(expiry, warframeRotationConfirmationCache.acrithisShop(expiry));
    }

    /** 读写都沿用同一份周快照，不在逐件校验时重新访问 Redis。 */
    private AcrithisVO acrithisView(Instant expiry, WeeklyShopDTO<AcrithisSelectionDTO> shop) {
        OfficialVendorDTO manifest = vendor(ACRITHIS_VENDOR);
        List<ItemsDTO> weekly = items(manifest).stream()
            .filter(row -> row.getDurationHours() != null && WEEK_HOURS.compareTo(row.getDurationHours()) == 0)
            .toList();
        AcrithisVO empty = new AcrithisVO(expiry, shop.source().label(), List.of(), 0, List.of(), List.of());
        if (weekly.isEmpty() || manifest.getNumItemsPerBin() == null)
            return empty;
        BigDecimal bin = weekly.getFirst().getBin();
        if (bin == null || bin.signum() < 0 || bin.stripTrailingZeros().scale() > 0
            || bin.compareTo(BigDecimal.valueOf(manifest.getNumItemsPerBin().size())) >= 0
            || weekly.stream().anyMatch(row -> !bin.equals(row.getBin())))
            return empty;
        BigDecimal size = manifest.getNumItemsPerBin().get(bin.intValue());
        if (size == null || size.signum() <= 0 || size.stripTrailingZeros().scale() > 0
            || size.compareTo(BigDecimal.valueOf(weekly.size())) > 0)
            return empty;
        List<Product> products = new ArrayList<>();
        Map<String, OfferVO> options = new LinkedHashMap<>();
        for (ItemsDTO entry : weekly) {
            Product item = product(entry);
            if (item.quantity() == null || item.quantity().signum() <= 0
                || item.quantity().stripTrailingZeros().scale() > 0
                || item.quantity().compareTo(BigDecimal.valueOf(Integer.MAX_VALUE)) > 0)
                continue;
            // 单品价优先。只有必选整个价格池时才能列出材料，抽选子集时不猜本周选中了哪种。
            List<WarframeWorldPriceVO> prices = item.displayPrices();
            boolean editable = false;
            if (prices.isEmpty() && entry.getNumRandomItemPrices() != null) {
                List<WarframeWorldPriceVO> binPrices =
                    weeklyReferencePrices(manifest, bin.intValue(), shop, item.key());
                if (!binPrices.isEmpty()
                    && entry.getNumRandomItemPrices().compareTo(BigDecimal.valueOf(binPrices.size())) == 0) {
                    prices = binPrices;
                    editable = true;
                }
            }
            products.add(item);
            options.put(item.key(), new OfferVO(item.key(), item.name(), item.image(), item.quantity().intValueExact(),
                prices, editable, shop.quantities().getOrDefault(item.key(), Map.of()).keySet()));
        }
        AcrithisSelectionDTO manual = shop.selection();
        Set<String> selected = new LinkedHashSet<>();
        if (manual != null)
            selected.addAll(manual.keys());
        warframeRotationWikiSource.acrithis().filter(row -> expiry.equals(row.expiry())).stream()
            .flatMap(row -> row.offers().stream()).map(offer -> matchOffering(offer, products)).filter(Objects::nonNull)
            .forEach(selected::add);
        return new AcrithisVO(expiry, shop.source().label(), manual == null ? List.of() : manual.keys(),
            size.intValue(), List.copyOf(options.values()),
            selected.stream().map(options::get).filter(Objects::nonNull).limit(size.intValue()).toList());
    }

    /** 只允许改当周实际展示的随机材料，商品自带的固定价格保持只读。 */
    @Override
    @RdtLock
    public AcrithisVO changeAcrithisPrice(WeeklyVendorPriceDTO price) {
        distributedLockManager.lock(ACRITHIS_LOCK);
        validatePrice(price);
        Instant expiry = WikiRotationRawData.nextMonday(clock.instant());
        BusinessAssert.isTrue(expiry.equals(price.expiry()), WarframeWorldStateErrorCode.ACRITHIS_WEEK_CHANGED);
        WeeklyShopDTO<AcrithisSelectionDTO> shop = warframeRotationConfirmationCache.acrithisShop(expiry);
        AcrithisVO current = acrithisView(expiry, shop);
        BusinessAssert.isTrue(
            current.selected().stream().filter(OfferVO::editablePrice)
                .filter(item -> item.key().equals(price.offerKey())).flatMap(item -> item.prices().stream())
                .filter(cost -> price.currencyKey().equals(cost.currencyKey())).count() == 1,
            WarframeWorldStateErrorCode.WEEKLY_PRICE_INVALID);
        WeeklyShopDTO<AcrithisSelectionDTO> updated = shop.withPrice(price);
        if (updated != shop)
            warframeRotationConfirmationCache.saveAcrithis(expiry, updated);
        return acrithisView(expiry, updated);
    }

    /** 仅校正已有材料的数量，不接收任意商品、材料或可兑份数。 */
    @Override
    @RdtLock
    public NatahgasaCardVO changeNatahgasaPrice(WeeklyVendorPriceDTO price) {
        distributedLockManager.lock(NATAHGASA_LOCK);
        validatePrice(price);
        Instant expiry = WikiRotationRawData.nextMonday(clock.instant());
        BusinessAssert.isTrue(expiry.equals(price.expiry()), WarframeWorldStateErrorCode.NATAHGASA_WEEK_CHANGED);
        WeeklyShopDTO<Wares> shop = warframeRotationConfirmationCache.natahgasaShop(expiry);
        NatahgasaCardVO current = natahgasaView(expiry, shop);
        BusinessAssert.isTrue(current.offers().stream().filter(item -> item.key().equals(price.offerKey()))
            .flatMap(item -> item.costs().stream()).filter(cost -> cost.key().equals(price.currencyKey())).count() == 1,
            WarframeWorldStateErrorCode.WEEKLY_PRICE_INVALID);
        WeeklyShopDTO<Wares> updated = shop.withPrice(price);
        if (updated != shop)
            warframeRotationConfirmationCache.saveNatahgasa(expiry, updated);
        return natahgasaView(expiry, updated);
    }

    /** 数量必须能精确表示为正整数，空值只允许撤销已有的人工报价。 */
    private static void validatePrice(WeeklyVendorPriceDTO price) {
        BusinessAssert.isTrue(
            price != null && StrUtil.isNotBlank(price.offerKey()) && StrUtil.isNotBlank(price.currencyKey())
                && (price.amount() == null
                    || price.amount().signum() > 0 && price.amount().stripTrailingZeros().scale() <= 0
                        && price.amount().compareTo(BigDecimal.valueOf(Integer.MAX_VALUE)) <= 0),
            WarframeWorldStateErrorCode.WEEKLY_PRICE_INVALID);
    }

    /** 仅接收名称和数量能唯一确定的商品。 */
    private static String matchOffering(Reward offer, List<Product> products) {
        List<Product> matched = products.stream().filter(row -> matchesOffering(offer.name(), row.english())
            && row.quantity().compareTo(BigDecimal.valueOf(offer.count())) == 0).toList();
        return matched.size() == 1 ? matched.getFirst().key() : null;
    }

    /** 只接受当前目录的键，换周后拒绝旧表单。 */
    @Override
    @RdtLock
    public AcrithisVO confirmAcrithis(AcrithisSelectionDTO selection) {
        distributedLockManager.lock(ACRITHIS_LOCK);
        Instant expiry = WikiRotationRawData.nextMonday(clock.instant());
        WeeklyShopDTO<AcrithisSelectionDTO> shop = warframeRotationConfirmationCache.acrithisShop(expiry);
        validateSelection(acrithisView(expiry, shop), selection);
        WeeklyShopDTO<AcrithisSelectionDTO> updated =
            shop.withSelection(selection.keys().isEmpty() ? null : selection, WeeklyShopSource.ADMIN);
        if (updated != shop)
            warframeRotationConfirmationCache.saveAcrithis(expiry, updated);
        return acrithisView(expiry, updated);
    }

    /** {@inheritDoc} */
    @Override
    public WikiRefreshStatus refreshPublishedRotation() {
        return warframeRotationWikiSource.refresh();
    }

    /** {@inheritDoc} */
    @Override
    public RotationProposalDTO<AcrithisSelectionDTO> prepareAcrithis(List<String> names) {
        return matchWeeklyOffers(acrithis(), names);
    }

    /** {@inheritDoc} */
    @Override
    public RotationProposalDTO<AcrithisSelectionDTO>
        prepareAcrithisFromScreenshot(WarframeRotationScreenshot screenshot) {
        AcrithisVO current = acrithis();
        List<String> candidates = current.options().stream().map(OfferVO::name).toList();
        return matchWeeklyOffers(current, screenshot.matchDistinctOffers(candidates));
    }

    /** 同一次提案中的商品名、目录和到期时刻必须来自同一周。 */
    private static RotationProposalDTO<AcrithisSelectionDTO> matchWeeklyOffers(AcrithisVO current, List<String> names) {
        BusinessAssert.isTrue(!names.isEmpty() && names.size() <= current.limit(),
            WarframeWorldStateErrorCode.ACRITHIS_INCOMPLETE);
        List<String> keys = new ArrayList<>();
        for (String name : names) {
            List<String> matches = current.options().stream().filter(item -> name.equalsIgnoreCase(item.name()))
                .map(OfferVO::key).toList();
            BusinessAssert.isTrue(matches.size() == 1, WarframeWorldStateErrorCode.ACRITHIS_INCOMPLETE);
            if (current.selected().stream().noneMatch(offer -> offer.key().equals(matches.getFirst())))
                keys.add(matches.getFirst());
        }
        BusinessAssert.isTrue(!keys.isEmpty() && keys.size() + current.selected().size() <= current.limit(),
            WarframeWorldStateErrorCode.VENDOR_ALREADY_CONFIRMED);
        AcrithisSelectionDTO selection = new AcrithisSelectionDTO(current.expiry(), List.copyOf(keys));
        validateSelection(current, selection);
        return new RotationProposalDTO<>(selection, "本周言录使新增 · " + current.options().stream()
            .filter(offer -> keys.contains(offer.key())).map(OfferVO::name).collect(Collectors.joining("、")));
    }

    /** {@inheritDoc} */
    @Override
    @RdtLock
    public void confirmMissingAcrithis(AcrithisSelectionDTO selection, WeeklyShopSource origin) {
        distributedLockManager.lock(ACRITHIS_LOCK);
        Instant expiry = WikiRotationRawData.nextMonday(clock.instant());
        WeeklyShopDTO<AcrithisSelectionDTO> shop = warframeRotationConfirmationCache.acrithisShop(expiry);
        AcrithisVO current = acrithisView(expiry, shop);
        validateSelection(current, selection);
        AcrithisSelectionDTO previous = shop.selection();
        List<String> keys = new ArrayList<>();
        if (previous != null)
            keys.addAll(previous.keys());
        BusinessAssert.isTrue(
            !selection.keys().isEmpty() && selection.keys().size() + current.selected().size() <= current.limit()
                && current.selected().stream().noneMatch(offer -> selection.keys().contains(offer.key())),
            WarframeWorldStateErrorCode.VENDOR_ALREADY_CONFIRMED);
        keys.addAll(selection.keys());
        AcrithisSelectionDTO merged = new AcrithisSelectionDTO(current.expiry(), List.copyOf(keys));
        validateSelection(current, merged);
        warframeRotationConfirmationCache.saveAcrithis(expiry, shop.withSelection(merged, origin));
    }

    /** 后台可以清空，补录只填缺项，均不得超过官方限额。 */
    private static void validateSelection(AcrithisVO current, AcrithisSelectionDTO selection) {
        BusinessAssert.isTrue(selection != null && current.expiry().equals(selection.expiry()),
            WarframeWorldStateErrorCode.ACRITHIS_WEEK_CHANGED);
        List<String> selected = selection.keys();
        BusinessAssert.isTrue(
            selected != null && selected.size() <= current.limit()
                && selected.stream().distinct().count() == selected.size()
                && current.options().stream().map(OfferVO::key).collect(Collectors.toSet()).containsAll(selected),
            WarframeWorldStateErrorCode.ACRITHIS_SELECTION_INVALID);
    }

    /**
     * 返回武器。
     *
     * @return Warframe武器商人
     */
    @Override
    public WarframeWeaponVendorVO weapons() {
        Instant now = clock.instant();
        List<VendorVO> vendors = Arrays.stream(WarframeWeaponVendor.values())
            .map(vendor -> weapons(vendor, weaponRound(vendor, now))).toList();
        List<ElementVO> elements = Arrays.stream(WarframeValenceElement.values())
            .map(element -> new ElementVO(element.name(), element.getLabel())).toList();
        return new WarframeWeaponVendorVO(elements, vendors);
    }

    /**
     * 返回{@code observe}。
     *
     * @param observation 观察记录
     * @return Warframe武器商人
     */
    @Override
    public WarframeWeaponVendorVO observe(WarframeVendorObservationDTO observation) {
        ObservationInput observationInput = validateObservation(observation);
        Rotation rotation = requireActiveRotation(observation, observationInput);
        Bonus bonus = observationInput.bonus();
        warframeRotationConfirmationCache.saveVendorObservation(
            new WarframeVendorObservationDTO(observationInput.vendor().name(), rotation.id(), observation.weaponKey(),
                bonus == null ? null : bonus.element().name(), bonus == null ? null : bonus.percentage()),
            rotation.expiry());
        return weapons();
    }

    /** {@inheritDoc} */
    @Override
    public RotationProposalDTO<WarframeVendorObservationDTO> prepareObservation(String weapon, String element,
        BigDecimal percent) {
        return matchCurrentWeapon(weapon::equalsIgnoreCase, element, percent);
    }

    /** {@inheritDoc} */
    @Override
    public RotationProposalDTO<WarframeVendorObservationDTO>
        prepareObservationFromScreenshot(WarframeRotationScreenshot screenshot) {
        return matchCurrentWeapon(screenshot::containsName, screenshot.weaponElement(), screenshot.weaponPercent());
    }

    /** 按本轮在售清单确定唯一武器，确认文案只使用匹配后的名称、元素及核验过的数值。 */
    private RotationProposalDTO<WarframeVendorObservationDTO> matchCurrentWeapon(Predicate<String> matches,
        String element, BigDecimal percent) {
        WarframeValenceElement selected = Arrays.stream(WarframeValenceElement.values())
            .filter(value -> value.getLabel().equals(element) || value.name().equalsIgnoreCase(element)).findFirst()
            .orElse(null);
        BusinessAssert.isTrue(validBonus(selected, percent), WarframeWorldStateErrorCode.VENDOR_OBSERVATION_INVALID);
        List<RotationProposalDTO<WarframeVendorObservationDTO>> proposals = new ArrayList<>();
        for (VendorVO vendor : weapons().vendors()) {
            for (WeaponVO item : vendor.weapons()) {
                if (matches.test(item.name())) {
                    BusinessAssert.isTrue(!MANUAL_SOURCE.equals(item.bonusSource()),
                        WarframeWorldStateErrorCode.VENDOR_ALREADY_CONFIRMED);
                    WarframeVendorObservationDTO observation = new WarframeVendorObservationDTO(vendor.code(),
                        vendor.round(), item.key(), selected.name(), percent);
                    proposals.add(new RotationProposalDTO<>(observation,
                        "本轮 " + item.name() + " · " + selected.getLabel() + " " + percent.toPlainString() + "%"));
                }
            }
        }
        BusinessAssert.isTrue(proposals.size() == 1, WarframeWorldStateErrorCode.VENDOR_OBSERVATION_INVALID);
        return proposals.getFirst();
    }

    /** {@inheritDoc} */
    @Override
    public void confirmMissingObservation(WarframeVendorObservationDTO observation) {
        ObservationInput input = validateObservation(observation);
        BusinessAssert.isTrue(input.bonus() != null, WarframeWorldStateErrorCode.VENDOR_OBSERVATION_INVALID);
        Rotation rotation = requireActiveRotation(observation, input);
        BusinessAssert.isTrue(
            warframeRotationConfirmationCache.saveMissingVendorObservation(observation, rotation.expiry()),
            WarframeWorldStateErrorCode.VENDOR_ALREADY_CONFIRMED);
    }

    /** 两个写入口均在查验有效武器之后再检查换轮。 */
    private Rotation requireActiveRotation(WarframeVendorObservationDTO observation,
        ObservationInput observationInput) {
        Rotation rotation = weaponRound(observationInput.vendor(), clock.instant());
        BusinessAssert.isTrue(rotation.id().equals(observation.round()),
            WarframeWorldStateErrorCode.VENDOR_ROUND_CHANGED);
        BusinessAssert.isTrue(hasWeapon(observationInput.vendor(), rotation, observation.weaponKey()),
            WarframeWorldStateErrorCode.VENDOR_OBSERVATION_INVALID);
        BusinessAssert.isTrue(weaponRound(observationInput.vendor(), clock.instant()).equals(rotation),
            WarframeWorldStateErrorCode.VENDOR_ROUND_CHANGED);
        return rotation;
    }

    /**
     * 校验观察记录。
     *
     * @param observation 观察记录
     * @return 观察记录输入
     */
    private ObservationInput validateObservation(WarframeVendorObservationDTO observation) {
        WarframeWeaponVendor vendor = observation == null ? null : WarframeWeaponVendor.find(observation.vendor());
        WarframeValenceElement element =
            observation == null ? null : WarframeValenceElement.find(observation.element());
        BigDecimal percentage = observation == null ? null : observation.bonusPercent();
        boolean clear = observation != null && observation.element() == null && percentage == null;
        BusinessAssert.isTrue(vendor != null && (clear || validBonus(element, percentage)),
            WarframeWorldStateErrorCode.VENDOR_OBSERVATION_INVALID);
        return new ObservationInput(vendor, clear ? null : new Bonus(element, percentage));
    }

    /**
     * 判断加成是否满足约束。
     *
     * @param element 元素
     * @param percentage {@code percentage}
     * @return 加成是否满足约束
     */
    private static boolean validBonus(WarframeValenceElement element, BigDecimal percentage) {
        return element != null && percentage != null && percentage.compareTo(MIN_BONUS) >= 0
            && percentage.compareTo(MAX_BONUS) <= 0 && percentage.stripTrailingZeros().scale() <= 2;
    }

    /**
     * 判断是否存在武器。
     *
     * @param vendor 商人
     * @param rotation 轮换
     * @param weaponKey 武器键
     * @return 是否存在武器
     */
    private boolean hasWeapon(WarframeWeaponVendor vendor, Rotation rotation, String weaponKey) {
        return StrUtil.isNotBlank(weaponKey)
            && weapons(vendor, rotation).weapons().stream().anyMatch(item -> item.key().equals(weaponKey));
    }

    /**
     * 返回武器。
     *
     * @param vendor 商人
     * @param rotation 轮换
     * @return 商人
     */
    private VendorVO weapons(WarframeWeaponVendor vendor, Rotation rotation) {
        OfficialVendorDTO manifest = vendor(vendor.getManifest());
        List<ItemsDTO> entries = items(manifest);
        boolean grouped = vendor == WarframeWeaponVendor.CODA;
        int bin = Math.floorMod(rotation.index(), 2);
        if (grouped && (manifest == null || !Boolean.TRUE.equals(manifest.getIsOneBinPerCycle())
            || !entries.stream().map(ItemsDTO::getBin).filter(Objects::nonNull).map(BigDecimal::stripTrailingZeros)
                .collect(Collectors.toSet()).equals(Set.of(BigDecimal.ZERO, BigDecimal.ONE))))
            return new VendorVO(vendor.name(), vendor.getLabel(), rotation.id(), rotation.expiry(), null, List.of());
        Map<String, WarframeVendorObservationDTO> bonuses =
            warframeRotationConfirmationCache.vendorObservations(vendor.name(), rotation.id());
        String batch = grouped ? (bin == 0 ? "B" : "A") : null;
        List<Product> active = entries.stream()
            .filter(item -> !grouped || item.getBin() != null && item.getBin().compareTo(BigDecimal.valueOf(bin)) == 0)
            .map(WarframeVendorRotationServiceImpl::product).toList();
        Map<String, Bonus> reported = warframeRotationWikiSource.weapons(vendor, rotation.expiry(), batch)
            .map(report -> reportedBonuses(report, active)).orElse(Map.of());
        List<WeaponVO> weapons = active.stream().map(item -> {
            WarframeVendorObservationDTO manual = bonuses.get(item.key());
            Bonus bonus = manual == null ? reported.get(item.key())
                : new Bonus(WarframeValenceElement.find(manual.element()), manual.bonusPercent());
            return new WeaponVO(item.key(), item.name(), item.image(), item.displayPrices(),
                bonus == null ? null : bonus.element().name(), bonus == null ? null : bonus.percentage(),
                bonus == null ? null : manual == null ? "社区上报" : MANUAL_SOURCE);
        }).toList();
        return new VendorVO(vendor.name(), vendor.getLabel(), rotation.id(), rotation.expiry(), batch, weapons);
    }

    /** 逐件核对本地商品身份，不能用行号匹配，也不能将其他批次的加成套给本轮。 */
    private static Map<String, Bonus> reportedBonuses(WikiRotationRawData report, List<Product> active) {
        Map<String, Bonus> bonuses = new LinkedHashMap<>();
        Set<String> seen = new HashSet<>();
        for (WikiRotationRawData.Bonus row : report.bonuses()) {
            List<Product> matched = active.stream()
                .filter(item -> row.name().equalsIgnoreCase(item.english()) || row.name().equals(item.name())).toList();
            WarframeValenceElement element = WarframeValenceElement.find(row.element());
            if (matched.size() != 1 || !validBonus(element, row.bonusPercent()))
                continue;
            String key = matched.getFirst().key();
            if (seen.add(key))
                bonuses.put(key, new Bonus(element, row.bonusPercent()));
            else
                bonuses.remove(key);
        }
        return Map.copyOf(bonuses);
    }

    /**
     * 返回商人。
     *
     * @param key 目标Warframe商人轮换的键
     * @return 官方商人
     */
    private OfficialVendorDTO vendor(String key) {
        WarframeOfficialRecordReadDTO warframeOfficialRecordRead = warframeOfficialLookupService
            .records(WarframeOfficialDataDomain.VENDOR, List.of(key)).get(key.toLowerCase(Locale.ROOT));
        return warframeOfficialRecordRead != null && warframeOfficialRecordRead.data() instanceof OfficialVendorDTO dto
            ? dto : null;
    }

    /**
     * 返回符合当前条件的条目集合。
     *
     * @param vendor 商人
     * @return 匹配到的条目集合DTO列表
     */
    private static List<ItemsDTO> items(OfficialVendorDTO vendor) {
        return vendor == null || vendor.getItems() == null ? List.of() : vendor.getItems().stream()
            .filter(item -> item != null && StrUtil.isNotBlank(item.getStoreItem())).toList();
    }

    /**
     * 返回商品。
     *
     * @param entry 记录
     * @return 商品
     */
    private static Product product(ItemsDTO entry) {
        String key = entry.getStoreItem();
        List<String> identities = WarframeOfficialReferenceKeys.candidates(key);
        List<ItemsItemReferencesDTO> references = entry.getItemReferences() == null ? List.<ItemsItemReferencesDTO>of()
            : entry.getItemReferences().stream().filter(Objects::nonNull)
                .filter(ref -> identities.stream().anyMatch(identity -> identity.equalsIgnoreCase(ref.getUniqueName())))
                .toList();
        ItemsItemReferencesDTO reference = references.size() == 1 ? references.getFirst() : null;
        String name = reference == null ? key
            : StrUtil.firstNonBlank(reference.getNameZh(), reference.getNameEn(), reference.getName(), key);
        List<Price> prices = entry.getItemPrices() == null ? List.of() : entry.getItemPrices().stream()
            .filter(amount -> amount != null && amount.getItemCount() != null).map(amount -> {
                ItemsItemPricesItemReferencesDTO text = amount.getItemReferences() == null ? null
                    : amount.getItemReferences().stream().filter(Objects::nonNull).findFirst().orElse(null);
                String currency = text == null ? amount.getItemType()
                    : StrUtil.firstNonBlank(text.getNameZh(), text.getNameEn(), text.getName(), amount.getItemType());
                return new Price(amount.getItemType(), currency, amount.getItemCount(),
                    text == null ? null : text.getIconUrl());
            }).filter(amount -> StrUtil.isNotBlank(amount.name())).toList();
        return new Product(key, name,
            reference == null ? null : StrUtil.firstNonBlank(reference.getNameEn(), reference.getName()),
            reference == null ? null : reference.getIconUrl(), prices, entry.getQuantity(), entry.getPurchaseLimit());
    }

    /**
     * 判断是否存在{@code Probability}。
     *
     * @param itemsDTO 条目
     * @param probability {@code probability}
     * @return 是否存在{@code Probability}
     */
    private static boolean hasProbability(ItemsDTO itemsDTO, BigDecimal probability) {
        return itemsDTO.getProbability() != null && itemsDTO.getProbability().compareTo(probability) == 0;
    }

    /**
     * 返回符合当前条件的{@code ordered}钢铁条目集合。
     *
     * @param candidates 候选项
     * @return 匹配到的商品列表
     */
    private static List<Product> orderedSteelItems(List<Product> candidates) {
        if (candidates.size() != STEEL_ROTATION_LENGTH
            || candidates.stream().map(Product::key).distinct().count() != STEEL_ROTATION_LENGTH)
            return List.of();
        for (int index = 0; index < candidates.size(); index++) {
            if (STEEL_ANCHOR_ITEM.equals(candidates.get(index).key())) {
                ArrayList<Product> ordered = new ArrayList<>(candidates.subList(index, candidates.size()));
                ordered.addAll(candidates.subList(0, index));
                return ordered;
            }
        }
        return List.of();
    }

    /**
     * 返回钢铁条目。
     *
     * @param product 商品
     * @param index 待处理元素的位置
     * @param status 状态
     * @return 按键组织的对象映射
     */
    private static Map<String, Object> steelItem(Product product, Integer index, String status) {
        LinkedHashMap<String, Object> item = new LinkedHashMap<String, Object>();
        item.put("item", product.name());
        item.put("reward", product.name());
        item.put("rewardKey", product.key());
        item.put("itemKey", product.key());
        if (product.image() != null)
            item.put("imageUrl", product.image());
        if (!product.prices().isEmpty()) {
            List<WarframeWorldPriceVO> prices = product.displayPrices();
            item.put("price", prices.stream().map(WarframeWorldPriceVO::displayText).collect(Collectors.joining("、")));
            item.put("prices", prices);
        }
        if (product.quantity() != null)
            item.put("count", product.quantity());
        if (product.purchaseLimit() != null)
            item.put("purchaseLimit", product.purchaseLimit());
        if (index != null)
            item.put("rotationIndex", index);
        if (status != null)
            item.put("offeringStatus", status);
        return item;
    }

    /**
     * 计算从轮换基准到查询时刻经过的完整轮次。
     *
     * @param anchor 本次操作使用的{@code anchor}
     * @param asOf 本次操作使用的{@code asOf}
     * @param days {@code days}
     * @return 截至当前的耗时
     */
    private static long elapsedWindows(Instant anchor, Instant asOf, int days) {
        return Math.floorDiv(asOf.getEpochSecond() - anchor.getEpochSecond(), days * 86_400L);
    }

    /**
     * 返回武器轮次。
     *
     * @param vendor 商人
     * @param now 执行本操作使用的当前时刻
     * @return 轮换
     */
    private static Rotation weaponRound(WarframeWeaponVendor vendor, Instant now) {
        Instant anchor = vendor.getAnchor();
        long index = elapsedWindows(anchor, now, WEAPON_ROTATION_DAYS);
        return new Rotation(index, anchor.plus(index * WEAPON_ROTATION_DAYS, ChronoUnit.DAYS));
    }

    /** Vendor 中确认的商品。 */
    private record Product(String key, String name, String english, String image, List<Price> prices,
        BigDecimal quantity, BigDecimal purchaseLimit) {
        /**
         * 整理展示用的价格。
         *
         * @return 匹配到的Warframe世界价格VO列表
         */
        List<WarframeWorldPriceVO> displayPrices() {
            return prices.stream()
                .map(price -> WarframeWorldPriceVO.of(price.key(), price.count(), price.image(), price.name(), null))
                .toList();
        }
    }

    /** 官方 Vendor 中的货币身份、每件价格和货币图标。 */
    private record Price(String key, String name, BigDecimal count, String image) {
    }

    /** 四日窗口。 */
    private record Rotation(long index, Instant start) {
        /**
         * 返回标识。
         *
         * @return 标识文本
         */
        String id() {
            return start.toString();
        }

        /**
         * 返回过期时间。
         *
         * @return {@code Instant}
         */
        Instant expiry() {
            return start.plus(WEAPON_ROTATION_DAYS, ChronoUnit.DAYS);
        }
    }

    /** 人工观察的元素与加成。 */
    private record Bonus(WarframeValenceElement element, BigDecimal percentage) {
    }

    /** 已校验的商人确认值及其可选属性。 */
    private record ObservationInput(WarframeWeaponVendor vendor, Bonus bonus) {
    }
}
