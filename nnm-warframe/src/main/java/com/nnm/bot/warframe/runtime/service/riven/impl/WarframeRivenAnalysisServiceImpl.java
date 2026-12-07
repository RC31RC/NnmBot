package com.nnm.bot.warframe.runtime.service.riven.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.text.CharSequenceUtil;
import cn.hutool.core.util.BooleanUtil;
import cn.hutool.core.util.StrUtil;
import com.nnm.bot.common.ocr.OcrTextResult;
import com.nnm.bot.common.ocr.OcrProfile;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityRecordDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeItemDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeItemResolutionDTO;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeCommunityCatalogService;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeItemResolverService;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenAttributeDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenFamilyDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenWeaponDTO;
import com.nnm.bot.warframe.persistent.official.service.upgrades.WarframeRivenAttributeService;
import com.nnm.bot.warframe.persistent.official.service.upgrades.WarframeRivenWeaponService;
import com.nnm.bot.warframe.runtime.pojo.query.riven.WarframeRivenInsightsQuery;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenAnalysisVO.AttributeVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenAnalysisVO.LineAnalysisVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenAnalysisVO.ReferenceRangeVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenAnalysisVO.TrendVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenAnalysisVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenReferencesVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO.WeaponVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO;
import com.nnm.bot.warframe.runtime.service.riven.WarframeRivenAnalysisService;
import com.nnm.bot.warframe.runtime.service.riven.WarframeRivenInsightsService;
import jakarta.annotation.Resource;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** 紫卡 OCR 业务解析；正式属性来自官方定义，人工别名与组合来自白名单。 */
@Service
@Slf4j
public class WarframeRivenAnalysisServiceImpl implements WarframeRivenAnalysisService {

    private static final int COMPLETE_CARD = 100;
    /** 手机竖图复读时保留靠下的 64% 画面，包括卡名及段位。 */
    private static final double PHOTO_CROP_START = .36;
    /** 卡片升级等级，与使用紫卡所需的段位无关。 */
    private static final Pattern CARD_RANK_PATTERN =
        Pattern.compile("(?i)(?<![a-z])(?:card\\s*rank|rank|卡片等级|等级)" + "\\s*[:#-]?\\s*(\\d{1,2})(?!\\d)");
    /** 使用要求；先屏蔽此标记，避免 Mastery Rank 被当成卡片 Rank。 */
    private static final Pattern MASTERY_RANK_PATTERN =
        Pattern.compile("(?i)(?<![a-z])(?:mastery(?:\\s*rank)?|mr|段位(?:需求)?|等级需求)" + "\\s*[:#-]?\\s*(\\d{1,2})(?!\\d)");
    /** OCR 可在符号后插入水平空白；符号、数值及单位仍是同一行内的证据。 */
    private static final Pattern NUMBER_PATTERN =
        Pattern.compile("(?i)([x\u00d7]\\s*)?((?:[+-]\\h*)?\\d+(?:[.,]\\d+)?)\\s*"
            + "(%|seconds?\\b|secs?\\b|s\\b|秒|meters?\\b|m\\b|米|[x\u00d7])?");
    private static final Pattern ATTRIBUTE_GAP = Pattern.compile("[\\s:=()\\[\\]]*");
    // OCR 会把卡面的冰冻图标识别成雪花或星号。
    private static final Pattern COLD_DAMAGE_ICON = Pattern.compile("[❄*\uFE0E\uFE0F]");
    /** 冲击图标在低分辨率截图中可能被识别为「入」，只在百分比与冲击词条之间清理。 */
    private static final Pattern OCR_IMPACT_ICON = Pattern.compile("(?<=%)\\s*入\\s*(?=冲击伤害)");
    private static final String FIRE_RATE_CODE = "fire_rate_/_attack_speed";
    private static final String FIRE_RATE_LABEL = "射速";
    private static final Pattern CARD_VALUE_SIGN = Pattern.compile("([+-])\\s*(?:[0-9.,]+\\s*%)?\\s*$");
    private static final String CARD_SUFFIX_START = "(?i)(?<=[\\p{IsHan}\\s])[a-z]{2,}[-‐‑–−]";
    /** OCR 可能把连字符词缀粘在武器名后面，也可能在连字符处换行。 */
    private static final Pattern CARD_SUFFIX = Pattern.compile(CARD_SUFFIX_START + "\\h*[a-z]{2,}$");
    /** 词缀断在连字符后且下一行漏识别时仍能读取中文武器前缀。 */
    private static final Pattern INCOMPLETE_CARD_SUFFIX = Pattern.compile("(?i)(?<=[\\p{IsHan}])\\h*[a-z]{2,}[-‐‑–−]$");
    private static final Pattern WRAPPED_CARD_SUFFIX = Pattern.compile(CARD_SUFFIX_START + "\\n[a-z]{2,}$");
    /** 两条正面属性的词缀可能连成一词，OCR 也可能省略它和中文武器名之间的空格。 */
    private static final Pattern COMPACT_CARD_SUFFIX = Pattern.compile("(?i)(?<=[\\p{IsHan}\\s])([a-z]+)$");
    /** 循环界面的赤毒余额与费用属于卡片外的界面文字。 */
    private static final Pattern REROLL_INTERFACE_LINE = Pattern.compile(
        "^(?:剩\\h*余\\h*赤\\h*毒|remaining\\h+kuva|kuva\\h+remaining)(?:\\h|:|\\d|$)"
            + "|^用\\h*[\\d,]+\\h*来\\h*循\\h*环$");
    private static final Pattern UNBOUND_ATTRIBUTE = Pattern.compile("(?i)[+-]\\s*\\d+(?:[.,]\\d+)?\\s*(?:%|秒|米)");
    /** 筛选用的任意负面条件，不代表已识别出某个具体负词条。 */
    private static final Pattern NEGATIVE_ANY_PATTERN = Pattern.compile("(?i)负面?任意|\\bnegative\\s*any\\b");
    /** 语义负面标签与属性数学符号分开处理。 */
    private static final Pattern NEGATIVE_LABEL_PATTERN = Pattern.compile("(?i)(?:negative|负面?)");
    /** 仅紧邻当前词条的标签能表达负面，不能沿用前一个词条的负号。 */
    private static final Pattern NEGATIVE_PREFIX_PATTERN =
        Pattern.compile("(?i)(?:negative|负面?)\\s*(?:(?:[+-]\\h*)?\\d+(?:[.,]\\d+)?\\s*%?)?\\s*$");

    /** 从已生效物品投影识别武器，歧义结果只作为候选。 */
    @Resource
    private WarframeItemResolverService itemResolver;
    /** 管理端已采纳的词条别名与融合配方。 */
    @Resource
    private WarframeCommunityCatalogService communityCatalog;

    /** 读取官方词条定义及不同武器类别的数值系数。 */
    @Resource
    private WarframeRivenAttributeService attributeService;
    /** 已采纳的武器族、具体变体与官方倾向。 */
    @Resource
    private WarframeRivenWeaponService weaponCatalog;
    /** 在命令准备阶段读取已确认武器的独立热门和配装资料。 */
    @Resource
    private WarframeRivenInsightsService insightsService;

    /**
     * 保留原始证据，以多条实际数值共同推断缺失等级，并换算满级参考数值。
     *
     * @param ocr 文字识别。
     * @return 紫卡识别、属性分析与参考数值的展示结果。
     */
    @Override
    public WarframeRivenAnalysisVO analyze(OcrTextResult ocr) {
        long started = System.nanoTime();
        String rawText = ocr == null ? "" : CharSequenceUtil.nullToEmpty(ocr.text());
        List<String> rawLines = cleanLines(ocr == null ? List.of() : ocr.lines(), rawText);
        List<String> lines = cardLines(rawLines);
        AttributeIndex attributes = attributeIndex();
        WeaponMatch weapon = findWeapon(lines, attributes, true);
        Integer rank = findNumber(lines, CARD_RANK_PATTERN, true);
        if (rank != null && rank > WarframeRivenCardRules.MAX_RANK)
            rank = null;
        Integer masteryRank = findNumber(lines, MASTERY_RANK_PATTERN, false);
        ParsedAttributes parsed = parseAttributes(lines, attributes);
        boolean negativeAny = containsAnyNegative(lines);
        WarframeRivenFamilyDTO family = weapon.confirmed() && CharSequenceUtil.isNotBlank(weapon.key())
            ? weaponCatalog.family(weapon.key()).orElse(null) : null;
        String type = family == null ? "" : family.rivenType();
        parsed = new ParsedAttributes(parsed.attributes().stream().map(row -> displayAttribute(row, type)).toList(),
            parsed.lines(), parsed.ambiguous());
        Double disposition = family == null || family.disposition() == null ? null : family.disposition().doubleValue();
        // 只有词条数和身份充分的卡面才进入等级反推、参考范围及同组合查询。
        WarframeRivenInsightsQuery card = cardQuery(parsed, negativeAny, family, rank);
        List<Integer> rankCandidates = rank == null
            ? WarframeRivenCardRules.possibleRanks(parsed.attributes(), attributes.byCode(), card, type, disposition)
            : List.of();
        boolean rankInferred = rankCandidates.size() == 1;
        if (rankInferred) {
            rank = rankCandidates.getFirst();
            card = card.withRank(rank);
            rankCandidates = List.of();
        }
        List<TrendVO> trends = findTrends(parsed.attributes(), weapon, attributes);
        List<ReferenceRangeVO> ranges = WarframeRivenCardRules.ranges(parsed.attributes(), attributes.byCode(), card,
            type, disposition, weapon.key());
        log.info("紫卡本地解析结束 武器已确认={} 词条数={} 卡型齐备={} 解析耗时ms={}", weapon.confirmed(), parsed.attributes().size(),
            card.hasLayout(), elapsedMillis(started));
        WarframeRivenInsightsVO insights = insights(weapon, family, type, disposition, parsed, attributes, card);
        List<String> missing = new ArrayList<>();
        if (CharSequenceUtil.isBlank(weapon.name())) {
            missing.add("weapon");
            if (CollUtil.isEmpty(weapon.candidates())) {
                missing.add("weaponCandidate");
            }
        }
        if (rank == null) {
            missing.add("cardRank");
            missing.add("rank");
        }
        if (masteryRank == null) {
            missing.add("masteryRank");
        }
        if (CollUtil.isEmpty(parsed.attributes()) && !negativeAny) {
            missing.add("attributes");
        }
        if (parsed.ambiguous() && !missing.contains("attributesAmbiguous")) {
            missing.add("attributesAmbiguous");
        }
        return new WarframeRivenAnalysisVO(CharSequenceUtil.trim(rawText), rawLines, weapon.name(),
            CharSequenceUtil.blankToDefault(type, weapon.type()), weapon.candidates(), weapon.confirmed(), rank,
            rankInferred, rankCandidates, masteryRank, parsed.attributes(), negativeAny, trends, parsed.lines(), missing,
            ranges, insights);
    }

    /**
     * 返回OCR个人资料。
     *
     * @return OCR个人资料
     */
    @Override
    public OcrProfile ocrProfile() {
        AttributeIndex attributes = attributeIndex();
        return new OcrProfile(candidate -> scoreCard(candidate, attributes), COMPLETE_CARD, PHOTO_CROP_START);
    }

    /**
     * 评分卡片。
     *
     * @param ocr OCR
     * @param attributes {@code attributes}
     * @return 分数卡片
     */
    private int scoreCard(OcrTextResult ocr, AttributeIndex attributes) {
        if (CharSequenceUtil.isBlank(ocr.text()))
            return 0;
        List<String> lines = cardLines(cleanLines(ocr.lines(), ocr.text()));
        ParsedAttributes parsed = parseAttributes(lines, attributes);
        WarframeRivenInsightsQuery card = cardQuery(parsed, containsAnyNegative(lines), null, null);
        boolean confirmed = findWeapon(lines, attributes, false).confirmed();
        if (confirmed && card.hasLayout())
            return COMPLETE_CARD;
        int attributesWithValue = (int)parsed.attributes().stream().filter(row -> row.value() != null).count();
        return (confirmed ? 10 : 0) + Math.min(attributesWithValue, 4);
    }

    /**
     * 最长精确名称优先；模糊命中只给候选，多个武器或变体冲突不能静默选一个。
     *
     * @param lines 行集合。
     * @param attributes 属性。
     * @param includeFuzzyCandidates 精确查找失败时是否收集模糊候选。
     * @return 武器匹配对象。
     */
    private WeaponMatch findWeapon(List<String> lines, AttributeIndex attributes, boolean includeFuzzyCandidates) {
        List<String> headers = weaponHeaders(lines, attributes);
        // 照片标题具有紫卡词缀证据。先在紫卡目录中精确确认，避免普通同名物品干扰卡名。
        for (String header : headers) {
            List<WarframeRivenWeaponDTO> matches = weaponCatalog.exactNames(header);
            if (matches.size() == 1) {
                WarframeRivenWeaponDTO weapon = matches.getFirst();
                String name = CharSequenceUtil.blankToDefault(weapon.nameZh(), weapon.nameEn());
                return new WeaponMatch(name, "", weapon.uniqueName(), List.of(name), true);
            }
            if (matches.size() > 1)
                return new WeaponMatch("", "", "", matches.stream()
                    .map(row -> CharSequenceUtil.blankToDefault(row.nameZh(), row.nameEn())).distinct().toList(),
                    false);
        }
        LinkedHashSet<String> unresolved = new LinkedHashSet<>();
        LinkedHashSet<String> candidates = new LinkedHashSet<>();
        Map<String, WarframeItemDTO> confirmed = new LinkedHashMap<>();
        boolean ambiguous = false;
        for (int index = 0; index < lines.size(); index++) {
            String source = lines.get(index);
            if (index + 1 < lines.size()) {
                String next = lines.get(index + 1);
                String adjacent = Normalizer.normalize(source + "\n" + next, Normalizer.Form.NFKC);
                // 只在识别武器名时接续词缀。词条数值、原文及其行证据沿用原始切分。
                if (WRAPPED_CARD_SUFFIX.matcher(adjacent).find()) {
                    source += next;
                    index++;
                }
            }
            List<String> prefixes = weaponPrefixes(source, attributes).stream()
                .filter(candidate -> candidate.codePoints().anyMatch(Character::isLetter)).toList();
            if (prefixes.isEmpty())
                continue;
            boolean matched = false;
            for (String candidate : prefixes) {
                WarframeItemResolutionDTO resolution = itemResolver.resolveExact(candidate);
                if (resolution.found() && isWeapon(resolution.item())) {
                    WarframeItemDTO warframeItem = resolution.item();
                    confirmed.putIfAbsent(
                        CharSequenceUtil.blankToDefault(warframeItem.getSourceKey(), warframeItem.getOfficialName()),
                        warframeItem);
                    matched = true;
                    break;
                } else if (resolution.ambiguous()
                    && resolution.candidates().stream().anyMatch(WarframeRivenAnalysisServiceImpl::isWeapon)) {
                    addWeaponCandidates(candidates, resolution.candidates());
                    ambiguous = true;
                    matched = true;
                    // 较长变体存在歧义时不能回退成较短基础武器。
                    break;
                }
            }
            if (!matched && includeFuzzyCandidates)
                unresolved.addAll(prefixes);
        }
        if (confirmed.size() == 1 && !ambiguous) {
            WarframeItemDTO best = confirmed.values().iterator().next();
            String name = CharSequenceUtil.blankToDefault(best.getLocalizedName(), best.getOfficialName());
            String type = best.getProductCategory();
            return new WeaponMatch(name, CharSequenceUtil.nullToEmpty(type), best.getSourceKey(), List.of(name), true);
        }
        // 未确认时只在紫卡武器名称内寻找少量近似候选，避免对数值和词条逐个扫描全物品目录。
        if (confirmed.isEmpty() && !unresolved.isEmpty())
            candidates.addAll(weaponCatalog
                .ocrCandidates(Stream.concat(headers.stream(), unresolved.stream()).distinct().limit(6).toList()));
        addWeaponCandidates(candidates, List.copyOf(confirmed.values()));
        return new WeaponMatch("", "", "", List.copyOf(candidates), false);
    }

    /**
     * 返回符合当前条件的武器标头集合。
     *
     * @param lines 卡片 OCR 行
     * @param attributes 已采纳词条及词缀索引
     * @return 带词缀证据的武器名称，按识别顺序排列
     */
    private static List<String> weaponHeaders(List<String> lines, AttributeIndex attributes) {
        Set<String> headers = new LinkedHashSet<>();
        for (int index = 0; index < lines.size(); index++) {
            String line = Normalizer.normalize(lines.get(index), Normalizer.Form.NFKC).strip();
            String header = weaponNameBeforeAffix(line, attributes);
            if (index + 1 < lines.size()) {
                String continuation = Normalizer.normalize(lines.get(index + 1), Normalizer.Form.NFKC).strip();
                if (WRAPPED_CARD_SUFFIX.matcher(line + "\n" + continuation).find())
                    header = weaponNameBeforeAffix(line + continuation, attributes);
                else if (header.isEmpty() && attributes.isJoinedAffix(continuation))
                    header = line;
            }
            if (CharSequenceUtil.isNotBlank(header))
                headers.add(header);
        }
        return List.copyOf(headers);
    }

    /**
     * 用卡面连字符或已采纳的词缀确认切分位置，避免把 Prime 等变体名称当作词缀。
     *
     * @param title 已规范化的疑似卡名
     * @param attributes 已采纳词条及词缀索引
     * @return 切分出的武器名，缺少词缀证据时为空字符串
     */
    private static String weaponNameBeforeAffix(String title, AttributeIndex attributes) {
        Matcher hyphenated = CARD_SUFFIX.matcher(title);
        if (hyphenated.find())
            return title.substring(0, hyphenated.start()).strip();
        Matcher incomplete = INCOMPLETE_CARD_SUFFIX.matcher(title);
        if (incomplete.find())
            return title.substring(0, incomplete.start()).strip();
        Matcher compact = COMPACT_CARD_SUFFIX.matcher(title);
        if (compact.find() && attributes.isJoinedAffix(compact.group(1)))
            return title.substring(0, compact.start()).strip();
        return "";
    }

    /**
     * 以已采纳词条和同词条数值切出连写武器前缀；原行保留给精确名称匹配。
     *
     * @param line 行。
     * @param attributes 属性。
     * @return 按当前条件筛选或转换后的数据集合。
     */
    private static List<String> weaponPrefixes(String line, AttributeIndex attributes) {
        String text = CharSequenceUtil.trim(stripMetadata(
            Normalizer.normalize(CharSequenceUtil.nullToEmpty(line), Normalizer.Form.NFKC).replace('\u2212', '-'))
            .replaceAll("\\s+", " "));
        LinkedHashSet<String> prefixes = new LinkedHashSet<>();
        List<Occurrence> matches = occurrences(text.toLowerCase(Locale.ROOT), attributes);
        if (CollUtil.isNotEmpty(matches)) {
            int end = matches.getFirst().start();
            ValueToken firstValue = bindValues(text, matches).getFirst();
            if (firstValue != null && firstValue.end() <= end) {
                end = firstValue.start();
            }
            String prefix = text.substring(0, end);
            Matcher negative = NEGATIVE_PREFIX_PATTERN.matcher(prefix);
            if (negative.find()) {
                prefix = prefix.substring(0, negative.start());
            }
            String namePart = CharSequenceUtil.trim(prefix.replaceFirst("[+-]\\s*$", ""));
            // 有数值且只剩词条的行无需查武器；无数值的名称行仍保留原文供精确匹配。
            if (firstValue != null && CharSequenceUtil.isBlank(namePart))
                return List.of();
            addWeaponPrefixes(prefixes, namePart, attributes);
        }
        addWeaponPrefixes(prefixes, text, attributes);
        return prefixes.stream().sorted(Comparator.comparingInt(String::length).reversed()).toList();
    }

    /**
     * 英文复合名称保留空格；最多展开六个词前缀，完整原文仍可精确匹配。
     *
     * @param prefixes 前缀集合。
     * @param text 待处理的文本。
     * @param attributes 已采纳词条及词缀索引。
     */
    private static void addWeaponPrefixes(Set<String> prefixes, String text, AttributeIndex attributes) {
        if (CharSequenceUtil.isBlank(text))
            return;
        prefixes.add(text);
        String weaponName = weaponNameBeforeAffix(text, attributes);
        if (!weaponName.isEmpty())
            prefixes.add(weaponName);
        String[] words = text.split("\\s+");
        for (int end = 1; end <= Math.min(words.length, 6); end++) {
            prefixes.add(String.join(" ", Arrays.copyOf(words, end)));
        }
    }

    /**
     * 只把已采纳的武器类型用于确认，MOD、资源和纯翻译词条不能成为武器。
     *
     * @param item 当前物品或集合成员。
     * @return 满足本方法说明的业务条件时返回真，否则返回假。
     */
    private static boolean isWeapon(WarframeItemDTO item) {
        return Set.of("exportweapons", "exportrailjackweapons").contains(normalize(item.getDomainCode()))
            || Set.of("weapon", "primary", "secondary", "sentinelweapons")
                .contains(normalize(item.getProductCategory()))
            || CharSequenceUtil.isNotBlank(normalizeType(item.getProductCategory()));
    }

    /**
     * 候选名称保留来源译文或英文名，不把单一模糊结果自动升级为确认。
     *
     * @param names 名称集合。
     * @param items 当前物品或成员列表。
     */
    private static void addWeaponCandidates(Set<String> names, List<WarframeItemDTO> items) {
        items.stream().filter(WarframeRivenAnalysisServiceImpl::isWeapon)
            .map(item -> CharSequenceUtil.blankToDefault(item.getLocalizedName(), item.getOfficialName()))
            .filter(CharSequenceUtil::isNotBlank).forEach(names::add);
    }

    /**
     * 卡片等级查询先排除段位标签，防止 Mastery Rank 误匹配。
     *
     * @param lines 行集合。
     * @param pattern 匹配规则。
     * @param cardRank 卡片等级。
     * @return 当前操作计算或读取的数值。
     */
    private static Integer findNumber(List<String> lines, Pattern pattern, boolean cardRank) {
        Set<Integer> values = new LinkedHashSet<>();
        for (String line : lines) {
            String value = normalize(line);
            if (cardRank) {
                value = MASTERY_RANK_PATTERN.matcher(value).replaceAll(" ");
            }
            Matcher matcher = pattern.matcher(value);
            while (matcher.find())
                values.add(Integer.valueOf(matcher.group(1)));
        }
        return values.size() == 1 ? values.iterator().next() : null;
    }

    /**
     * 每行独立解析，禁止从相邻 OCR 行借用数值。
     *
     * @param lines 行集合。
     * @param index 本次解析或查找使用的业务索引；按已经确认的业务身份组织。
     * @return 解析后属性对象。
     */
    private ParsedAttributes parseAttributes(List<String> lines, AttributeIndex index) {
        List<AttributeVO> result = new ArrayList<>();
        List<LineAnalysisVO> evidence = new ArrayList<>();
        boolean ambiguous = false;
        for (String line : lines) {
            ambiguous |= parseAttributeLine(line, index, result, evidence);
        }
        return new ParsedAttributes(result, evidence, ambiguous);
    }

    /**
     * 收集行内全部词条，保留无歧义属性并返回本行是否含冲突别名。
     *
     * @param line 行。
     * @param index 本次解析或查找使用的业务索引；按已经确认的业务身份组织。
     * @param result 当前正在组装的业务结果。
     * @param evidence 依据集合。
     * @return 满足解析属性行时为真，否则为假。
     */
    private boolean parseAttributeLine(String line, AttributeIndex index, List<AttributeVO> result,
        List<LineAnalysisVO> evidence) {
        String text = OCR_IMPACT_ICON.matcher(stripMetadata(normalize(line))).replaceAll(" ");
        List<Occurrence> occurrences = occurrences(text, index);
        if (occurrences.isEmpty() && UNBOUND_ATTRIBUTE.matcher(text).find()) {
            evidence.add(new LineAnalysisVO(line, "ATTRIBUTE_UNRECOGNIZED", List.of(), "UNKNOWN"));
            return true;
        }
        List<ValueToken> values = bindValues(text, occurrences);
        List<String> codes = new ArrayList<>();
        boolean partial = false;
        boolean ambiguous = false;
        for (int position = 0; position < occurrences.size(); position++) {
            Occurrence occurrence = occurrences.get(position);
            AttributeMapping mapping = occurrence.mapping();
            ValueToken token = values.get(position);
            if (mapping == null) {
                ambiguous = true;
                continue;
            }
            Double value = token == null ? null : token.value();
            int previousEnd = position == 0 ? 0 : occurrences.get(position - 1).end();
            String prefix = text.substring(previousEnd, occurrence.start());
            if (token == null && !NEGATIVE_PREFIX_PATTERN.matcher(prefix).find()
                && !CARD_VALUE_SIGN.matcher(COLD_DAMAGE_ICON.matcher(prefix).replaceAll("")).find()
                && mapping.codes().stream().map(index.byCode()::get)
                    .anyMatch(definition -> definition == null || !BooleanUtil.isTrue(definition.negativeOnly()))) {
                ambiguous = true;
            }
            result.add(new WarframeRivenAnalysisVO.AttributeVO(String.join(",", mapping.codes()), mapping.displayName(),
                value, isNegative(mapping, index, prefix, token), mapping.codes().size() > 1, line,
                value == null ? "UNKNOWN" : "OCR_ONLY", token == null ? "unknown" : token.unit()));
            codes.addAll(mapping.codes());
            partial |= value == null;
        }
        if (CollUtil.isNotEmpty(codes) || ambiguous) {
            evidence
                .add(new WarframeRivenAnalysisVO.LineAnalysisVO(line, ambiguous ? "ATTRIBUTE_AMBIGUOUS" : "ATTRIBUTE",
                    codes, ambiguous ? "AMBIGUOUS" : partial ? "PARTIAL" : "OCR_ONLY"));
        }
        return ambiguous;
    }

    /**
     * 长别名优先；歧义长别名也占用原文范围，防止短别名或数值跨越歧义证据。
     *
     * @param text 待处理的文本。
     * @param index 本次解析或查找使用的业务索引；按已经确认的业务身份组织。
     * @return 按当前条件筛选或转换后的数据集合。
     */
    private static List<Occurrence> occurrences(String text, AttributeIndex index) {
        List<Occurrence> matches = new ArrayList<>();
        index.byAlias().forEach((alias, mappings) -> {
            String start = asciiLetter(alias.charAt(0)) ? "(?<![a-z_])" : "";
            String end = asciiLetter(alias.charAt(alias.length() - 1)) ? "(?![a-z_])" : "";
            String expression =
                Arrays.stream(alias.split("\\s+")).map(Pattern::quote).collect(Collectors.joining("\\s*"));
            Matcher matcher = Pattern.compile(start + expression + end).matcher(text);
            while (matcher.find()) {
                matches.add(
                    new Occurrence(matcher.start(), matcher.end(), mappings.size() == 1 ? mappings.getFirst() : null));
            }
        });
        matches
            .sort(Comparator.comparingInt(Occurrence::start).thenComparingInt(value -> -(value.end() - value.start())));
        List<Occurrence> accepted = new ArrayList<>();
        int consumedEnd = -1;
        for (Occurrence match : matches) {
            if (match.start() >= consumedEnd) {
                accepted.add(match);
                consumedEnd = match.end();
            }
        }
        return accepted;
    }

    /**
     * 一个数值只绑定一个词条；前后缀方向冲突或多值竞争时保留未知。
     *
     * @param text 待处理的文本。
     * @param occurrences 出现位置集合。
     * @return 按当前条件筛选或转换后的数据集合。
     */
    private static List<ValueToken> bindValues(String text, List<Occurrence> occurrences) {
        List<ValueToken> tokens = new ArrayList<>();
        Matcher matcher = NUMBER_PATTERN.matcher(text);
        while (matcher.find()) {
            double value = Double.parseDouble(matcher.group(2).replaceAll("\\h", "").replace(',', '.'));
            String suffix = normalize(matcher.group(3));
            String unit = matcher.group(1) != null || Set.of("x", "\u00d7").contains(suffix) ? "multiplier"
                : "%".equals(suffix) ? "percent"
                    : CharSequenceUtil.isBlank(suffix) || suffix.startsWith("m") || "米".equals(suffix) ? "scalar"
                        : "seconds";
            tokens.add(new ValueToken(matcher.start(), matcher.end(), value, unit));
        }
        ValueToken[] assigned = new ValueToken[occurrences.size()];
        int[] counts = new int[occurrences.size()];
        boolean prefixStyle = tokens.stream()
            .anyMatch(token -> CollUtil.isNotEmpty(occurrences) && token.end() <= occurrences.getFirst().start()
                && bridge(text.substring(token.end(), occurrences.getFirst().start())));
        boolean suffixStyle = tokens.stream()
            .anyMatch(token -> CollUtil.isNotEmpty(occurrences) && token.start() >= occurrences.getLast().end()
                && bridge(text.substring(occurrences.getLast().end(), token.start())));
        for (ValueToken token : tokens) {
            int before = -1;
            int after = -1;
            for (int position = 0; position < occurrences.size(); position++) {
                Occurrence occurrence = occurrences.get(position);
                if (occurrence.end() <= token.start() && bridge(text.substring(occurrence.end(), token.start()))) {
                    before = position;
                }
                if (after < 0 && occurrence.start() >= token.end()
                    && bridge(text.substring(token.end(), occurrence.start()))) {
                    after = position;
                }
            }
            int target = before < 0 ? after
                : after < 0 ? before : prefixStyle != suffixStyle ? (prefixStyle ? after : before) : -1;
            if (target >= 0) {
                assigned[target] = token;
                counts[target]++;
            }
        }
        List<ValueToken> values = new ArrayList<>();
        for (int position = 0; position < assigned.length; position++) {
            values.add(counts[position] == 1 ? assigned[position] : null);
        }
        return values;
    }

    /**
     * 词条与数值之间只接受标签和简单分隔，不能跨过其他词条或正文。
     *
     * @param value 待校验或规范化的文本。
     * @return 满足本方法说明的业务条件时返回真，否则返回假。
     */
    private static boolean bridge(String value) {
        String gap = NEGATIVE_LABEL_PATTERN.matcher(value).replaceAll("");
        return ATTRIBUTE_GAP.matcher(COLD_DAMAGE_ICON.matcher(gap).replaceAll("")).matches();
    }

    /**
     * 正负效果按定义解释；减少后坐力的数学负数可以是正面属性。
     *
     * @param mapping 映射。
     * @param index 本次解析或查找使用的业务索引；按已经确认的业务身份组织。
     * @param prefix 前缀。
     * @param token 卡面数值与单位。
     * @return 满足本方法说明的业务条件时返回真，否则返回假。
     */
    private static boolean isNegative(AttributeMapping mapping, AttributeIndex index, String prefix, ValueToken token) {
        List<WarframeRivenAttributeDTO> definitions =
            mapping.codes().stream().map(index.byCode()::get).filter(Objects::nonNull).toList();
        boolean allDefined = definitions.size() == mapping.codes().size();
        if (allDefined && definitions.stream().allMatch(definition -> BooleanUtil.isTrue(definition.negativeOnly()))) {
            return true;
        }
        if (NEGATIVE_PREFIX_PATTERN.matcher(prefix).find()) {
            return true;
        }
        boolean reversed = allDefined
            && definitions.stream().allMatch(definition -> BooleanUtil.isTrue(definition.positiveIsNegative()));
        if (token != null) {
            double baseline = "multiplier".equals(token.unit()) ? 1 : 0;
            if (token.value() != baseline)
                return (token.value() < baseline) != reversed;
        }
        Matcher observedSign = CARD_VALUE_SIGN.matcher(COLD_DAMAGE_ICON.matcher(prefix).replaceAll(""));
        if (observedSign.find()) {
            return "-".equals(observedSign.group(1)) != reversed;
        }
        return false;
    }

    /**
     * 任意负面只是筛选条件，允许英文包含空格。
     *
     * @param lines 行集合。
     * @return 满足本方法说明的业务条件时返回真，否则返回假。
     */
    private boolean containsAnyNegative(List<String> lines) {
        return NEGATIVE_ANY_PATTERN.matcher(normalize(String.join(" ", lines))).find();
    }

    /**
     * 输出官方原始参数及其语义，未经确认的系数不转换成满级百分比。
     *
     * @param parsed 解析后集合。
     * @param weapon 武器。
     * @param index 本次解析或查找使用的业务索引；按已经确认的业务身份组织。
     * @return 按当前条件筛选或转换后的数据集合。
     */
    private List<TrendVO> findTrends(List<AttributeVO> parsed, WeaponMatch weapon, AttributeIndex index) {
        return parsed.stream().flatMap(attribute -> codes(attribute.code()).stream()).distinct()
            .map(index.byCode()::get).filter(Objects::nonNull)
            .map(definition -> new TrendVO(definition.effect(), weapon.type(), definition.parameters())).toList();
    }

    /**
     * 整理展示用的词条。
     *
     * @param attribute 词条
     * @param type 类型
     * @return 词条
     */
    private static AttributeVO displayAttribute(AttributeVO attribute, String type) {
        String name = WarframeRivenCardRules.displayName(attribute.code(), type, attribute.displayName());
        return Objects.equals(name, attribute.displayName()) ? attribute
            : new AttributeVO(attribute.code(), name, attribute.value(), attribute.negative(), attribute.compound(),
                attribute.sourceLine(), attribute.valueStatus(), attribute.observedUnit());
    }

    /**
     * 返回卡片查询。
     *
     * @param parsed 解析完成的
     * @param negativeAny 负面{@code Any}
     * @param family 武器族
     * @param rank 排名
     * @return Warframe紫卡洞察信息查询
     */
    private WarframeRivenInsightsQuery cardQuery(ParsedAttributes parsed, boolean negativeAny,
        WarframeRivenFamilyDTO family, Integer rank) {
        Set<String> positive = new LinkedHashSet<>();
        Set<String> negative = new LinkedHashSet<>();
        boolean uncertain = negativeAny || parsed.ambiguous() || parsed.attributes().stream()
            .anyMatch(AttributeVO::compound);
        if (!uncertain) {
            parsed.attributes().forEach(row -> (row.negative() ? negative : positive).add(row.code()));
            if (positive.size() + negative.size() != parsed.attributes().size()
                || positive.stream().anyMatch(negative::contains)) {
                positive.clear();
                negative.clear();
            }
        }
        String variant = family == null ? null
            : weaponCatalog.recommendationVariant(family).map(WarframeRivenWeaponDTO::nameEn).orElse(null);
        return new WarframeRivenInsightsQuery(family == null ? null : family.selected().nameEn(),
            family == null ? null : family.rivenType(), family == null ? null : family.marketSlug(), variant,
            Set.copyOf(positive), Set.copyOf(negative), rank);
    }

    /**
     * 返回洞察信息。
     *
     * @param weapon 武器
     * @param family 武器族
     * @param type 类型
     * @param disposition 倾向
     * @param parsed 解析完成的
     * @param attributes {@code attributes}
     * @param card 卡片
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    private WarframeRivenInsightsVO insights(WeaponMatch weapon, WarframeRivenFamilyDTO family, String type,
        Double disposition, ParsedAttributes parsed, AttributeIndex attributes,
        WarframeRivenInsightsQuery card) {
        if (!weapon.confirmed())
            return null;
        String layout = card.hasLayout() ? card.positive().size() + "+" + card.negative().size() + "-" : null;
        List<WeaponVO> compatible = family == null ? List.of()
            : family.compatible().stream()
                .map(row -> new WeaponVO(CharSequenceUtil.blankToDefault(row.nameZh(), row.nameEn()), row.nameEn(),
                    row.iconUrl()))
                .toList();
        List<WarframeRivenInsightsVO.SpliceVO> previews = WarframeRivenCardRules.previews(parsed.attributes(),
            attributes.byCode(), communityCatalog.rivenSplices(), card, type, disposition);
        Map<String,
            String> names = attributes.byCode().values().stream()
                .collect(Collectors.toUnmodifiableMap(WarframeRivenAttributeDTO::code,
                    row -> WarframeRivenCardRules.displayName(row.code(), type,
                        StrUtil.removePrefix(CharSequenceUtil.blankToDefault(row.effect(), row.code()), "+"))));
        String dpsRepresentativeName = family == null ? null : weaponCatalog.dpsRepresentativeName(family);
        WarframeRivenReferencesVO references = insightsService.references(card, dpsRepresentativeName, names);
        return new WarframeRivenInsightsVO(card.weaponEnglishName(), layout, disposition, compatible, previews,
            references.guidance(), references.dps());
    }

    /**
     * 计算或读取耗时（毫秒）。
     *
     * @param started 开始时刻
     * @return 截至当前的耗时（毫秒）
     */
    private static long elapsedMillis(long started) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
    }

    /**
     * 每次分析从生效投影建立索引；搜索占位项不能成为实际词条。
     *
     * @return 属性索引对象。
     */
    private AttributeIndex attributeIndex() {
        Map<String, List<AttributeMapping>> result = new LinkedHashMap<>();
        Map<String, WarframeRivenAttributeDTO> byCode = new LinkedHashMap<>();
        Set<String> prefixes = new LinkedHashSet<>();
        Set<String> suffixes = new LinkedHashSet<>();
        for (WarframeRivenAttributeDTO details : attributeService.definitions()) {
            if (!WarframeRivenCardRules.cardAttribute(details)) {
                continue;
            }
            byCode.putIfAbsent(details.code(), details);
            if (CharSequenceUtil.isNotBlank(details.prefix()))
                prefixes.add(normalize(details.prefix()));
            if (CharSequenceUtil.isNotBlank(details.suffix()))
                suffixes.add(normalize(details.suffix()));
            addMapping(result, details.code(), details.code(), details.effect());
            addMapping(result, WarframeRivenCardRules.unsignedEffectName(details.effect()), details.code(), details.effect());
            addMapping(result, details.effectEn(), details.code(), details.effect());
            // 卡面可能换行显示弓类倍率说明，射速本身仍是完整词条名。
            if (FIRE_RATE_CODE.equals(details.code()))
                addMapping(result, FIRE_RATE_LABEL, details.code(), details.effect());
        }
        for (WarframeCommunityRecordDTO<WarframeCommunityRecordDTO.RivenAliasDTO> record : safeAliases()) {
            WarframeCommunityRecordDTO.RivenAliasDTO details = record.details();
            List<String> codes = codes(details.attributeCode());
            if (CollUtil.isEmpty(codes) || !byCode.keySet().containsAll(codes)) {
                continue;
            }
            String display = codes.size() == 1 && byCode.containsKey(codes.getFirst())
                ? byCode.get(codes.getFirst()).effect() : details.aliasName();
            addMapping(result, details.aliasName(), details.attributeCode(), display);
        }
        return new AttributeIndex(result, byCode, prefixes, suffixes);
    }

    /**
     * 别名和 OCR 使用相同的全角、大小写及空白规范。
     *
     * @param result 当前正在组装的业务结果。
     * @param alias 别名。
     * @param code 当前数据集或业务对象的稳定代码。
     * @param displayName 展示名称。
     */
    private static void addMapping(Map<String, List<AttributeMapping>> result, String alias, String code,
        String displayName) {
        String normalized = normalize(alias);
        if (CharSequenceUtil.isBlank(normalized) || CharSequenceUtil.isBlank(code)) {
            return;
        }
        List<String> codes = codes(code);
        if (CollUtil.isEmpty(codes))
            return;
        AttributeMapping mapping = new AttributeMapping(codes, CharSequenceUtil.blankToDefault(displayName, alias));
        List<AttributeMapping> values = result.computeIfAbsent(normalized, ignored -> new ArrayList<>());
        if (values.stream().noneMatch(value -> sameCodeSet(value.codes(), mapping.codes()))) {
            values.add(mapping);
        }
    }

    /**
     * 组合别名的编码顺序不影响语义，但保留首个来源顺序作为展示顺序。
     *
     * @param left 参与比较的左侧数据。
     * @param right 参与比较的右侧数据。
     * @return 满足本方法说明的业务条件时返回真，否则返回假。
     */
    private static boolean sameCodeSet(List<String> left, List<String> right) {
        return left.size() == right.size() && left.stream().allMatch(right::contains)
            && right.stream().allMatch(left::contains);
    }

    /**
     * 组合关系只来自已采纳编码列表，不从别名文字推断。
     *
     * @param value 待校验或规范化的文本。
     * @return 按当前条件筛选或转换后的数据集合。
     */
    private static List<String> codes(String value) {
        return Arrays.stream(CharSequenceUtil.nullToEmpty(value).split("[,+]")).map(CharSequenceUtil::trim)
            .filter(code -> CharSequenceUtil.isNotBlank(code)).toList();
    }

    /**
     * 读取可用于本次词条解析的社区自定义别名，空缓存按空集合处理。
     *
     * @return 按当前条件筛选或转换后的数据集合。
     */
    private List<WarframeCommunityRecordDTO<WarframeCommunityRecordDTO.RivenAliasDTO>> safeAliases() {
        return communityCatalog.rivenAliases();
    }

    /**
     * 统一全角与 OCR 数学负号，但保留英文词边界。
     *
     * @param value 待校验或规范化的文本。
     * @return 规范化后的文本，供比较或查找使用。
     */
    private static String normalize(String value) {
        return CharSequenceUtil.trim(Normalizer.normalize(CharSequenceUtil.nullToEmpty(value), Normalizer.Form.NFKC)
            .replace('\u2212', '-').replaceAll("[\\r\\n\\t]+", " ").replaceAll("\\s+", " ")).toLowerCase(Locale.ROOT);
    }

    /**
     * 兼容 Items 类型与 Plus 类别；SpaceMelee 仅沿用当前参考规则的 archwing 基准。 LongGuns、SentinelWeapons 均包含霰弹枪，不能仅凭这两个类别默认使用步枪系数。
     *
     * @param value 待校验或规范化的文本。
     * @return 规范化外部类型标识，便于同一业务规则比较对应的文本。
     */
    private static String normalizeType(String value) {
        return switch (normalize(value)) {
            case "melee", "近战", "近战武器" -> "melee";
            case "pistol", "pistols", "手枪" -> "pistol";
            case "shotgun", "shotguns", "霰弹枪" -> "shotgun";
            case "rifle", "步枪" -> "rifle";
            case "archwing", "arch-gun", "archgun", "spaceguns", "spacemelee" -> "archwing";
            default -> "";
        };
    }

    /**
     * 保留 OCR 行切分，仅在没有行数据时从原文恢复。
     *
     * @param lines 行集合。
     * @param rawText 原始文本。
     * @return 按当前条件筛选或转换后的数据集合。
     */
    private static List<String> cleanLines(List<String> lines, String rawText) {
        List<String> result = new ArrayList<>();
        if (lines != null) {
            lines.stream().filter(Objects::nonNull).map(CharSequenceUtil::trim)
                .filter(value -> CharSequenceUtil.isNotBlank(value)).forEach(result::add);
        }
        if (CollUtil.isEmpty(result)) {
            for (String line : CharSequenceUtil.nullToEmpty(rawText).split("\\R")) {
                if (CharSequenceUtil.isNotBlank(line))
                    result.add(CharSequenceUtil.trim(line));
            }
        }
        return List.copyOf(result);
    }

    /**
     * 从武器和词条的解析证据中移除循环界面文字，供 OCR 候选评分及最终分析复用。
     *
     * @param rawLines 保留下来的识别原文
     * @return 可参与卡片解析的行
     */
    private static List<String> cardLines(List<String> rawLines) {
        return rawLines.stream().filter(line -> !REROLL_INTERFACE_LINE.matcher(normalize(line)).find()).toList();
    }

    /**
     * 只去掉元数据片段，保留同一行上的武器和词条。
     *
     * @param value 待校验或规范化的文本。
     * @return 去除元数据对应的文本。
     */
    private static String stripMetadata(String value) {
        String stripped = MASTERY_RANK_PATTERN.matcher(value).replaceAll(" ");
        stripped = CARD_RANK_PATTERN.matcher(stripped).replaceAll(" ");
        return NEGATIVE_ANY_PATTERN.matcher(stripped).replaceAll(" ");
    }

    /**
     * ASCII 词边界避免 C / G / I 等简称命中普通英文单词。
     *
     * @param value 待处理的字段值。
     * @return 满足本方法说明的业务条件时返回真，否则返回假。
     */
    private static boolean asciiLetter(char value) {
        return value >= 'a' && value <= 'z';
    }

    /** 武器识别结果和未确认候选。 */
    private record WeaponMatch(String name, String type, String key, List<String> candidates, boolean confirmed) {
    }

    /** 属性列表及行证据，不包含持久化实体。 */
    private record ParsedAttributes(List<AttributeVO> attributes, List<LineAnalysisVO> lines, boolean ambiguous) {
    }

    /** 一个名称对应的明确属性编码列表，支持来源定义的组合别名。 */
    private record AttributeMapping(List<String> codes, String displayName) {
    }

    /** 词条别名用于匹配，正式编码提供属性语义，正式词缀用于识别卡名。 */
    private record AttributeIndex(Map<String, List<AttributeMapping>> byAlias,
        Map<String, WarframeRivenAttributeDTO> byCode, Set<String> prefixes, Set<String> suffixes) {

        /** 判断文本是否可由一个正面词条前缀和另一个词条的后缀连成。 */
        private boolean isJoinedAffix(String text) {
            String affix = normalize(text);
            return prefixes.stream()
                .anyMatch(prefix -> affix.startsWith(prefix) && suffixes.contains(affix.substring(prefix.length())));
        }
    }

    /** 行内半开字符范围，用于排除重叠和数值串位。 */
    private record Occurrence(int start, int end, AttributeMapping mapping) {
    }

    /** OCR 数值证据及其位置，未经过合法范围评级。 */
    private record ValueToken(int start, int end, double value, String unit) {
    }
}
