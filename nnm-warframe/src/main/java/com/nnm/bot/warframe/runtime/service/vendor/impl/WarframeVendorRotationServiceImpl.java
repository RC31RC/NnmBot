package com.nnm.bot.warframe.runtime.service.vendor.impl;

import cn.hutool.core.util.StrUtil;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeCommunityMappingScope;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeCommunityCatalogService;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialReferenceKeys;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameIndexDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.reference.OfficialItemLocalizationDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.world.OfficialVendorDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.world.OfficialVendorDTO.ItemsDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.world.OfficialVendorDTO.ItemsItemPricesItemReferencesDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.world.OfficialVendorDTO.ItemsItemReferencesDTO;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialLookupService;
import com.nnm.bot.warframe.runtime.cache.WarframeRotationConfirmationCache;
import com.nnm.bot.warframe.runtime.client.worldstate.WarframeRotationWikiSource;
import com.nnm.bot.warframe.runtime.constant.WarframeValenceElement;
import com.nnm.bot.warframe.runtime.constant.WarframeWeaponVendor;
import com.nnm.bot.warframe.runtime.constant.WarframeWorldStateErrorCode;
import com.nnm.bot.warframe.runtime.constant.WikiRefreshStatus;
import com.nnm.bot.warframe.runtime.mapper.WarframeTimeDisplay;
import com.nnm.bot.warframe.runtime.mapper.worldstate.WarframeWorldStateMarkupCleaner;
import com.nnm.bot.warframe.runtime.mapper.worldstate.WarframeWorldStateProjector;
import com.nnm.bot.warframe.runtime.ocr.WarframeRotationScreenshot;
import com.nnm.bot.warframe.runtime.pojo.dto.vendor.AcrithisSelectionDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.vendor.WarframeVendorObservationDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.RotationProposalDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.AcrithisVO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.AcrithisVO.OfferVO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.NatahgasaCardVO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.NatahgasaCardVO.CostVO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.WarframeWeaponVendorVO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.WarframeWeaponVendorVO.ElementVO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.WarframeWeaponVendorVO.VendorVO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.WarframeWeaponVendorVO.WeaponVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldPriceVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateCommandVO;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiRotationRawData;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiRotationRawData.Reward;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiSnapshotRawData.Ware;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiSnapshotRawData.Wares;
import com.nnm.bot.warframe.runtime.service.vendor.WarframeVendorRotationService;
import jakarta.annotation.Resource;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/** 官方商品顺序和分组按采用版本读取，人工加成只保留当前四日窗口。 */
@Service
public class WarframeVendorRotationServiceImpl implements WarframeVendorRotationService {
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

    /** 兑换页只提供英文名称。合并商品和材料后一次查索引、一次批量补图，避免逐件查库。 */
    @Override
    public NatahgasaCardVO natahgasa() {
        Wares wares = warframeRotationWikiSource.natahgasa().orElse(null);
        if (wares == null)
            return new NatahgasaCardVO(
                WarframeTimeDisplay.formatMinute(WikiRotationRawData.nextMonday(clock.instant())), "本周商品待确认",
                List.of());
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
                return new CostVO(material.name(), material.iconUrl(), cost.count());
            }).toList();
            offers
                .add(new NatahgasaCardVO.OfferVO(item.name(), item.iconUrl(), ware.count(), ware.multiplier(), costs));
        }
        return new NatahgasaCardVO(WarframeTimeDisplay.formatMinute(wares.expiry()), "社区上报", List.copyOf(offers));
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

    /** 同一套目录用于展示、核对和人工选择，未知条目不影响其他已识别商品。 */
    @Override
    public AcrithisVO acrithis() {
        Instant expiry = WikiRotationRawData.nextMonday(clock.instant());
        OfficialVendorDTO manifest = vendor(ACRITHIS_VENDOR);
        List<ItemsDTO> weekly = items(manifest).stream()
            .filter(row -> row.getDurationHours() != null && WEEK_HOURS.compareTo(row.getDurationHours()) == 0)
            .toList();
        AcrithisVO empty = new AcrithisVO(expiry, false, 0, List.of(), List.of());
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
        List<Product> products = weekly.stream().map(WarframeVendorRotationServiceImpl::product)
            .filter(item -> item.quantity() != null && item.quantity().signum() > 0
                && item.quantity().stripTrailingZeros().scale() <= 0
                && item.quantity().compareTo(BigDecimal.valueOf(Integer.MAX_VALUE)) <= 0)
            .toList();
        Map<String, OfferVO> options = new LinkedHashMap<>();
        for (Product item : products)
            options.put(item.key(), new OfferVO(item.key(), item.name(), item.image(), item.quantity().intValueExact(),
                item.displayPrices()));
        AcrithisSelectionDTO manual = warframeRotationConfirmationCache.acrithis(expiry);
        List<String> selected = manual == null ? warframeRotationWikiSource.acrithis().stream()
            .flatMap(row -> row.offers().stream()).map(offer -> matchOffering(offer, products)).filter(Objects::nonNull)
            .distinct().limit(size.intValue()).toList() : manual.keys();
        return new AcrithisVO(expiry, manual != null, size.intValue(), List.copyOf(options.values()),
            selected.stream().map(options::get).filter(Objects::nonNull).toList());
    }

    /** 仅接收名称和数量能唯一确定的商品。 */
    private static String matchOffering(Reward offer, List<Product> products) {
        List<Product> matched = products.stream().filter(row -> matchesOffering(offer.name(), row.english())
            && row.quantity().compareTo(BigDecimal.valueOf(offer.count())) == 0).toList();
        return matched.size() == 1 ? matched.getFirst().key() : null;
    }

    /** 只接受当前目录的键，换周后拒绝旧表单。 */
    @Override
    public AcrithisVO confirmAcrithis(AcrithisSelectionDTO selection) {
        validateSelection(acrithis(), selection);
        warframeRotationConfirmationCache.saveAcrithis(selection);
        return acrithis();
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
        BusinessAssert.isTrue(!current.manual(), WarframeWorldStateErrorCode.VENDOR_ALREADY_CONFIRMED);
        BusinessAssert.isTrue(current.limit() > 0 && names.size() == current.limit(),
            WarframeWorldStateErrorCode.ACRITHIS_INCOMPLETE);
        List<String> keys = new ArrayList<>();
        for (String name : names) {
            List<String> matches = current.options().stream().filter(item -> name.equalsIgnoreCase(item.name()))
                .map(OfferVO::key).toList();
            BusinessAssert.isTrue(matches.size() == 1, WarframeWorldStateErrorCode.ACRITHIS_INCOMPLETE);
            keys.add(matches.getFirst());
        }
        AcrithisSelectionDTO selection = new AcrithisSelectionDTO(current.expiry(), List.copyOf(keys));
        validateSelection(current, selection);
        return new RotationProposalDTO<>(selection, "本周言录使整组商品 · " + String.join("、", names));
    }

    /** {@inheritDoc} */
    @Override
    public void confirmMissingAcrithis(AcrithisSelectionDTO selection) {
        AcrithisVO current = acrithis();
        validateSelection(current, selection);
        BusinessAssert.isTrue(current.limit() > 0 && selection.keys().size() == current.limit(),
            WarframeWorldStateErrorCode.ACRITHIS_INCOMPLETE);
        BusinessAssert.isTrue(warframeRotationConfirmationCache.saveMissingAcrithis(selection),
            WarframeWorldStateErrorCode.VENDOR_ALREADY_CONFIRMED);
    }

    /** 后台允许清空或部分选择，补录在此基础上另行要求整组齐全。 */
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
