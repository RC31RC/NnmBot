package com.nnm.bot.warframe.runtime.service.market.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.text.CharSequenceUtil;
import cn.hutool.core.util.BooleanUtil;
import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeCommunityCatalogService;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenAttributeDTO;
import com.nnm.bot.warframe.persistent.official.service.upgrades.WarframeRivenAttributeService;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.MarketErrorCode;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.WeaponNameMatch;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionWeaponDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeRivenAuctionParseDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeRivenAuctionParseDTO.AmbiguousWeaponDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeRivenAuctionParseDTO.InvalidDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeRivenAuctionParseDTO.ResolvedDTO;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketWeaponMatcher;
import com.nnm.bot.warframe.runtime.service.market.WarframeRivenAuctionInputService;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;

import static com.nnm.bot.warframe.runtime.constant.WarframeRivenAnalysisConstants.MAX_NEGATIVE_STATS;
import static com.nnm.bot.warframe.runtime.constant.WarframeRivenAnalysisConstants.MAX_POSITIVE_STATS;

/** 在当前拍卖武器目录中确定武器名与词条的边界，并校验紫卡筛选条件。 */
@Service
public class WarframeRivenAuctionInputServiceImpl implements WarframeRivenAuctionInputService {
    private static final String NEGATIVE_PREFIX = "负";
    private static final Set<String> ANY_NEGATIVE_TOKENS = Set.of("负任意", "负面任意");
    private static final Set<String> RESERVED_ATTRIBUTE_CODES = Set.of("has", "none");

    /** 匹配传入拍卖目录中的武器。 */
    @Resource
    private WarframeMarketWeaponMatcher weaponMatcher;
    /** 提供已审核的单词条和组合别名。 */
    @Resource
    private WarframeCommunityCatalogService warframeCommunityCatalogService;
    /** 提供可校验的词条编码和官方名称。 */
    @Resource
    private WarframeRivenAttributeService officialAttributes;

    /**
     * 先尝试武器精确和片段匹配，再纠错并保留词条边界。确认唯一武器后才校验词条。
     *
     * @param tokens 由命令语法拆出的武器名和词段，页码已经解析
     * @param weapons 当前紫卡拍卖武器目录
     * @return 已确认的查询条件、并列武器候选或需要玩家修改的条件错误
     */
    @Override
    public WarframeRivenAuctionParseDTO parse(List<String> tokens, List<WarframeMarketAuctionWeaponDTO> weapons) {
        String[] parts = tokens.toArray(String[]::new);
        int end = parts.length;
        // 所有前缀都先试精确和片段匹配。进入纠错阶段时，先为已有词条保留输入边界。
        List<WarframeMarketAuctionWeaponDTO> candidates = List.of();
        List<WarframeRivenAttributeDTO> definitions = null;
        Map<String, Set<List<String>>> attributes = null;
        int weaponEnd = end;
        for (WeaponNameMatch mode : List.of(WeaponNameMatch.EXACT, WeaponNameMatch.FRAGMENT, WeaponNameMatch.TYPO)) {
            int endOfName = end;
            if (mode == WeaponNameMatch.TYPO && end > 1) {
                definitions = officialAttributes.definitions();
                attributes = attributeIndex(definitions);
                endOfName = fuzzyNameEnd(parts, end, attributes.keySet());
            }
            for (int boundary = endOfName; boundary > 0; boundary--) {
                candidates = weaponMatcher.match(String.join(" ", Arrays.copyOf(parts, boundary)), weapons, mode);
                if (CollUtil.isNotEmpty(candidates)) {
                    weaponEnd = boundary;
                    break;
                }
            }
            if (CollUtil.isNotEmpty(candidates))
                break;
        }
        if (CollUtil.isEmpty(candidates)) {
            return new InvalidDTO(MarketErrorCode.RIVEN_AUCTION_WEAPON_NOT_FOUND, null);
        }
        if (candidates.size() > 1) {
            return new AmbiguousWeaponDTO(candidates);
        }
        if (definitions == null)
            definitions = officialAttributes.definitions();
        if (attributes == null)
            attributes = weaponEnd < end ? attributeIndex(definitions) : Map.of();
        List<String> keywords =
            attributes.keySet().stream().sorted(Comparator.comparingInt(String::length).reversed()).toList();
        List<String> positive = new ArrayList<>();
        List<String> negative = new ArrayList<>();
        boolean requireNegative = false;
        for (int index = weaponEnd; index < end; index++) {
            String token = parts[index];
            if (ANY_NEGATIVE_TOKENS.contains(token)) {
                requireNegative = true;
                continue;
            }
            boolean isNegative = token.startsWith(NEGATIVE_PREFIX);
            String remaining = WarframeNameNormalizer.item(token.replaceFirst("^负面?", ""));
            if (CharSequenceUtil.isEmpty(remaining)) {
                if (!isNegative || index + 1 >= end || parts[index + 1].startsWith(NEGATIVE_PREFIX)) {
                    return new InvalidDTO(MarketErrorCode.RIVEN_NEGATIVE_ATTRIBUTE_EMPTY, null);
                }
                remaining = WarframeNameNormalizer.item(parts[++index]);
                if (CharSequenceUtil.isEmpty(remaining))
                    return new InvalidDTO(MarketErrorCode.RIVEN_NEGATIVE_ATTRIBUTE_EMPTY, null);
            }
            while (CharSequenceUtil.isNotEmpty(remaining)) {
                // 完整名称可跨空格，但不能吞掉下一个负面标记；同一记录内的多编码仍表示组合。
                StringBuilder lookahead = new StringBuilder(remaining);
                for (int next = index + 1; next < end && !parts[next].startsWith(NEGATIVE_PREFIX); next++) {
                    lookahead.append(WarframeNameNormalizer.item(parts[next]));
                }
                String rest = lookahead.toString();
                String keyword = keywords.stream().filter(rest::startsWith).findFirst().orElse(null);
                if (keyword == null) {
                    return new InvalidDTO(MarketErrorCode.RIVEN_AUCTION_ATTRIBUTE_UNKNOWN, token);
                }
                Set<List<String>> mappings = attributes.get(keyword);
                if (mappings.size() > 1) {
                    return new InvalidDTO(MarketErrorCode.RIVEN_AUCTION_ATTRIBUTE_AMBIGUOUS, token);
                }
                (isNegative ? negative : positive).addAll(mappings.iterator().next());
                int consumed = keyword.length();
                while (consumed > remaining.length()) {
                    consumed -= remaining.length();
                    remaining = WarframeNameNormalizer.item(parts[++index]);
                }
                // 负面作用域延续到当前词段末尾；跨词名称解析完后，下个独立词段重新判定正负。
                remaining = remaining.substring(consumed);
            }
        }
        if (new LinkedHashSet<>(positive).size() != positive.size() || positive.size() > MAX_POSITIVE_STATS
            || negative.size() > MAX_NEGATIVE_STATS || positive.stream().anyMatch(negative::contains)) {
            return new InvalidDTO(MarketErrorCode.RIVEN_AUCTION_ATTRIBUTES_INVALID, null);
        }
        return new ResolvedDTO(candidates.getFirst(), positive, negative, requireNegative, definitions);
    }

    /** 仅在纠错阶段从武器候选前缀排除已识别词条，词条仍由原解析流程校验。 */
    private static int fuzzyNameEnd(String[] parts, int end, Set<String> attributes) {
        int boundary = end;
        for (int index = 1; index < end; index++) {
            if (parts[index].startsWith(NEGATIVE_PREFIX)) {
                boundary = index;
                break;
            }
        }
        String trailingName = "";
        for (int index = boundary - 1; index > 0; index--) {
            trailingName = WarframeNameNormalizer.item(parts[index]) + trailingName;
            if (attributes.contains(trailingName)) {
                boundary = index;
                trailingName = "";
            }
        }
        return boundary;
    }

    /**
     * 属性编码、完整名称和管理员维护的黑话共用索引，并保留同名冲突。
     *
     * @param definitions 本次命令与展示阶段共用的属性定义快照。
     * @return 可识别的词条及每个词条的候选编码组合。
     */
    private Map<String, Set<List<String>>> attributeIndex(List<WarframeRivenAttributeDTO> definitions) {
        Map<String, Set<List<String>>> index = new LinkedHashMap<>();
        Set<String> validCodes = new LinkedHashSet<>();
        definitions.forEach(record -> {
            String code = record.code();
            if (BooleanUtil.isTrue(record.searchOnly()) || CharSequenceUtil.isBlank(code)
                || RESERVED_ATTRIBUTE_CODES.contains(code))
                return;
            validCodes.add(code);
            addAttribute(index, code, code);
            addAttribute(index, record.effect(), code);
        });
        warframeCommunityCatalogService.rivenAliases().forEach(record -> {
            String code = record.details().attributeCode();
            List<String> codes = attributeCodes(code);
            // 组合必须整条有效，不能将错误编码滤除后变成另一种查询条件。
            if (CollUtil.isEmpty(codes) || !validCodes.containsAll(codes))
                return;
            addAttribute(index, record.details().aliasName(), record.details().attributeCode());
        });
        return index;
    }

    /**
     * 同名不同编码保留为歧义；组合顺序不影响条件语义。
     *
     * @param index 本次解析或查找使用的业务索引；按已经确认的业务身份组织。
     * @param name 当前业务对象的名称。
     * @param code 当前数据集或业务对象的稳定代码。
     */
    private static void addAttribute(Map<String, Set<List<String>>> index, String name, String code) {
        if (CharSequenceUtil.isNotBlank(name) && CharSequenceUtil.isNotBlank(code)) {
            List<String> codes = attributeCodes(code);
            String keyword = WarframeNameNormalizer.item(name);
            if (CollUtil.isNotEmpty(codes) && CharSequenceUtil.isNotEmpty(keyword)) {
                index.computeIfAbsent(keyword, ignored -> new LinkedHashSet<>()).add(codes);
            }
        }
    }

    /**
     * 只接受来源明确提供的逗号分隔编码，不从别名文本推测组合。
     *
     * @param code 当前数据集或业务对象的稳定代码。
     * @return 按当前条件筛选或转换后的数据集合。
     */
    private static List<String> attributeCodes(String code) {
        return code == null ? List.of() : Arrays.stream(code.split("[,+]")).map(CharSequenceUtil::trim)
            .filter(value -> CharSequenceUtil.isNotEmpty(value)).sorted().toList();
    }
}
