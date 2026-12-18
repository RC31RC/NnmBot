package com.nnm.bot.warframe.persistent.curated.parser.reference;

import cn.hutool.core.text.CharSequenceUtil;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.cfg.CoercionAction;
import com.fasterxml.jackson.databind.cfg.CoercionInputShape;
import com.fasterxml.jackson.databind.type.LogicalType;
import jakarta.annotation.PostConstruct;
import com.fasterxml.jackson.databind.util.TokenBuffer;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.warframe.persistent.curated.config.reference.WarframeCommunityProperties;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeCommunityDataset;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeCommunityMappingScope;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeRivenSpliceFamily;
import com.nnm.bot.warframe.persistent.curated.constant.CommunityInputErrorCode;
import com.nnm.bot.common.error.ErrorCode;
import java.util.regex.Pattern;
import com.nnm.bot.warframe.constant.WarframeManagementErrorCode;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityInputDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityRecordDTO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Collections;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityImportDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityImportIssueDTO;
import java.util.Map;
import java.util.Arrays;
import java.util.Optional;
import java.util.Set;

/** 社区导入只处理对象、数组和稳定键字典容器，记录字段由 Jackson 自动绑定。 */
@Component
public class WarframeCommunityImportParser {
    private static final int MAX_RECORD_KEY_LENGTH = 500;
    private static final int MAX_FIELD_LENGTH = 10_000;
    private static final Pattern RIVEN_ATTRIBUTE_PATTERN = Pattern.compile("[a-z0-9_/]+(?:\\+[a-z0-9_/]+){0,2}");
    /** 具体 DTO 的字段绑定器。 */
    @Resource
    private ObjectMapper objectMapper;
    /** 导入容量与记录上限。 */
    @Resource
    private WarframeCommunityProperties warframeCommunityProperties;

    /** 只用于固定社区字段的严格绑定器，不改变全局 HTTP 序列化设置。 */
    private ObjectMapper inputMapper;

    /** 初始化一次字段类型规则，避免每条记录复制绑定器。 */
    @PostConstruct
    void initialize() {
        inputMapper = objectMapper.copy().disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT);
        for (CoercionInputShape shape : new CoercionInputShape[] {CoercionInputShape.Integer, CoercionInputShape.Float,
            CoercionInputShape.Boolean}) {
            inputMapper.coercionConfigFor(LogicalType.Textual).setCoercion(shape, CoercionAction.Fail);
        }
    }

    /**
     * 输入文档的容器结构不改变社区记录的固定字段合同。
     *
     * @param dataset 本次操作所属的数据文件或社区资料类型。
     * @param json 待绑定的 JSON 文本。
     * @return 有效记录、有界错误明细及完整的输入和无效记录数量。
     */
    public WarframeCommunityImportDTO parse(WarframeCommunityDataset dataset, String json) {
        try (JsonParser jsonParser = objectMapper.getFactory().createParser(json)) {
            jsonParser.enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION);
            jsonParser.nextToken();
            ImportState rows = new ImportState();
            readContainer(dataset, jsonParser, rows);
            check(jsonParser.nextToken() == null, CommunityInputErrorCode.INPUT_TRAILING_JSON);
            return new WarframeCommunityImportDTO(Collections.unmodifiableMap(rows.records), rows.inputCount,
                rows.invalidCount, List.copyOf(rows.issues));
        } catch (IOException exception) {
            throw new BusinessException(WarframeManagementErrorCode.COMMUNITY_INVALID_INPUT, exception);
        }
    }

    /**
     * 流式区分包裹对象、数组、单条记录和稳定键字典。
     *
     * @param dataset 本次操作所属的数据文件或社区资料类型。
     * @param jsonParser 已定位到当前输入值的流式解析器。
     * @param rows 当前待处理的数据行。
     * @throws IOException 读取输入、绑定字段或写入输出失败时抛出；由调用边界处理。
     */
    private void readContainer(WarframeCommunityDataset dataset, JsonParser jsonParser, ImportState rows)
        throws IOException {
        if (jsonParser.currentToken() == JsonToken.START_ARRAY) {
            while (jsonParser.nextToken() != JsonToken.END_ARRAY)
                readRow(dataset, jsonParser, null, rows);
            return;
        }
        check(jsonParser.currentToken() == JsonToken.START_OBJECT, CommunityInputErrorCode.INPUT_CONTAINER_INVALID);
        try (TokenBuffer document = new TokenBuffer(jsonParser)) {
            document.copyCurrentStructure(jsonParser);
            try (JsonParser input = document.asParserOnFirstToken()) {
                JsonToken next = input.nextToken();
                if (next == JsonToken.END_OBJECT)
                    return;
                String first = input.currentName();
                if (dataset.fields().contains(first) || "key".equals(first)) {
                    try (JsonParser row = document.asParserOnFirstToken()) {
                        readRow(dataset, row, null, rows);
                    }
                } else if ("records".equals(first)) {
                    input.nextToken();
                    readContainer(dataset, input, rows);
                    check(input.nextToken() == JsonToken.END_OBJECT, CommunityInputErrorCode.RECORD_WRAPPER_INVALID);
                } else {
                    do {
                        check(input.currentToken() == JsonToken.FIELD_NAME,
                            CommunityInputErrorCode.DICTIONARY_KEY_REQUIRED);
                        String key = input.currentName();
                        input.nextToken();
                        readRow(dataset, input, key, rows);
                    } while (input.nextToken() != JsonToken.END_OBJECT);
                }
            }
        }
    }

    /**
     * 除可选记录键外，所有业务字段由明确 DTO 绑定并通过具体访问器校验。
     *
     * @param dataset 本次操作所属的数据文件或社区资料类型。
     * @param jsonParser 已定位到当前输入值的流式解析器。
     * @param dictionaryKey 字典键。
     * @param rows 当前待处理的数据行。
     * @throws IOException 读取输入、绑定字段或写入输出失败时抛出；由调用边界处理。
     */
    private void readRow(WarframeCommunityDataset dataset, JsonParser jsonParser, String dictionaryKey,
        ImportState rows) throws IOException {
        rows.inputCount++;
        BusinessAssert.isTrue(rows.inputCount <= warframeCommunityProperties.getMaxRecords(),
            WarframeManagementErrorCode.IMPORT_FILE_TOO_LARGE);
        if (jsonParser.currentToken() != JsonToken.START_OBJECT) {
            jsonParser.skipChildren();
            addIssue(rows, dictionaryKey, null, CommunityInputErrorCode.RECORD_OBJECT_REQUIRED.getMessage());
            return;
        }
        try (TokenBuffer buffer = new TokenBuffer(jsonParser)) {
            // 先完整消费一条记录；语法损坏在此直接失败，字段错误才允许继续读取下一条。
            buffer.copyCurrentStructure(jsonParser);
            try {
                bindRow(dataset, buffer, dictionaryKey, rows);
            } catch (JsonMappingException exception) {
                // 只展示当前白名单中的字段名，拒绝回显上游任意未知字段/凭据。
                String field = exception.getPath().stream().map(reference -> reference.getFieldName())
                    .filter(name -> dataset.fields().contains(name) || "key".equals(name)).findFirst().orElse(null);
                addIssue(rows, dictionaryKey, field, "字段类型或名称无效");
            } catch (BusinessException exception) {
                addIssue(rows, dictionaryKey, null, exception.getMessage());
            }
        }
    }

    /**
     * 绑定并校验一条已完整读取的记录。
     *
     * @param dataset 人工资料类型。
     * @param buffer 当前记录的独立输入缓冲。
     * @param dictionaryKey 字典容器给出的稳定业务键。
     * @param rows 本次调用私有的解析状态。
     * @throws IOException 字段绑定或缓冲读取失败时抛出。
     */
    private void bindRow(WarframeCommunityDataset dataset, TokenBuffer buffer, String dictionaryKey, ImportState rows)
        throws IOException {
        String explicitKey = null;
        try (JsonParser keys = buffer.asParserOnFirstToken()) {
            while (keys.nextToken() != JsonToken.END_OBJECT) {
                String field = keys.currentName();
                keys.nextToken();
                if ("key".equals(field)) {
                    check(keys.currentToken() == JsonToken.VALUE_STRING, CommunityInputErrorCode.EXPLICIT_KEY_INVALID);
                    explicitKey = keys.getText();
                }
                keys.skipChildren();
            }
        }
        Class<? extends WarframeCommunityInputDTO> type = switch (dataset) {
            case ALIAS -> WarframeCommunityRecordDTO.AliasDTO.class;
            case TERM -> WarframeCommunityRecordDTO.TermDTO.class;
            case ARBITRATION_ESSENCE -> WarframeCommunityRecordDTO.EssenceDTO.class;
            case RIVEN_ALIAS -> WarframeCommunityRecordDTO.RivenAliasDTO.class;
            case RIVEN_SPLICE -> WarframeCommunityRecordDTO.RivenSpliceDTO.class;
            case REFERENCE_MAPPING -> WarframeCommunityRecordDTO.ReferenceMappingDTO.class;
            case DESCENDIA_REWARD -> WarframeCommunityRecordDTO.DescendiaRewardDTO.class;
        };
        WarframeCommunityInputDTO warframeCommunityInput;
        try (JsonParser input = buffer.asParserOnFirstToken()) {
            warframeCommunityInput = inputMapper.readerFor(type).with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .without(DeserializationFeature.ACCEPT_FLOAT_AS_INT).readValue(input);
        }
        String naturalKey = switch (warframeCommunityInput) {
            case WarframeCommunityRecordDTO.AliasDTO item -> {
                text(item.aliasName(), "aliasName", false);
                text(item.targetName(), "targetName", false);
                check(!WarframeCommunityMappingScope.usesMappingPrefix(item.aliasName()),
                    CommunityInputErrorCode.MAPPING_IN_ALIAS_OR_TERM);
                yield item.aliasName();
            }
            case WarframeCommunityRecordDTO.TermDTO item -> {
                text(item.englishText(), "englishText", false);
                text(item.chineseText(), "chineseText", false);
                String group = item.termGroup() == null ? "" : item.termGroup();
                text(group, "termGroup", true);
                check(!WarframeCommunityMappingScope.usesMappingGroup(group),
                    CommunityInputErrorCode.MAPPING_IN_ALIAS_OR_TERM);
                if (WarframeCommunityDataset.WIKI_TERM_GROUP.equalsIgnoreCase(group)) {
                    warframeCommunityInput = new WarframeCommunityRecordDTO.TermDTO(
                        WarframeCommunityDataset.WIKI_TERM_GROUP, item.englishText(), item.chineseText());
                    yield WarframeCommunityDataset.WIKI_TERM_GROUP + ":" + item.chineseText();
                }
                warframeCommunityInput =
                    new WarframeCommunityRecordDTO.TermDTO(group, item.englishText(), item.chineseText());
                yield group + ":" + item.englishText();
            }
            case WarframeCommunityRecordDTO.EssenceDTO item -> {
                text(item.nodeKey(), "nodeKey", false);
                text(item.nodeName(), "nodeName", false);
                check(
                    (item.essenceAmount() == null || item.essenceAmount() >= 0)
                        && (item.essenceAmount() != null || item.efficiencyGrade() != null),
                    CommunityInputErrorCode.ESSENCE_AMOUNT_INVALID);
                yield item.nodeKey();
            }
            case WarframeCommunityRecordDTO.RivenAliasDTO item -> {
                text(item.attributeCode(), "attributeCode", false);
                text(item.aliasName(), "aliasName", false);
                check(RIVEN_ATTRIBUTE_PATTERN.matcher(item.attributeCode()).matches(),
                    CommunityInputErrorCode.RIVEN_ATTRIBUTE_COMBINATION_INVALID);
                String[] codes = item.attributeCode().split("[+]");
                check(Arrays.stream(codes).distinct().count() == codes.length,
                    CommunityInputErrorCode.RIVEN_ATTRIBUTE_DUPLICATE);
                Arrays.sort(codes);
                warframeCommunityInput =
                    new WarframeCommunityRecordDTO.RivenAliasDTO(String.join("+", codes), item.aliasName());
                yield item.aliasName();
            }
            case WarframeCommunityRecordDTO.RivenSpliceDTO item -> {
                check(
                    WarframeRivenSpliceFamily.supports(item.weaponFamily()) && spliceCode(item.firstAttribute())
                        && spliceCode(item.secondAttribute()) && spliceCode(item.resultAttribute())
                        && !item.firstAttribute().equals(item.secondAttribute())
                        && !item.resultAttribute().equals(item.firstAttribute())
                        && !item.resultAttribute().equals(item.secondAttribute()),
                    CommunityInputErrorCode.RIVEN_SPLICE_INVALID);
                String[] pair = {item.firstAttribute(), item.secondAttribute()};
                Arrays.sort(pair);
                warframeCommunityInput = new WarframeCommunityRecordDTO.RivenSpliceDTO(item.weaponFamily(), pair[0],
                    pair[1], item.resultAttribute());
                yield item.weaponFamily() + ":" + String.join("+", pair);
            }
            case WarframeCommunityRecordDTO.ReferenceMappingDTO item -> {
                text(item.mappingScope(), "mappingScope", false);
                text(item.sourceKey(), "sourceKey", false);
                text(item.targetKey(), "targetKey", false);
                Optional<WarframeCommunityMappingScope> scope =
                    WarframeCommunityMappingScope.fromCode(item.mappingScope());
                check(scope.filter(candidate -> candidate.acceptsTarget(item.targetKey())).isPresent(),
                    CommunityInputErrorCode.REFERENCE_MAPPING_INVALID);
                yield item.mappingScope() + ":" + item.sourceKey();
            }
            case WarframeCommunityRecordDTO.DescendiaRewardDTO item -> {
                text(item.label(), "label", false);
                text(item.officialPoolKey(), "officialPoolKey", false);
                text(item.expectedPoolName(), "expectedPoolName", false);
                text(item.sourceUrl(), "sourceUrl", false);
                if (item.note() != null)
                    text(item.note(), "note", true);
                check(
                    item.floorNumber() != null && item.floorNumber() >= 1 && item.floorNumber() <= 21
                        && ("normal".equals(item.difficulty()) || "steelPath".equals(item.difficulty()))
                        && (item.itemCountOverride() == null || item.itemCountOverride() > 0)
                        && item.guaranteed() != null && item.sourceUrl().startsWith("https://www.warframe.com/"),
                    CommunityInputErrorCode.DESCENDIA_MAPPING_INVALID);
                yield item.difficulty() + ":" + item.floorNumber();
            }
        };
        String key = explicitKey != null ? explicitKey : dictionaryKey != null ? dictionaryKey : naturalKey;
        check(dataset != WarframeCommunityDataset.RIVEN_SPLICE || naturalKey.equals(key),
            CommunityInputErrorCode.RIVEN_SPLICE_INVALID);
        check(dataset != WarframeCommunityDataset.DESCENDIA_REWARD || naturalKey.equals(key),
            CommunityInputErrorCode.DESCENDIA_MAPPING_INVALID);
        check(CharSequenceUtil.isNotBlank(key) && key.length() <= MAX_RECORD_KEY_LENGTH,
            CommunityInputErrorCode.RECORD_KEY_INVALID);
        check(!rows.records.containsKey(key), CommunityInputErrorCode.RECORD_KEY_DUPLICATE);
        rows.records.put(key, warframeCommunityInput);
    }

    /**
     * 统计无效记录并在配置容量内保留错误，不让错误报告随文件无限增长。
     *
     * @param rows 本次解析状态。
     * @param key 已知的字典业务键，其他容器为 null。
     * @param field Jackson 给出的字段路径，业务约束错误可为空。
     * @param message 可向维护人员展示的修正原因。
     */
    private void addIssue(ImportState rows, String key, String field, String message) {
        rows.invalidCount++;
        if (rows.issues.size() < warframeCommunityProperties.getMaxValidationIssues())
            rows.issues.add(new WarframeCommunityImportIssueDTO(rows.inputCount, key, field, message));
    }

    /** 只属于一次解析调用，禁止跨导入复用可变状态。 */
    private static boolean spliceCode(String code) {
        return code != null && code.matches("[a-z0-9_/]{1,100}") && !Set.of("has", "none").contains(code);
    }

    private static final class ImportState {
        private final Map<String, WarframeCommunityInputDTO> records = new LinkedHashMap<>();
        private final List<WarframeCommunityImportIssueDTO> issues = new ArrayList<>();
        private int inputCount;
        private int invalidCount;
    }

    /**
     * 校验固定的文本字段，不容许 Jackson 宽松转换掩盖空值。
     *
     * @param value 待校验或规范化的文本。
     * @param field 已经声明的字段或字段标识。
     * @param blankAllowed 空白允许。
     */
    private static void text(String value, String field, boolean blankAllowed) {
        // 字段名仅由本类的固定 DTO 访问器传入，不接受 JSON 中的任意字段名。
        BusinessAssert.isTrue(
            value != null && value.length() <= MAX_FIELD_LENGTH && (blankAllowed || CharSequenceUtil.isNotBlank(value)),
            CommunityInputErrorCode.FIELD_INVALID, CommunityInputErrorCode.FIELD_INVALID.getMessage().formatted(field));
    }

    /**
     * 输入合同错误使用稳定的社区导入错误码。
     *
     * @param condition 条件。
     * @param errorCode 对应输入失败的稳定错误码。
     */
    private static void check(boolean condition, ErrorCode errorCode) {
        BusinessAssert.isTrue(condition, errorCode);
    }
}
