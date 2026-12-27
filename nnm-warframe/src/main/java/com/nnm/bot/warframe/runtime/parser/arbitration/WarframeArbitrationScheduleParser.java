package com.nnm.bot.warframe.runtime.parser.arbitration;

import cn.hutool.core.text.CharSequenceUtil;
import cn.hutool.core.util.ObjUtil;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nnm.bot.warframe.persistent.official.pojo.dto.worldstate.WarframeWorldStateCodebookEntryDTO;
import com.nnm.bot.warframe.persistent.official.service.worldstate.WarframeWorldStateCodebookService;
import com.nnm.bot.warframe.runtime.config.arbitration.WarframeArbitrationSourceProperties;
import com.nnm.bot.warframe.runtime.config.arbitration.WarframeArbitrationProperties;
import com.nnm.bot.warframe.runtime.config.jackson.WarframeInputBinding;
import com.nnm.bot.warframe.runtime.pojo.dto.arbitration.ArbitrationScheduleEntryDTO;
import com.nnm.bot.warframe.runtime.rawdata.arbitration.ArbitrationScheduleRawData;
import com.nnm.bot.warframe.runtime.rawdata.arbitration.ArbitrationScheduleRawData.EntryRawData;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import org.springframework.stereotype.Component;
import java.util.Map;
import java.util.Map.Entry;

@Component
public class WarframeArbitrationScheduleParser {

    @Resource
    private ObjectMapper objectMapper;
    @Resource
    private WarframeArbitrationSourceProperties warframeArbitrationSourceProperties;
    @Resource
    private WarframeWorldStateCodebookService warframeWorldStateCodebookService;
    @Resource
    private Clock warframeClock;
    @Resource
    private WarframeArbitrationProperties warframeArbitrationProperties;

    /** 独立绑定器只校验该输入，不影响共用的 HTTP 序列化配置。 */
    private ObjectMapper inputMapper;

    /**
     * 初始化组件在运行期间复用的状态。
     */
    @PostConstruct
    void initialize() {
        inputMapper = WarframeInputBinding.strictMapper(objectMapper);
    }

    /**
     * 将外部输入解析为明确的业务数据对象。
     *
     * @param payload 外部响应或消息的载荷。
     * @return 按当前条件筛选或转换后的数据集合。
     */
    public List<ArbitrationScheduleEntryDTO> parse(String payload) {
        if (CharSequenceUtil.isBlank(payload)) {
            throw new IllegalArgumentException("Empty arbitration schedule");
        }
        String body = CharSequenceUtil.trim(payload);
        return body.startsWith("[") || body.startsWith("{") ? parseJson(body) : parseText(body);
    }

    /**
     * 将 JSON 协议响应绑定为明确的记录类型。
     *
     * @param body 外部接口返回的响应正文。
     * @return 按当前条件筛选或转换后的数据集合。
     */
    private List<ArbitrationScheduleEntryDTO> parseJson(String body) {
        try {
            List<EntryRawData> rows =
                body.startsWith("[") ? inputMapper.readerForListOf(EntryRawData.class).readValue(body)
                    : inputMapper.readValue(body, ArbitrationScheduleRawData.class).getEntries();
            if (rows == null)
                throw new IllegalArgumentException("仲裁排期集合缺失");
            List<ArbitrationScheduleEntryDTO> entries = new ArrayList<>();
            Set<String> ids = new HashSet<>();
            Set<Instant> activations = new HashSet<>();
            Instant windowStart = windowStart();
            Instant windowEnd = windowStart.plus(warframeArbitrationSourceProperties.getDataWindow());
            for (EntryRawData entryRawData : rows) {
                if (ObjUtil.isNull(entryRawData))
                    throw new IllegalArgumentException("仲裁排期包含空记录");
                Instant activation = instant(entryRawData.getActivation(), "activation");
                if (activation.isBefore(windowStart) || !activation.isBefore(windowEnd))
                    continue;
                Instant expiry = instant(entryRawData.getExpiry(), "expiry");
                if (!Duration.between(activation, expiry).equals(Duration.ofHours(1)))
                    throw new IllegalArgumentException("Invalid arbitration interval at " + activation);
                String id = required(entryRawData.getId(), "id", 100);
                if (!ids.add(id) || !activations.add(activation))
                    throw new IllegalArgumentException("Invalid or duplicate arbitration interval: " + id);
                String node = display(entryRawData.getNodeZh(), entryRawData.getNode(), "node", 200);
                String mission =
                    display(entryRawData.getMissionTypeZh(), entryRawData.getMissionType(), "missionType", 100);
                String enemy = display(entryRawData.getFactionZh(), entryRawData.getFaction(), "faction", 100);
                String planet = display(entryRawData.getPlanetZh(), entryRawData.getPlanet(), "planet", 100);
                Map<String, Object> bounds = entryRawData.getBounds();
                entries.add(new ArbitrationScheduleEntryDTO(id, activation, expiry, node, mission, enemy, planet,
                    bounds == null ? "{}" : objectMapper.writeValueAsString(bounds), null, null, null, null, null));
                if (entries.size() > warframeArbitrationSourceProperties.getMaxRecords())
                    throw new IllegalArgumentException("仲裁排期窗口超过记录数上限");
            }
            return entries.stream().sorted(Comparator.comparing(ArbitrationScheduleEntryDTO::activation)).toList();
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("Invalid arbitration schedule JSON", exception);
        }
    }

    /**
     * 按上游文本协议读取并校验每条数据。
     *
     * @param body 外部接口返回的响应正文。
     * @return 按当前条件筛选或转换后的数据集合。
     */
    private List<ArbitrationScheduleEntryDTO> parseText(String body) {
        TreeMap<Instant, String> rows = new TreeMap<>();
        Instant windowStart = windowStart();
        Instant windowEnd = windowStart.plus(warframeArbitrationSourceProperties.getDataWindow());
        int lineNumber = 0;
        for (String rawLine : body.split("\\R", -1)) {
            lineNumber++;
            String line = CharSequenceUtil.trim(rawLine);
            if (CharSequenceUtil.isEmpty(line) || line.startsWith("#") || line.startsWith("//"))
                continue;
            String[] columns = line.split(",", -1);
            if (columns.length != 2 || CharSequenceUtil.isBlank(columns[0]) || CharSequenceUtil.isBlank(columns[1])) {
                throw new IllegalArgumentException("Invalid arbitration line " + lineNumber);
            }
            try {
                Instant activation = Instant.ofEpochSecond(Long.parseLong(CharSequenceUtil.trim(columns[0])));
                if (activation.getEpochSecond() <= 0) {
                    throw new IllegalArgumentException("Invalid or duplicate arbitration time at line " + lineNumber);
                }
                if (activation.isBefore(windowStart) || !activation.isBefore(windowEnd))
                    continue;
                if (rows.putIfAbsent(activation, CharSequenceUtil.trim(columns[1])) != null
                    || rows.size() > warframeArbitrationSourceProperties.getMaxRecords())
                    throw new IllegalArgumentException("Invalid or duplicate arbitration time at line " + lineNumber);
            } catch (NumberFormatException exception) {
                throw new IllegalArgumentException("Invalid arbitration timestamp at line " + lineNumber, exception);
            }
        }
        List<ArbitrationScheduleEntryDTO> entries = new ArrayList<>(rows.size());
        for (Entry<Instant, String> row : rows.entrySet())
            entries.add(resolveTextEntry(row.getKey(), row.getValue()));
        return List.copyOf(entries);
    }

    /** @return 仲裁展示时区的今日零点，作为本次数据窗口起点。 */
    private Instant windowStart() {
        return LocalDate.ofInstant(warframeClock.instant(), warframeArbitrationProperties.getZone())
            .atStartOfDay(warframeArbitrationProperties.getZone()).toInstant();
    }

    /**
     * 结合已采纳的节点代码簿，将文本排期转换为完整仲裁记录。
     *
     * @param activation 开始时间。
     * @param nodeReference 节点引用。
     * @return 仲裁排期条目对象。
     */
    private ArbitrationScheduleEntryDTO resolveTextEntry(Instant activation, String nodeReference) {
        WarframeWorldStateCodebookEntryDTO node = warframeWorldStateCodebookService.findNode(nodeReference)
            .orElseThrow(() -> new IllegalArgumentException("Unknown arbitration node: " + nodeReference));
        WarframeWorldStateCodebookEntryDTO mission =
            warframeWorldStateCodebookService.findMissionType(node.relatedReference()).orElseThrow(
                () -> new IllegalArgumentException("Unknown arbitration mission type: " + node.relatedReference()));
        WarframeWorldStateCodebookEntryDTO faction =
            warframeWorldStateCodebookService.findFaction(node.factionReference()).orElseThrow(
                () -> new IllegalArgumentException("Unknown arbitration faction: " + node.factionReference()));
        String planet = extractPlanet(node.displayName());
        if (CharSequenceUtil.isBlank(planet))
            throw new IllegalArgumentException("Arbitration node has no planet: " + nodeReference);
        return new ArbitrationScheduleEntryDTO("arbys:" + activation.getEpochSecond(), activation,
            activation.plus(Duration.ofHours(1)), node.displayName(), mission.displayName(), faction.displayName(),
            planet, "{}", nodeReference, null, null, null, null);
    }

    /**
     * 只根据保留的静态引用重建显示字段，不下载仲裁排期。
     *
     * @param entries 当前查询范围内的有效排期。
     * @return 由当前静态代码表解释的查询投影。
     */
    public List<ArbitrationScheduleEntryDTO> reproject(List<ArbitrationScheduleEntryDTO> entries) {
        return entries.stream().map(entry -> {
            if (entry.nodeReference() == null)
                return entry;
            WarframeWorldStateCodebookEntryDTO node =
                warframeWorldStateCodebookService.findNode(entry.nodeReference()).orElse(null);
            if (ObjUtil.isNull(node))
                return entry;
            WarframeWorldStateCodebookEntryDTO mission =
                warframeWorldStateCodebookService.findMissionType(node.relatedReference()).orElse(null);
            WarframeWorldStateCodebookEntryDTO faction =
                warframeWorldStateCodebookService.findFaction(node.factionReference()).orElse(null);
            String planet = extractPlanet(node.displayName());
            return new ArbitrationScheduleEntryDTO(entry.id(), entry.activation(), entry.expiry(), node.displayName(),
                ObjUtil.isNull(mission) ? entry.missionType() : mission.displayName(),
                ObjUtil.isNull(faction) ? entry.enemy() : faction.displayName(),
                CharSequenceUtil.isBlank(planet) ? entry.planet() : planet, entry.boundsJson(), entry.nodeReference(),
                entry.essenceAmount(), entry.upperQuartileAmount(), entry.sampleCount(), entry.efficiencyGrade());
        }).toList();
    }

    /**
     * 字符串已由 Jackson 按字段绑定，业务层只检查时间和长度。
     *
     * @param value 待校验或规范化的文本。
     * @param field 已经声明的字段或字段标识。
     * @return 时间点对象。
     */
    private Instant instant(String value, String field) {
        return Instant.parse(required(value, field, 40));
    }

    /**
     * 校验必填文本和最大长度。
     *
     * @param value 待校验或规范化的文本。
     * @param field 已经声明的字段或字段标识。
     * @param maxLength 最大长度。
     * @return 校验必填文本和最大长度对应的文本。
     */
    private String required(String value, String field, int maxLength) {
        if (CharSequenceUtil.isBlank(value) || value.length() > maxLength) {
            throw new IllegalArgumentException("仲裁字段为空或过长：" + field);
        }
        return CharSequenceUtil.trim(value);
    }

    /**
     * 优先选择有效本地化文本并校验显示字段。
     *
     * @param localized 本地化。
     * @param original 原始。
     * @param field 已经声明的字段或字段标识。
     * @param maxLength 最大长度。
     * @return 优先选择有效本地化文本并校验显示字段对应的文本。
     */
    private String display(String localized, String original, String field, int maxLength) {
        return required(CharSequenceUtil.isNotBlank(localized) ? localized : original, field, maxLength);
    }

    /**
     * 从明确包含星球括号的节点显示名提取星球名称。
     *
     * @param nodeName 节点名称。
     * @return 从明确包含星球括号的节点显示名提取星球名称对应的文本。
     */
    private static String extractPlanet(String nodeName) {
        String normalized = nodeName.replace('（', '(').replace('）', ')');
        int opening = normalized.lastIndexOf('(');
        return opening >= 0 && normalized.endsWith(")")
            ? CharSequenceUtil.trim(normalized.substring(opening + 1, normalized.length() - 1)) : "";
    }
}
