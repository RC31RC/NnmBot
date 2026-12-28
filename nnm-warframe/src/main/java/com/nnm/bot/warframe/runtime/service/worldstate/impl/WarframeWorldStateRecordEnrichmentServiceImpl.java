package com.nnm.bot.warframe.runtime.service.worldstate.impl;

import java.math.BigDecimal;
import com.nnm.bot.warframe.persistent.official.pojo.dto.items.OfficialFusionBundlesDTO;
import static com.nnm.bot.warframe.runtime.constant.WarframeWorldStateDisplayConstants.PLATINUM_CURRENCY_KEY;

import static com.nnm.bot.warframe.normalization.WarframeNameNormalizer.hasChinese;
import static com.nnm.bot.warframe.normalization.WarframeNameNormalizer.isReadableDisplayName;
import static com.nnm.bot.warframe.runtime.service.worldstate.impl.WarframeWorldStateProjectionFields.first;
import static com.nnm.bot.warframe.runtime.service.worldstate.impl.WarframeWorldStateProjectionFields.normalize;
import static com.nnm.bot.warframe.runtime.service.worldstate.impl.WarframeWorldStateProjectionFields.putIfAbsent;
import static com.nnm.bot.warframe.runtime.service.worldstate.impl.WarframeWorldStateProjectionFields.text;
import static com.nnm.bot.warframe.runtime.service.worldstate.impl.WarframeWorldStateProjectionFields.toStringKeys;

import cn.hutool.core.text.CharSequenceUtil;
import cn.hutool.core.util.BooleanUtil;
import cn.hutool.core.util.StrUtil;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeCommunityMappingScope;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeCommunityCatalogService;

import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.pojo.dto.crafting.OfficialRecipeDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.items.OfficialBundleDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.items.OfficialRewardPackDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.items.OfficialSkinDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.world.OfficialRegionDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.worldstate.OfficialBossDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.worldstate.OfficialFissureModifierDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.progression.OfficialNightwaveDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.reference.OfficialLanguageStringDTO;
import com.nnm.bot.warframe.persistent.official.service.worldstate.WarframeWorldStateCodebookService;
import com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialReferenceKeys;
import com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialValues;
import com.nnm.bot.warframe.persistent.official.service.image.WarframeImageResolver;
import com.nnm.bot.warframe.runtime.constant.WarframeFlashSaleConstants;
import com.nnm.bot.warframe.runtime.constant.WarframeWorldStateDisplayConstants;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialLookupService;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateCommandVO;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeSteamPriceService;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeWorldStateRecordEnrichmentService;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Objects;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameIndexDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WarframeWorldStateUnresolvedReferenceDTO;
import com.nnm.bot.warframe.runtime.service.worldstate.impl.WarframeWorldStateActivityProjection;
import com.nnm.bot.warframe.runtime.service.worldstate.impl.WarframeWorldStatePriceProjection;
import java.util.Map.Entry;

/** 使用已采纳官方／自维护记录补全管理端图片、科研条件与星图基础语境，不猜测歧义身份。 */
@Service
@Slf4j
public class WarframeWorldStateRecordEnrichmentServiceImpl implements WarframeWorldStateRecordEnrichmentService {
    private static final String TRADER_TITLE =
        WarframeWorldStateDisplayConstants.sectionTitle(WarframeCommandCodes.VOID_TRADER, null);
    private static final Set<String> ITEM_FIELDS = Set.of("item", "itemKey", "reward", "uniqueName");
    private static final Set<String> CIRCUIT_TITLES = Set.of("回廊", "普通回廊", "灵化轮换");
    private static final Set<String> NIGHTWAVE_TITLES = Set.of("电波", "午夜电波");
    private static final String NIGHTWAVE_PREFIX = "challenges/";
    private static final String SHARD_SELECTION_NOTE = "仅展示官方静态候选，实际源力石由账号与结算规则决定";
    private static final Map<String,
        WarframeOfficialDataDomain> STATIC_REFERENCES = Map.of("syndicate", WarframeOfficialDataDomain.SYNDICATE,
            "boss", WarframeOfficialDataDomain.BOSS, "faction", WarframeOfficialDataDomain.FACTION, "missionType",
            WarframeOfficialDataDomain.MISSION_TYPE, "modifier", WarframeOfficialDataDomain.FISSURE_MODIFIER, "tierKey",
            WarframeOfficialDataDomain.FISSURE_MODIFIER, "upgradeType", WarframeOfficialDataDomain.UPGRADE_TYPE);
    private static final String SYNDICATE_MISSIONS_TITLE = "集团任务";
    private static final String VITUS_ESSENCE_KEY = "/Lotus/Types/Items/MiscItems/Elitium";
    private static final String COMMAND_IMAGE_ROLE_PREFIX = "command:";
    private static final String FISSURE_IMAGE_ROLE_PREFIX = "fissure-tier:";
    private static final String OMNIA_FISSURE_TIER = "VoidT6";
    private static final List<String> OMNIA_COMPATIBLE_RELIC_TIERS = List.of("VoidT1", "VoidT2", "VoidT3", "VoidT4");
    private static final String LANGUAGE_ROOT = "/Lotus/Language/";
    private static final String STAR_CHART_FACTION_KEY_PREFIX = LANGUAGE_ROOT + "Game/Faction_";
    private static final String FACTION_LANGUAGE_KEY_PREFIX = LANGUAGE_ROOT + "Factions/Faction_";
    private static final Pattern CREATOR_CREDIT =
        Pattern.compile("(?i)\\b(?:designed|created) by \\S|由\\s*[^。\\r\\n]{1,120}设计");
    private static final CurrencyImage CREDITS_IMAGE = new CurrencyImage("credit-bundle", "creditsImageUrl");
    private static final CurrencyImage PLATINUM_IMAGE = new CurrencyImage(PLATINUM_CURRENCY_KEY, "platinumImageUrl");
    private static final Map<String, CurrencyImage> CURRENCY_IMAGES = Map.of("credits", CREDITS_IMAGE, "rewardCredits",
        CREDITS_IMAGE, "platinum", PLATINUM_IMAGE, WarframeWorldStatePriceProjection.CREDITS_OVERRIDE, CREDITS_IMAGE,
        WarframeWorldStatePriceProjection.PREMIUM_OVERRIDE, PLATINUM_IMAGE,
        WarframeWorldStatePriceProjection.ORIGINAL_PRICE, PLATINUM_IMAGE, WarframeWorldStatePriceProjection.SALE_PRICE,
        PLATINUM_IMAGE, "ducats", new CurrencyImage("ducats", "ducatsImageUrl"), "ayaPrice",
        new CurrencyImage("aya", "ayaImageUrl"), "regalAyaPrice", new CurrencyImage("regal-aya", "regalAyaImageUrl"));
    private static final List<WarframeOfficialDataDomain> UNKEYED_REWARD_DOMAINS =
        List.of(WarframeOfficialDataDomain.FUSION_BUNDLES, WarframeOfficialDataDomain.RESOURCES);

    /** 从已采纳数据中解析运行时字段引用的唯一官方身份。 */
    @Resource
    private WarframeOfficialLookupService warframeOfficialLookupService;

    /** 取得已确认物品身份对应的展示素材。 */
    @Resource
    private WarframeImageResolver warframeImageResolver;

    /** 提供人工维护的运行时键与官方身份映射。 */
    @Resource
    private WarframeWorldStateCodebookService warframeWorldStateCodebookService;

    /** 读取已采集的 Steam 国区报价，页面和命令共享这一份快照。 */
    @Resource
    private WarframeSteamPriceService warframeSteamPriceService;

    /** 提供经核对的奖励身份与图片引用，图片解析服务统一校验资源来源。 */
    @Resource
    private WarframeCommunityCatalogService warframeCommunityCatalogService;

    /**
     * 按已采纳静态数据批量补齐物品图片、活动说明和节点基础信息；原始快照保持不变。
     *
     * @param originals 名称翻译前的世界状态投影。
     * @param displays 名称翻译后的同序投影。
     * @return 带可用图片与说明的投影。
     */
    @Override
    public List<WarframeWorldStateCommandVO> enrich(List<WarframeWorldStateCommandVO> originals,
        List<WarframeWorldStateCommandVO> displays) {
        Set<String> keys = new LinkedHashSet<>();
        Set<String> frameNames = new LinkedHashSet<>();
        Set<String> unkeyedItems = new LinkedHashSet<>();
        originals.forEach(output -> {
            collect(output.data(), keys);
            collectUnkeyedItems(output.data(), unkeyedItems);
            if (CIRCUIT_TITLES.contains(StrUtil.emptyIfNull(text(output.data().get("title"))))
                && output.data().get("items") instanceof Collection<?> rows) {
                rows.forEach(row -> {
                    if (row instanceof Map<?, ?> item && item.get("item") instanceof String name
                        && !CharSequenceUtil.isBlank(name)) {
                        keys.add(name);
                        // 普通路线的短名只指战甲，不能与同名元素或皮肤混用。
                        if (!name.startsWith("/") && ("普通回廊".equals(output.data().get("title"))
                            || Boolean.FALSE.equals(item.get("incarnon"))))
                            frameNames.add(name);
                    }
                });
            }
        });
        // 奖励池阶段由后续已入库投影生成，不存在于原始官方任务行中。
        displays.forEach(output -> collectUnkeyedItems(output.data(), unkeyedItems));
        displays.forEach(output -> collect(output.data(), keys));
        Map<WarframeOfficialDataDomain, Set<String>> referenceKeys = new EnumMap<>(WarframeOfficialDataDomain.class);
        originals.forEach(output -> {
            collectReferences(output.data(), referenceKeys);
            if (NIGHTWAVE_TITLES.contains(StrUtil.emptyIfNull(text(output.data().get("title"))))) {
                collectNightwave(output.data(), referenceKeys.computeIfAbsent(WarframeOfficialDataDomain.NIGHTWAVE,
                    ignored -> new LinkedHashSet<>()));
            }
            if ("新闻".equals(output.data().get("title")) && output.data().get("items") instanceof Collection<?> rows) {
                for (Object row : rows) {
                    if (row instanceof Map<?, ?> map && map.get("title") instanceof String title
                        && title.startsWith(LANGUAGE_ROOT)) {
                        referenceKeys.computeIfAbsent(WarframeOfficialDataDomain.LANGUAGE_STRING,
                            ignored -> new LinkedHashSet<>()).add(title);
                    }
                }
            }
        });
        Set<String> nodeKeys = new LinkedHashSet<>();
        originals.forEach(output -> collectNodes(output.data(), nodeKeys));
        Map<String, WarframeOfficialRecordReadDTO> nodes = nodeKeys.isEmpty() ? Map.of()
            : warframeOfficialLookupService.records(WarframeOfficialDataDomain.REGION, nodeKeys);
        for (WarframeOfficialRecordReadDTO node : nodes.values()) {
            if (node.data() instanceof OfficialRegionDTO region) {
                String key = factionLanguageKey(first(region.getFactionNameZh(), region.getFactionName()));
                if (key != null)
                    referenceKeys
                        .computeIfAbsent(WarframeOfficialDataDomain.LANGUAGE_STRING, ignored -> new LinkedHashSet<>())
                        .add(key);
            }
        }
        Map<WarframeOfficialDataDomain, Map<String, WarframeOfficialRecordReadDTO>> references =
            new EnumMap<>(WarframeOfficialDataDomain.class);
        referenceKeys.forEach((domain, values) -> {
            Map<String, WarframeOfficialRecordReadDTO> found = warframeOfficialLookupService.records(domain, values);
            references.put(domain, found == null ? Map.of() : found);
        });
        WarframeWorldStateActivityProjection activities = new WarframeWorldStateActivityProjection(originals,
            warframeOfficialLookupService, warframeWorldStateCodebookService);
        boolean hasCycles = warframeImageResolver != null
            && originals.stream().anyMatch(output -> "平原".equals(output.data().get("title")));
        Set<String> fissureTiers = warframeImageResolver == null ? Set.of() : fissureTiers(originals);
        Set<CurrencyImage> requestedCurrencyImages = new LinkedHashSet<>();
        if (warframeImageResolver != null)
            displays.forEach(output -> collectCurrencyImages(output.data(), requestedCurrencyImages));
        boolean needsAssets = hasCycles || !fissureTiers.isEmpty() || !requestedCurrencyImages.isEmpty()
            || !keys.isEmpty() || !unkeyedItems.isEmpty();
        if (!needsAssets && !activities.requested() && nodeKeys.isEmpty() && referenceKeys.isEmpty()) {
            return displays;
        }
        Map<WarframeCommunityMappingScope, Map<String, List<String>>> assetMappings =
            needsAssets ? readAssetMappings() : Map.of();
        Map<String, List<WarframeOfficialNameDTO>> matches = new LinkedHashMap<>();
        for (WarframeOfficialDataDomain domain : WarframeOfficialDataDomain.values()) {
            if (keys.isEmpty() || domain == WarframeOfficialDataDomain.REGION
                || (!domain.itemIndex() && domain != WarframeOfficialDataDomain.ITEM_LOCALIZATION)) {
                continue;
            }
            WarframeOfficialNameIndexDTO index = warframeOfficialLookupService.nameIndex(domain);
            for (String key : keys) {
                if (frameNames.contains(key) && domain != WarframeOfficialDataDomain.WARFRAME)
                    continue;
                for (String identity : index.matches(domain, key)) {
                    WarframeOfficialNameDTO name = index.items().get(identity);
                    if (name != null) {
                        matches.computeIfAbsent(key, ignored -> new ArrayList<>()).add(name);
                    }
                }
            }
        }
        matches.replaceAll(WarframeWorldStateRecordEnrichmentServiceImpl::uniqueItemIdentity);
        Map<WarframeOfficialDataDomain, Set<Long>> ids = new LinkedHashMap<>();
        matches.forEach((key, names) -> {
            if (names.stream().map(WarframeOfficialNameDTO::bkey).distinct().count() != 1) {
                return; // 不从多个同名游戏物品中猜测图标。
            }
            names.forEach(name -> ids.computeIfAbsent(WarframeOfficialDataDomain.fromCode(name.domainCode()),
                ignored -> new LinkedHashSet<>()).add(name.databaseId()));
        });
        Map<WarframeOfficialDataDomain, Map<Long, WarframeOfficialRecordReadDTO>> records =
            new EnumMap<>(WarframeOfficialDataDomain.class);
        ids.forEach((domain, recordIds) -> {
            if (domain != WarframeOfficialDataDomain.OTHER) {
                records.put(domain, warframeOfficialLookupService.recordsByIds(domain, recordIds));
            }
        });
        Map<String, RecordPresentation> presentations = new LinkedHashMap<>();
        Map<String, BigDecimal> fusionPoints = new LinkedHashMap<>();
        matches.forEach((key, names) -> {
            if (names.stream().map(WarframeOfficialNameDTO::bkey).distinct().count() != 1) {
                return;
            }
            for (WarframeOfficialNameDTO name : names) {
                WarframeOfficialRecordReadDTO record =
                    records.getOrDefault(WarframeOfficialDataDomain.fromCode(name.domainCode()), Map.of())
                        .get(name.databaseId());
                if (record == null) {
                    continue;
                }
                // 中文名称不含包内点数，保留同批已采纳的数量，避免由英文名称猜测。
                if (record.data() instanceof OfficialFusionBundlesDTO bundle && bundle.getFusionPoints() != null
                    && bundle.getFusionPoints().signum() > 0)
                    fusionPoints.put(key, bundle.getFusionPoints());
                String image = adoptedIcon(record);
                String description = first(record.description(), record.longDescription());
                if (image != null && image.startsWith("https://")) {
                    presentations.put(key, new RecordPresentation(first(record.localizedName(), record.officialName()),
                        image, description));
                    break;
                }
                String label = first(record.localizedName(), record.officialName());
                if (label != null || (description != null && !CharSequenceUtil.isBlank(description))) {
                    presentations.putIfAbsent(key, new RecordPresentation(label, null, description));
                }
            }
        });
        addRecipeIcons(keys, presentations);
        addUnkeyedRewardIcons(unkeyedItems, assetMappings, presentations);
        Map<String, String> creditBundles = new LinkedHashMap<>();
        for (String key : keys) {
            for (String candidate : WarframeOfficialReferenceKeys.candidates(key)) {
                if (WarframeWorldStateDisplayConstants.isNumericCreditBundle(candidate)) {
                    creditBundles.put(key, candidate);
                    break;
                }
            }
        }
        // 仅在兑换金额或现金匣确实需要配图时，读取受管的官方文本图标目录。
        String creditsIcon = warframeImageResolver != null
            && (requestedCurrencyImages.contains(CREDITS_IMAGE) || !creditBundles.isEmpty())
                ? warframeCommunityCatalogService.imageUrl(assetMappings, CREDITS_IMAGE.role()) : null;
        if (warframeImageResolver != null && !creditBundles.isEmpty()) {
            // 仅给真实存在于已采纳 CREDIT_BUNDLE 表、且本身仍缺图的现金商品补通用图标。
            Map<String, WarframeOfficialRecordReadDTO> bundles = warframeOfficialLookupService
                .records(WarframeOfficialDataDomain.CREDIT_BUNDLE, new LinkedHashSet<>(creditBundles.values()));
            if (bundles != null && creditsIcon != null) {
                creditBundles.forEach((key, candidate) -> {
                    if (!bundles.containsKey(normalize(candidate)))
                        return;
                    RecordPresentation existing = presentations.get(key);
                    if (existing == null || existing.imageUrl() == null)
                        presentations.put(key, new RecordPresentation(existing == null ? null : existing.name(),
                            creditsIcon, existing == null ? null : existing.description()));
                });
            }
        }
        addRelatedItemIcons(keys, assetMappings, presentations);
        addPackageIcons(keys, presentations);
        Map<CurrencyImage, String> currencyIcons = new LinkedHashMap<>();
        requestedCurrencyImages.forEach(image -> {
            String url = image.equals(CREDITS_IMAGE) ? creditsIcon
                : warframeCommunityCatalogService.imageUrl(assetMappings, image.role());
            if (url != null)
                currencyIcons.put(image, url);
        });
        Map<String, String> steamCandidateNames = flashSaleSteamCandidates(originals);
        WarframeWorldStatePriceProjection prices =
            new WarframeWorldStatePriceProjection(creditsIcon, currencyIcons.get(PLATINUM_IMAGE),
                steamCandidateNames.isEmpty() ? Map.of() : warframeSteamPriceService.prices(steamCandidateNames));
        Map<String, String> fissureIcons = new LinkedHashMap<>();
        for (String tier : fissureTiers) {
            String url = warframeCommunityCatalogService.imageUrl(assetMappings, FISSURE_IMAGE_ROLE_PREFIX + tier);
            if (url != null)
                fissureIcons.put(tier, url);
        }
        List<String> omniaRelicIcons =
            fissureTiers.contains(OMNIA_FISSURE_TIER) && !fissureIcons.containsKey(OMNIA_FISSURE_TIER)
                ? approvedOmniaRelicIcons(assetMappings, fissureIcons) : List.of();
        PresentationAssets assets = new PresentationAssets(presentations, matches, fusionPoints, currencyIcons,
            fissureIcons, omniaRelicIcons, prices);
        List<WarframeWorldStateCommandVO> result = new ArrayList<>(displays.size());
        for (int index = 0; index < displays.size(); index++) {
            WarframeWorldStateCommandVO display = displays.get(index);
            Set<String> handledReferenceFields = new LinkedHashSet<>();
            Map<String,
                Object> enriched = decorate(originals.get(index).data(), display.data(), assets, activities, nodes,
                    references, StrUtil.emptyIfNull(text(originals.get(index).data().get("title"))), null, "",
                    handledReferenceFields);
            if ("平原".equals(originals.get(index).data().get("title")) && warframeImageResolver != null) {
                enriched = addCycleImages(enriched, assetMappings);
            }
            List<WarframeWorldStateUnresolvedReferenceDTO> unresolved = display.unresolvedReferences().stream()
                .filter(reference -> !handledReferenceFields.contains(reference.fieldPath())).toList();
            result.add(new WarframeWorldStateCommandVO(display.text(), enriched, unresolved));
        }
        return result;
    }

    /**
     * 从工坊路径或商品说明收集需要核对 Steam 报价的外观。
     *
     * @param originals 仍保留官方物品路径的限时促销投影
     * @return 物品路径到 Steam 目录查询用的英文名
     */
    private Map<String, String> flashSaleSteamCandidates(List<WarframeWorldStateCommandVO> originals) {
        Set<String> keys = new LinkedHashSet<>();
        for (WarframeWorldStateCommandVO original : originals) {
            if (!WarframeFlashSaleConstants.SECTION_TITLE.equals(original.data().get("title"))
                || !(original.data().get("items") instanceof Collection<?> rows))
                continue;
            for (Object row : rows) {
                if (row instanceof Map<?, ?> item && item.get("item") instanceof String key && key.startsWith("/"))
                    keys.add(key);
            }
        }
        if (keys.isEmpty())
            return Map.of();
        Set<String> candidates = new LinkedHashSet<>();
        keys.forEach(key -> candidates.addAll(WarframeOfficialReferenceKeys.candidates(key)));
        Map<String, WarframeOfficialRecordReadDTO> skins =
            warframeOfficialLookupService.records(WarframeOfficialDataDomain.SKIN, candidates);
        Map<String, String> steamCandidateNames = new LinkedHashMap<>();
        for (String key : keys) {
            boolean workshop = WarframeWorldStatePriceProjection.isSteamWorkshopItem(key);
            List<WarframeOfficialRecordReadDTO> matches = WarframeOfficialReferenceKeys.candidates(key).stream()
                .map(candidate -> skins.get(normalize(candidate))).filter(Objects::nonNull).distinct().toList();
            if (matches.size() == 1) {
                WarframeOfficialRecordReadDTO record = matches.getFirst();
                // 署名只限定可匹配的外观范围。金额必须来自 Steam 上唯一对应的商品。
                OfficialSkinDTO skin = record.data() instanceof OfficialSkinDTO data ? data : null;
                if (workshop || isCreatorCredit(record.description()) || (skin != null
                    && (isCreatorCredit(skin.getDescriptionEn()) || isCreatorCredit(skin.getDescriptionZh())))) {
                    String englishName =
                        skin == null ? record.officialName() : first(skin.getNameEn(), record.officialName());
                    steamCandidateNames.put(key, CharSequenceUtil.emptyIfNull(englishName));
                }
            } else if (workshop) {
                steamCandidateNames.put(key, "");
            }
        }
        return Map.copyOf(steamCandidateNames);
    }

    /**
     * 判断{@code CreatorCredit}是否成立。
     *
     * @param description 说明
     * @return {@code CreatorCredit}是否成立
     */
    private static boolean isCreatorCredit(String description) {
        return description != null && CREATOR_CREDIT.matcher(description).find();
    }

    /**
     * 读取{@code Asset}映射集合。
     *
     * @return 按键组织的列表映射
     */
    private Map<WarframeCommunityMappingScope, Map<String, List<String>>> readAssetMappings() {
        try {
            return warframeCommunityCatalogService.mappingTargets();
        } catch (RuntimeException exception) {
            log.warn("World state asset mappings unavailable; retaining official presentation", exception);
            return Map.of();
        }
    }

    /**
     * 添加{@code Unkeyed}奖励{@code Icons}。
     *
     * @param labels {@code labels}
     * @param mappings 映射集合
     * @param presentations {@code presentations}
     */
    private void addUnkeyedRewardIcons(Set<String> labels,
        Map<WarframeCommunityMappingScope, Map<String, List<String>>> mappings,
        Map<String, RecordPresentation> presentations) {
        Map<String, String> targets = new LinkedHashMap<>();
        if (labels.isEmpty())
            return;
        // 无身份的资源先按官方资源域精确查名。只有同名礼包或数量变体才需要受管补充。
        WarframeOfficialNameIndexDTO resources =
            warframeOfficialLookupService.nameIndex(WarframeOfficialDataDomain.RESOURCES);
        labels.forEach(label -> resources.uniqueNameKey(label)
            .or(() -> WarframeCommunityMappingScope.REWARD_IDENTITY.target(mappings, label))
            .ifPresent(target -> targets.put(label, target)));
        if (targets.isEmpty())
            return;
        Set<String> keys = new LinkedHashSet<>(targets.values());
        for (WarframeOfficialDataDomain domain : UNKEYED_REWARD_DOMAINS) {
            Map<String, WarframeOfficialRecordReadDTO> records = warframeOfficialLookupService.records(domain, keys);
            targets.forEach((label, target) -> {
                WarframeOfficialRecordReadDTO record = records.get(normalize(target));
                String icon = record == null ? null : adoptedIcon(record);
                if (StrUtil.isNotBlank(icon))
                    presentations.putIfAbsent(label, new RecordPresentation(label, icon, null));
            });
        }
    }

    /**
     * 添加关联条目{@code Icons}。
     *
     * @param keys 键集合
     * @param mappings 映射集合
     * @param presentations {@code presentations}
     */
    private void addRelatedItemIcons(Set<String> keys,
        Map<WarframeCommunityMappingScope, Map<String, List<String>>> mappings,
        Map<String, RecordPresentation> presentations) {
        Map<String, String> targets = new LinkedHashMap<>();
        for (String key : keys) {
            RecordPresentation presentation = presentations.get(key);
            if (key.startsWith("/") && (presentation == null || StrUtil.isBlank(presentation.imageUrl()))) {
                String canonical = WarframeOfficialReferenceKeys.candidates(key).getLast();
                WarframeCommunityMappingScope.ITEM_ICON.target(mappings, canonical)
                    .ifPresent(target -> targets.put(key, target));
            }
        }
        if (targets.isEmpty())
            return;
        Map<String, WarframeOfficialRecordReadDTO> records = warframeOfficialLookupService
            .records(WarframeOfficialDataDomain.ITEM_LOCALIZATION, new LinkedHashSet<>(targets.values()));
        targets.forEach((key, target) -> {
            WarframeOfficialRecordReadDTO record = records.get(normalize(target));
            String icon = record == null ? null : adoptedIcon(record);
            if (StrUtil.isNotBlank(icon)) {
                RecordPresentation original = presentations.get(key);
                presentations.put(key, new RecordPresentation(original == null ? null : original.name(), icon,
                    original == null ? null : original.description()));
            }
        });
    }

    /** 蓝图缺图时沿已采纳配方的产物身份补图，蓝图仍保留原业务身份和名称。 */
    private void addRecipeIcons(Set<String> keys, Map<String, RecordPresentation> presentations) {
        Map<String, String> recipeKeys = new LinkedHashMap<>();
        for (String key : keys) {
            RecordPresentation existing = presentations.get(key);
            if (existing != null && existing.imageUrl() != null)
                continue;
            if (key.startsWith("/"))
                recipeKeys.put(key, WarframeOfficialReferenceKeys.candidates(key).getLast());
        }
        if (recipeKeys.isEmpty())
            return;
        Map<String, WarframeOfficialRecordReadDTO> recipes = warframeOfficialLookupService
            .records(WarframeOfficialDataDomain.RECIPE, new LinkedHashSet<>(recipeKeys.values()));
        Map<String, String> products = new LinkedHashMap<>();
        recipeKeys.forEach((key, recipeKey) -> {
            WarframeOfficialRecordReadDTO warframeOfficialRecordRead = recipes.get(normalize(recipeKey));
            if (warframeOfficialRecordRead == null
                || !(warframeOfficialRecordRead.data() instanceof OfficialRecipeDTO recipe))
                return;
            RecordPresentation existing = presentations.get(key);
            String icon = adoptedIcon(warframeOfficialRecordRead);
            if (icon == null && StrUtil.startWith(recipe.getResultItemIconUrl(), "https://"))
                icon = recipe.getResultItemIconUrl();
            String name = first(existing == null ? null : existing.name(), warframeOfficialRecordRead.localizedName(),
                warframeOfficialRecordRead.officialName());
            presentations.put(key,
                new RecordPresentation(name, icon, existing == null ? null : existing.description()));
            String product = first(recipe.getResultItemUniqueName(), recipe.getResultType());
            if (icon == null && StrUtil.startWith(product, "/"))
                products.put(key, WarframeOfficialReferenceKeys.candidates(product).getLast());
        });
        if (products.isEmpty())
            return;
        Map<String, WarframeOfficialRecordReadDTO> records = warframeOfficialLookupService
            .records(WarframeOfficialDataDomain.ITEM_LOCALIZATION, new LinkedHashSet<>(products.values()));
        products.forEach((key, product) -> {
            WarframeOfficialRecordReadDTO row = records.get(normalize(product));
            String icon = row == null ? null : adoptedIcon(row);
            if (icon != null) {
                RecordPresentation original = presentations.get(key);
                presentations.put(key, new RecordPresentation(original.name(), icon, original.description()));
            }
        });
    }

    /** 包封面缺失时，仅使用官方组成物品图标生成展示图层。随机包图层不代表当轮抽取结果。 */
    private void addPackageIcons(Set<String> keys, Map<String, RecordPresentation> presentations) {
        Map<String, List<String>> packageKeys = new LinkedHashMap<>();
        for (String key : keys) {
            RecordPresentation current = presentations.get(key);
            if (key.startsWith("/") && (current == null || current.imageUrl() == null))
                packageKeys.put(key, WarframeOfficialReferenceKeys.candidates(key).reversed());
        }
        if (packageKeys.isEmpty())
            return;
        List<String> candidates = packageKeys.values().stream().flatMap(Collection::stream).distinct().toList();
        Map<String, WarframeOfficialRecordReadDTO> packs =
            warframeOfficialLookupService.records(WarframeOfficialDataDomain.REWARD_PACK, candidates);
        Map<String, WarframeOfficialRecordReadDTO> bundles =
            warframeOfficialLookupService.records(WarframeOfficialDataDomain.BUNDLE, candidates);
        packageKeys.forEach((key, identities) -> {
            WarframeOfficialRecordReadDTO row = identities.stream().map(id -> packs.get(normalize(id)))
                .filter(Objects::nonNull).findFirst().orElseGet(() -> identities.stream()
                    .map(id -> bundles.get(normalize(id))).filter(Objects::nonNull).findFirst().orElse(null));
            if (row == null)
                return;
            RecordPresentation current = presentations.get(key);
            String name = first(current == null ? null : current.name(), row.localizedName(), row.officialName());
            String description = first(current == null ? null : current.description(), row.description());
            String image = adoptedIcon(row);
            List<String> layers = List.of();
            if (image == null) {
                boolean relicPack =
                    identities.stream().anyMatch(WarframeWorldStateDisplayConstants.RELIC_PACK_KEYS::contains);
                List<String> icons = componentIcons(row, relicPack).filter(url -> StrUtil.startWith(url, "https://"))
                    .distinct().limit(2).toList();
                if (!icons.isEmpty()) {
                    image = icons.getFirst();
                    layers = List.of(image, icons.getLast());
                }
            }
            presentations.put(key, new RecordPresentation(name, image, description, layers));
        });
    }

    /**
     * 返回组件{@code Icons}。
     *
     * @param row 当前操作使用的Warframe官方记录读取
     * @param relicPack 遗物{@code Pack}
     * @return 供调用方继续遍历的结果流
     */
    private static Stream<String> componentIcons(WarframeOfficialRecordReadDTO row, boolean relicPack) {
        return switch (row.data()) {
            case OfficialRewardPackDTO pack when pack.getComponents() != null -> pack.getComponents().stream().flatMap(
                component -> component == null || component.getItemReferences() == null ? Stream.empty() : component
                    .getItemReferences().stream().filter(Objects::nonNull)
                    .filter(ref -> matchesComponent(component.getItem(), ref.getUniqueName()))
                    .filter(ref -> !relicPack
                        || StrUtil.startWith(ref.getUniqueName(), WarframeWorldStateDisplayConstants.RELIC_ITEM_PREFIX))
                    .map(OfficialRewardPackDTO.ComponentsItemReferencesDTO::getIconUrl));
            case OfficialBundleDTO bundle when bundle.getComponents() != null -> bundle.getComponents().stream()
                .flatMap(component -> component == null || component.getItemReferences() == null ? Stream.empty()
                    : component.getItemReferences().stream().filter(Objects::nonNull)
                        .filter(ref -> matchesComponent(component.getTypeName(), ref.getUniqueName()))
                        .map(OfficialBundleDTO.ComponentsItemReferencesDTO::getIconUrl));
            case null, default -> Stream.empty();
        };
    }

    /**
     * 判断是否匹配组件。
     *
     * @param item 条目
     * @param reference 引用
     * @return 是否匹配组件
     */
    private static boolean matchesComponent(String item, String reference) {
        return WarframeOfficialReferenceKeys.candidates(item).stream().anyMatch(key -> key.equalsIgnoreCase(reference));
    }

    /**
     * 收集货币图片集合。
     *
     * @param value 本次操作接收的值
     * @param images 图片集合
     */
    private static void collectCurrencyImages(Object value, Set<CurrencyImage> images) {
        if (value instanceof Map<?, ?> map) {
            CURRENCY_IMAGES.forEach((amountField, image) -> {
                if (hasCurrencyAmount(map, amountField))
                    images.add(image);
            });
            map.values().forEach(child -> collectCurrencyImages(child, images));
        } else if (value instanceof Collection<?> collection) {
            collection.forEach(child -> collectCurrencyImages(child, images));
        }
    }

    /**
     * 判断是否存在货币数量。
     *
     * @param row 数据行
     * @param field 字段
     * @return 是否存在货币数量
     */
    private static boolean hasCurrencyAmount(Map<?, ?> row, String field) {
        return row.get(field) instanceof Number amount && amount.doubleValue() > 0;
    }

    /** 无独立全能图标时，使用完整的四个兼容遗物纪元图标组合。 */
    private List<String> approvedOmniaRelicIcons(Map<WarframeCommunityMappingScope, Map<String, List<String>>> mappings,
        Map<String, String> fissureIcons) {
        List<String> relicIcons = OMNIA_COMPATIBLE_RELIC_TIERS.stream()
            .map(tier -> fissureIcons.containsKey(tier) ? fissureIcons.get(tier)
                : warframeCommunityCatalogService.imageUrl(mappings, FISSURE_IMAGE_ROLE_PREFIX + tier))
            .filter(url -> url != null).toList();
        return relicIcons.size() == OMNIA_COMPATIBLE_RELIC_TIERS.size() ? relicIcons : List.of();
    }

    /** 以命令编码读取标题配图，复用世界状态的受管素材目录。 */
    @Override
    public String commandImage(String commandCode) {
        return warframeCommunityCatalogService.imageUrl(readAssetMappings(), COMMAND_IMAGE_ROLE_PREFIX + commandCode);
    }

    /** {@inheritDoc} 复用官方资料按业务键的本地缓存，一张排期只读取一次。 */
    @Override
    public String vitusEssenceImage() {
        WarframeOfficialRecordReadDTO resource =
            warframeOfficialLookupService.records(WarframeOfficialDataDomain.RESOURCES, List.of(VITUS_ESSENCE_KEY))
                .get(normalize(VITUS_ESSENCE_KEY));
        return resource == null ? null : adoptedIcon(resource);
    }

    /** @param faction 官方星图阵营名称或语言键；@return 语言字典中的完整引用。 */
    private static String factionLanguageKey(String faction) {
        if (!StrUtil.startWith(faction, LANGUAGE_ROOT))
            return null;
        // 当前星图仍在 Game 目录引用阵营语言键，实际条目收在官方语言表的 Factions 目录。
        return faction.startsWith(STAR_CHART_FACTION_KEY_PREFIX)
            ? FACTION_LANGUAGE_KEY_PREFIX + faction.substring(STAR_CHART_FACTION_KEY_PREFIX.length()) : faction;
    }

    /** 收集投影中的原始裂隙纪元，按纪元解析素材，避免同场次重复查找。 */
    private static Set<String> fissureTiers(List<WarframeWorldStateCommandVO> outputs) {
        Set<String> tiers = new LinkedHashSet<>();
        for (WarframeWorldStateCommandVO output : outputs) {
            if (!(output.data().get("items") instanceof List<?> items))
                continue;
            for (Object item : items) {
                if (item instanceof Map<?, ?> row && row.get("tierKey") instanceof String tier)
                    tiers.add(tier);
            }
        }
        return tiers;
    }

    /**
     * 从已采纳官方图片表按路径解析各平原景观，不固定写死内容哈希。
     *
     * @param data 平原动态状态展示副本。
     * @param mappings 查库获得的周期图片身份。
     * @return 附带能够核实的图片地址的展示副本。
     */
    private Map<String, Object> addCycleImages(Map<String, Object> data,
        Map<WarframeCommunityMappingScope, Map<String, List<String>>> mappings) {
        Map<String, Object> result = new LinkedHashMap<>(data);
        if (!(data.get("items") instanceof List<?> entries))
            return result;
        List<Object> items = new ArrayList<>(entries.size());
        for (Object entry : entries) {
            if (!(entry instanceof Map<?, ?> source)) {
                items.add(entry);
                continue;
            }
            Map<String, Object> item = toStringKeys(source);
            if (item.get("cycleKey") instanceof String key) {
                String image = warframeCommunityCatalogService.imageUrl(mappings, key);
                if (image != null)
                    item.put("imageUrl", image);
            }
            items.add(Collections.unmodifiableMap(item));
        }
        result.put("items", List.copyOf(items));
        return Collections.unmodifiableMap(result);
    }

    /**
     * 同一物品的商店路径与游戏路径并存时，优先选已采纳的规范游戏路径。 只按完整身份匹配，不把相似英文名误认为同一物品。
     *
     * @param reference 原始物品引用。
     * @param matches 官方名称索引命中的候选。
     * @return 唯一完整身份对应的各官方记录，歧义时为空。
     */
    private static List<WarframeOfficialNameDTO> uniqueItemIdentity(String reference,
        List<WarframeOfficialNameDTO> matches) {
        List<String> candidates = WarframeOfficialReferenceKeys.candidates(reference);
        for (int index = candidates.size() - 1; index >= 0; index--) {
            String key = candidates.get(index);
            List<WarframeOfficialNameDTO> exact =
                matches.stream().filter(name -> key.equalsIgnoreCase(name.bkey())).toList();
            if (!exact.isEmpty())
                return exact;
        }
        return matches.stream().map(WarframeOfficialNameDTO::bkey).distinct().count() == 1 ? matches : List.of();
    }

    /**
     * 收集没有游戏路径的奖励名称，只用于与已入库的明确身份核对。
     *
     * @param value 原始展示字段。
     * @param names 收集到的非路径奖励名称。
     */
    private static void collectUnkeyedItems(Object value, Set<String> names) {
        if (value instanceof Map<?, ?> map) {
            if (map.get("itemKey") == null && map.get("count") != null && map.get("displayName") instanceof String label
                && !CharSequenceUtil.isBlank(label))
                names.add(label);
            map.forEach((key, child) -> {
                if (ITEM_FIELDS.contains(String.valueOf(key)) && child instanceof String text
                    && !CharSequenceUtil.isBlank(text) && !text.startsWith("/"))
                    names.add(text);
                collectUnkeyedItems(child, names);
            });
        } else if (value instanceof Collection<?> collection) {
            collection.forEach(child -> collectUnkeyedItems(child, names));
        }
    }

    /**
     * 优先使用物品自身的已采纳图标；缺少公开 URL 时仅从已采纳 IMAGE 表解析其图标路径。
     *
     * @param record 已采纳的官方物品记录。
     * @return HTTPS 图标地址，不存在时为空。
     */
    private String adoptedIcon(WarframeOfficialRecordReadDTO record) {
        String icon = WarframeOfficialValues.iconUrl(record.data());
        if (icon != null && icon.startsWith("https://"))
            return icon;
        if (warframeImageResolver == null)
            return null;
        icon = warframeImageResolver.resolve(WarframeOfficialValues.icon(record.data()), null);
        return icon != null && icon.startsWith("https://") ? icon : null;
    }

    /**
     * 从一次快照的原始投影中收集有明确路径的物品引用。
     *
     * @param value 当前业务字段或嵌套集合。
     * @param keys 去重后的物品路径。
     */
    private static void collect(Object value, Set<String> keys) {
        if (value instanceof Map<?, ?> map) {
            if (map.containsKey("imageUrl") && text(map.get("imageUrl")) == null && text(map.get("itemKey")) == null
                && text(map.get("displayName")) != null)
                keys.add(text(map.get("displayName")));
            map.forEach((key, child) -> {
                if (ITEM_FIELDS.contains(String.valueOf(key)) && child instanceof String text && text.startsWith("/")) {
                    keys.add(text);
                }
                collect(child, keys);
            });
        } else if (value instanceof Collection<?> collection) {
            collection.forEach(child -> collect(child, keys));
        }
    }

    /**
     * 从原始投影收集官方静态业务键；类型和派系优先读取原始代码而非展示译名。
     *
     * @param value 可能嵌套的原始世界状态。
     * @param keys 按官方数据集组织的去重键。
     */
    private static void collectReferences(Object value, Map<WarframeOfficialDataDomain, Set<String>> keys) {
        if (value instanceof Map<?, ?> map) {
            STATIC_REFERENCES.forEach((field, domain) -> {
                String key = text(map.get(field + "Key"));
                if (key == null)
                    key = text(map.get(field));
                if (key != null)
                    keys.computeIfAbsent(domain, ignored -> new LinkedHashSet<>()).add(key);
            });
            map.values().forEach(child -> collectReferences(child, keys));
        } else if (value instanceof Collection<?> children) {
            children.forEach(child -> collectReferences(child, keys));
        }
    }

    /**
     * 只收集电波区域的原始挑战路径，不把沉沦之地的同名挑战误识为夜波。
     *
     * @param value 当前电波展示树。
     * @param keys 当前请求的官方夜波定义键。
     */
    private static void collectNightwave(Object value, Set<String> keys) {
        if (value instanceof Map<?, ?> map) {
            if (map.get("challenge") instanceof String key && key.startsWith("/"))
                keys.add(NIGHTWAVE_PREFIX + key);
            map.values().forEach(child -> collectNightwave(child, keys));
        } else if (value instanceof Collection<?> children) {
            children.forEach(child -> collectNightwave(child, keys));
        }
    }

    /**
     * 使用原始身份在展示副本上补齐图片与说明，原始内容不变。
     *
     * @param original 翻译前的字段。
     * @param display 名称解析后的字段。
     * @param assets 已核实的物品及通用货币图片。
     * @param activities 已采纳的科研和下降条件说明。
     * @param nodes 与动态节点同键的官方星图记录。
     * @param references 按数据集和原始代码确定的静态业务引用。
     * @param section 当前业务分区。
     * @param inheritedType 上层科研类型，用于定位变体定义。
     * @param path 当前记录在投影中的路径。
     * @param handledReferenceFields 本轮已解析或已由所属资料域诊断的字段，用于淘汰通用解析的旧诊断。
     * @return 不可变的展示字段副本。
     */
    private static Map<String, Object> decorate(Map<String, Object> original, Map<String, Object> display,
        PresentationAssets assets, WarframeWorldStateActivityProjection activities,
        Map<String, WarframeOfficialRecordReadDTO> nodes,
        Map<WarframeOfficialDataDomain, Map<String, WarframeOfficialRecordReadDTO>> references, String section,
        String inheritedType, String path, Set<String> handledReferenceFields) {
        Map<String, Object> copy = new LinkedHashMap<>();
        String type = WarframeWorldStateActivityProjection.conquestTypeKey(original);
        String researchType = type == null ? inheritedType : type;
        for (Entry<String, Object> field : display.entrySet()) {
            String fieldPath = path.isEmpty() ? field.getKey() : path + "." + field.getKey();
            copy.put(field.getKey(), decorateValue(original.get(field.getKey()), field.getValue(), assets, activities,
                nodes, references, section, researchType, fieldPath, handledReferenceFields));
        }
        for (String key : ITEM_FIELDS) {
            Object identity =
                "itemKey".equals(key) && copy.get(key) instanceof String pathKey && pathKey.startsWith("/")
                    ? copy.get(key) : original.get(key);
            if (identity instanceof String reference) {
                // 复用已经按业务身份消歧的匹配结果。翻译可能先提供图标，不能据此推断商品目录。
                if (TRADER_TITLE.equals(section) && "item".equals(key)) {
                    List<String> domains = assets.itemsByReference().getOrDefault(reference, List.of()).stream()
                        .map(WarframeOfficialNameDTO::domainCode)
                        .filter(domain -> !WarframeOfficialDataDomain.ITEM_LOCALIZATION.domainCode().equals(domain))
                        .distinct().toList();
                    if (domains.size() == 1)
                        copy.put(WarframeWorldStateDisplayConstants.TRADER_ITEM_DOMAIN, domains.getFirst());
                }
                RecordPresentation record = assets.items().get(reference);
                if (record == null) {
                    continue;
                }
                if (!"itemKey".equals(key) && record.name() != null && Objects.equals(copy.get(key), reference)
                    && !Objects.equals(record.name(), reference))
                    copy.put(key, record.name());
                if ("itemKey".equals(key) && record.name() != null
                    && Objects.equals(copy.get("displayName"), reference))
                    copy.put("displayName", record.name());
                if ((("1999日历".equals(section) && "item".equals(key))
                    || ("钢铁奖励".equals(section) && "itemKey".equals(key)))
                    && assets.fusionPoints().containsKey(reference))
                    copy.put("fusionPoints", assets.fusionPoints().get(reference));
                if (record.imageUrl() != null && (copy.get("imageUrl") == null || "".equals(copy.get("imageUrl")))) {
                    copy.put("imageUrl", record.imageUrl());
                    if (!record.imageLayers().isEmpty())
                        copy.put("imageLayers", record.imageLayers());
                }
                if (record.description() != null && !CharSequenceUtil.isBlank(record.description())
                    && (copy.get("description") == null || "".equals(copy.get("description")))) {
                    copy.put("description", record.description());
                }
            }
        }
        if (original.get("tierKey") instanceof String tier) {
            WarframeOfficialRecordReadDTO record =
                references.getOrDefault(WarframeOfficialDataDomain.FISSURE_MODIFIER, Map.of()).get(normalize(tier));
            if (record != null && record.data() instanceof OfficialFissureModifierDTO modifier
                && hasChinese(modifier.getNameZh())) {
                copy.put("tier", modifier.getNameZh());
                handledReferenceFields.add(path + ".tier");
            }
            putIfAbsent(copy, "tierImageUrl", assets.fissureIcons().get(tier));
            if (OMNIA_FISSURE_TIER.equals(tier) && !assets.omniaRelicIcons().isEmpty())
                copy.putIfAbsent("tierCompositeImageUrls", assets.omniaRelicIcons());
        }
        if (!assets.currencyIcons().isEmpty()) {
            CURRENCY_IMAGES.forEach((amountField, image) -> {
                if (hasCurrencyAmount(copy, amountField))
                    putIfAbsent(copy, image.outputField(), assets.currencyIcons().get(image));
            });
        }
        // 奖励表以 displayName 保存无物品路径的货币名称，不能把同名但有路径的物品替换掉。
        if (text(copy.get("imageUrl")) == null && text(original.get("itemKey")) == null
            && copy.get("displayName") instanceof String label) {
            RecordPresentation record = assets.items().get(label);
            if (record != null && record.imageUrl() != null)
                copy.put("imageUrl", record.imageUrl());
        }
        STATIC_REFERENCES.forEach((field, domain) -> {
            String reference = text(original.get(field + "Key"));
            if (reference == null)
                reference = text(original.get(field));
            WarframeOfficialRecordReadDTO record = references.getOrDefault(domain, Map.of()).get(normalize(reference));
            if (record == null)
                return;
            // 阵营等记录的名称可能仍是语言路径，不能覆盖代码簿已解析的可读译名。
            String name =
                isReadableDisplayName(record.localizedName()) ? record.localizedName() : record.officialName();
            String currentName = text(copy.get(field));
            if (isReadableDisplayName(name)
                && (!isReadableDisplayName(currentName) || (hasChinese(name) && !hasChinese(currentName))))
                copy.put(field, name);
            String description = first(record.description(), record.longDescription());
            putIfAbsent(copy, field + "Description", description);
            if ("syndicate".equals(field) || "boss".equals(field))
                putIfAbsent(copy, "description", description);
            String image = WarframeOfficialValues.iconUrl(record.data());
            if (image != null && image.startsWith("https://"))
                putIfAbsent(copy, "imageUrl", image);
            if ("boss".equals(field) && record.data() instanceof OfficialBossDTO boss
                && boss.getShardCategoryVariants() != null) {
                // 官方只给候选类型，不推断特定玩家本周获得的源力石或融造结果。
                List<Map<String, Object>> variants = boss.getShardCategoryVariants().stream()
                    .filter(variant -> first(variant.getNameZh(), variant.getNameEn()) != null)
                    .map(variant -> Map.<String, Object>of("name", first(variant.getNameZh(), variant.getNameEn()),
                        "tauforged", BooleanUtil.isTrue(variant.getTauforged())))
                    .toList();
                if (!variants.isEmpty()) {
                    copy.putIfAbsent("possibleShardVariants", variants);
                    copy.putIfAbsent("shardSelectionStatus", SHARD_SELECTION_NOTE);
                }
            }
        });
        if ("新闻".equals(section) && original.get("title") instanceof String title && title.startsWith(LANGUAGE_ROOT)) {
            WarframeOfficialRecordReadDTO row =
                references.getOrDefault(WarframeOfficialDataDomain.LANGUAGE_STRING, Map.of()).get(normalize(title));
            if (row != null && row.data() instanceof OfficialLanguageStringDTO language
                && hasChinese(language.getZhText()))
                copy.put("title", language.getZhText());
        }
        if (NIGHTWAVE_TITLES.contains(section) && original.get("challenge") instanceof String challenge) {
            WarframeOfficialRecordReadDTO row = references.getOrDefault(WarframeOfficialDataDomain.NIGHTWAVE, Map.of())
                .get(normalize(NIGHTWAVE_PREFIX + challenge));
            if (row != null && row.data() instanceof OfficialNightwaveDTO nightwave) {
                String name =
                    first(nightwave.getNameZh(), row.localizedName(), nightwave.getNameEn(), row.officialName());
                if (name != null && !hasChinese(text(copy.get("title"))))
                    copy.put("title", name);
                String description =
                    first(nightwave.getDescriptionZh(), row.description(), nightwave.getDescriptionEn());
                if (description != null && !hasChinese(text(copy.get("description")))) {
                    if (nightwave.getRequired() != null)
                        description = description.replace("|COUNT|",
                            nightwave.getRequired().stripTrailingZeros().toPlainString());
                    copy.put("description", description);
                }
                putIfAbsent(copy, "tip", first(nightwave.getTipZh(), nightwave.getTipEn()));
                if (nightwave.getRequired() != null && copy.get("requiredCount") == null)
                    copy.put("requiredCount", nightwave.getRequired());
                String icon = nightwave.getIconUrl();
                if (icon != null && icon.startsWith("https://"))
                    putIfAbsent(copy, "imageUrl", icon);
            }
        }
        assets.prices().decorate(copy, section, original.get("item"));
        activities.decorate(original, copy, section, type, researchType, path, handledReferenceFields);
        if (original.get("node") instanceof String node) {
            WarframeOfficialRecordReadDTO record = nodes.get(normalize(node));
            if (record != null && record.data() instanceof OfficialRegionDTO region) {
                putIfAbsent(copy, "systemName", first(region.getZhSystemName(), region.getSystemName()));
                // 星图基础等级独立展示，避免把普通节点等级用作特殊模式的实际敌人等级。
                if (region.getMinEnemyLevel() != null && region.getMinEnemyLevel().signum() > 0
                    && region.getMaxEnemyLevel() != null
                    && region.getMaxEnemyLevel().compareTo(region.getMinEnemyLevel()) >= 0) {
                    String minimum = region.getMinEnemyLevel().stripTrailingZeros().toPlainString();
                    String maximum = region.getMaxEnemyLevel().stripTrailingZeros().toPlainString();
                    putIfAbsent(copy, "nodeLevel", minimum.equals(maximum) ? minimum : minimum + "–" + maximum);
                }
                if (SYNDICATE_MISSIONS_TITLE.equals(section)) {
                    String name = first(region.getZhName(), region.getNameEn(), region.getName());
                    if (name != null) {
                        copy.put("node", name);
                        handledReferenceFields.add(path + ".node");
                    }
                    putIfAbsent(copy, "baseMissionType",
                        first(region.getMissionTypeNameZh(), region.getMissionTypeName(), region.getMissionType()));
                }
                // 星图是基础语境，不覆盖动态任务类型与当前裂隙实际任务。
                if (text(original.get("missionType")) == null) {
                    String baseMissionType =
                        first(region.getMissionNameZh(), region.getMissionTypeNameZh(), region.getMissionTypeName());
                    putIfAbsent(copy, "baseMissionType", baseMissionType);
                    // 虚空风暴只给节点时，从星图读取具体玩法，保留上游提供的实际任务类型。
                    if (Boolean.TRUE.equals(original.get("voidStorm")))
                        putIfAbsent(copy, "missionType", baseMissionType);
                }
                if (original.get("faction") == null) {
                    String faction = first(region.getFactionNameZh(), region.getFactionName());
                    String key = factionLanguageKey(faction);
                    if (key != null) {
                        WarframeOfficialRecordReadDTO language = references
                            .getOrDefault(WarframeOfficialDataDomain.LANGUAGE_STRING, Map.of()).get(normalize(key));
                        if (language != null && language.data() instanceof OfficialLanguageStringDTO translation)
                            faction = first(translation.getZhText(), translation.getText(), faction);
                    }
                    putIfAbsent(copy, "baseFaction", faction);
                }
            }
        }
        return Collections.unmodifiableMap(copy);
    }

    /**
     * 沿相同字段与列表顺序遍历原始值和展示值。
     *
     * @param original 原始字段值。
     * @param display 已解析的字段值。
     * @param assets 已核实的物品及通用货币图片。
     * @param activities 当前查得的科研与下降条件定义。
     * @param nodes 当前查得的星图节点。
     * @param references 按源代码查得的静态业务定义。
     * @param section 当前业务分区。
     * @param researchType 上层科研类型。
     * @param path 当前值在投影中的路径。
     * @param handledReferenceFields 本轮已解析或已由所属资料域诊断的字段。
     * @return 当前字段的展示副本。
     */
    private static Object decorateValue(Object original, Object display, PresentationAssets assets,
        WarframeWorldStateActivityProjection activities, Map<String, WarframeOfficialRecordReadDTO> nodes,
        Map<WarframeOfficialDataDomain, Map<String, WarframeOfficialRecordReadDTO>> references, String section,
        String researchType, String path, Set<String> handledReferenceFields) {
        // 仅展示投影新增的字段以自身作为身份；否则无法补齐后加的赏金阶段奖励。
        if (original == null && (display instanceof Map<?, ?> || display instanceof List<?>))
            original = display;
        if (original instanceof Map<?, ?> originalMap && display instanceof Map<?, ?> displayMap) {
            return decorate(toStringKeys(originalMap), toStringKeys(displayMap), assets, activities, nodes, references,
                section, researchType, path, handledReferenceFields);
        }
        if (original instanceof List<?> originalList && display instanceof List<?> displayList) {
            List<Object> result = new ArrayList<>(displayList.size());
            for (int index = 0; index < displayList.size(); index++) {
                result.add(decorateValue(index < originalList.size() ? originalList.get(index) : null,
                    displayList.get(index), assets, activities, nodes, references, section, researchType,
                    path + "[" + index + "]", handledReferenceFields));
            }
            return Collections.unmodifiableList(result);
        }
        return display;
    }

    /**
     * 收集本次快照引用的星图节点，使用数据库中已采纳的静态记录。
     *
     * @param value 原始投影值。
     * @param nodes 节点键集合。
     */
    private static void collectNodes(Object value, Set<String> nodes) {
        if (value instanceof Map<?, ?> map) {
            if (map.get("node") instanceof String node && !CharSequenceUtil.isBlank(node))
                nodes.add(node);
            map.values().forEach(child -> collectNodes(child, nodes));
        } else if (value instanceof Collection<?> list) {
            list.forEach(child -> collectNodes(child, nodes));
        }
    }

    /** 金额字段对应的社区配图角色与展示字段。 */
    private record CurrencyImage(String role, String outputField) {
    }

    private record PresentationAssets(Map<String, RecordPresentation> items,
        Map<String, List<WarframeOfficialNameDTO>> itemsByReference, Map<String, BigDecimal> fusionPoints,
        Map<CurrencyImage, String> currencyIcons, Map<String, String> fissureIcons, List<String> omniaRelicIcons,
        WarframeWorldStatePriceProjection prices) {
    }

    private record RecordPresentation(String name, String imageUrl, String description, List<String> imageLayers) {
        /**
         * 初始化记录呈现持有的状态与依赖。
         *
         * @param name 用于查找或展示的名称
         * @param imageUrl 图像URL
         * @param description 说明
         */
        private RecordPresentation(String name, String imageUrl, String description) {
            this(name, imageUrl, description, List.of());
        }
    }

}
