package com.nnm.bot.warframe.runtime.service.arbitration.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.text.CharSequenceUtil;
import cn.hutool.core.util.ObjUtil;
import com.nnm.bot.common.response.PageResult;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityRecordDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityRecordDTO.EssenceDTO;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeCommunityCatalogService;
import com.nnm.bot.warframe.runtime.cache.arbitration.WarframeArbitrationSnapshotStore;
import com.nnm.bot.warframe.runtime.cache.arbitration.WarframeArbitrationSnapshotStore.Snapshot;
import com.nnm.bot.warframe.runtime.config.arbitration.WarframeArbitrationProperties;
import com.nnm.bot.warframe.runtime.config.arbitration.WarframeArbitrationSourceProperties;
import com.nnm.bot.warframe.runtime.constant.ArbitrationConstants.QueryType;
import com.nnm.bot.warframe.runtime.constant.WarframeArbitrationErrorCode;
import com.nnm.bot.warframe.runtime.parser.arbitration.WarframeArbitrationScheduleParser;
import com.nnm.bot.warframe.runtime.pojo.dto.arbitration.ArbitrationScheduleDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.arbitration.ArbitrationScheduleEntryDTO;
import com.nnm.bot.warframe.runtime.pojo.query.arbitration.WarframeArbitrationQuery;
import com.nnm.bot.warframe.runtime.pojo.vo.arbitration.WarframeArbitrationManagementVO;
import com.nnm.bot.warframe.runtime.pojo.vo.arbitration.WarframeArbitrationManagementVO.EntryVO;
import com.nnm.bot.warframe.runtime.service.arbitration.WarframeArbitrationService;
import jakarta.annotation.Resource;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import static com.nnm.bot.warframe.runtime.constant.WarframeRuntimeQueryConstants.DEFAULT_PAGE_SIZE;
import static com.nnm.bot.warframe.runtime.constant.WarframeRuntimeQueryConstants.MAX_PAGE_SIZE;

/** 仲裁视图只读取 JVM 内存快照，并按每次查询的当前时刻重新筛选。 */
@Service
@Slf4j
public class WarframeArbitrationServiceImpl implements WarframeArbitrationService {
    /** 每个 JVM 独立持有最近一次成功刷新的有界内存快照。 */
    @Resource
    private WarframeArbitrationSnapshotStore warframeArbitrationSnapshotStore;
    @Resource
    private WarframeArbitrationScheduleParser warframeArbitrationScheduleParser;
    /** 自然日、预览范围及陈旧提示。 */
    @Resource
    private WarframeArbitrationProperties warframeArbitrationProperties;
    /** 可测试的当前时刻，避免缓存冻结“当前任务”。 */
    @Resource
    private Clock warframeClock;
    @Resource
    private WarframeArbitrationSourceProperties warframeArbitrationSourceProperties;
    @Resource
    private WarframeCommunityCatalogService warframeCommunityCatalogService;

    /**
     * 按真实查询范围筛选最近一次成功的 JVM 内存快照，不在机器人请求中下载来源。
     *
     * @param query 当前业务的查询条件。
     * @return 仲裁排期对象。
     */
    @Override
    public ArbitrationScheduleDTO query(QueryType query) {
        Instant now = warframeClock.instant();
        LocalDate today = now.atZone(warframeArbitrationProperties.getZone()).toLocalDate();
        LocalDate requestedDay = switch (query) {
            case TODAY -> today;
            case TOMORROW -> today.plusDays(1);
            default -> null;
        };
        Instant from =
            requestedDay == null ? now : requestedDay.atStartOfDay(warframeArbitrationProperties.getZone()).toInstant();
        Snapshot snapshot = warframeArbitrationSnapshotStore.current();
        Instant until = switch (query) {
            case CURRENT -> now.plusNanos(1);
            case TODAY, TOMORROW ->
                requestedDay.plusDays(1).atStartOfDay(warframeArbitrationProperties.getZone()).toInstant();
            case COMMAND_TIMELINE -> snapshot.entries().isEmpty() ? now : snapshot.entries().getLast().expiry();
            case UPCOMING -> now.plus(warframeArbitrationProperties.getPreviewDays(), ChronoUnit.DAYS);
        };
        Instant fetchedAt = snapshot.fetchedAt();
        List<ArbitrationScheduleEntryDTO> all = snapshot.entries().stream()
            .filter(entry -> entry.expiry().isAfter(from) && entry.activation().isBefore(until)).toList();
        if (all.stream().anyMatch(entry -> entry.nodeReference() != null)) {
            try {
                all = warframeArbitrationScheduleParser.reproject(all);
            } catch (RuntimeException exception) {
                // 静态资料不可用时保留已解释的有效排期，不触发上游重新下载。
                log.warn("仲裁静态引用重投影失败，使用有效快照", exception);
            }
        }
        // 命令拿完整的自然日或未来时段，具体筛选与展示条数由插件决定。
        List<ArbitrationScheduleEntryDTO> entries = switch (query) {
            case CURRENT -> all.stream().limit(1).toList();
            case UPCOMING -> all.stream().limit(warframeArbitrationProperties.getPreviewLimit()).toList();
            default -> all;
        };
        List<String> notices = new ArrayList<>();
        if (fetchedAt != null && !fetchedAt.plus(warframeArbitrationProperties.getStaleAfter()).isAfter(now)) {
            notices.add("排期已超过刷新周期，显示最近的快照。");
        }
        if (CollUtil.isEmpty(entries))
            notices.add("所查范围暂无已收录排期。");
        else if ((requestedDay != null || query == QueryType.UPCOMING) && !covers(all, from, until))
            notices.add("所查时间范围排期不完整。");
        return new ArbitrationScheduleDTO(withCommunityReferences(entries), String.join(" ", notices), fetchedAt,
            warframeArbitrationProperties.getZone(), now);
    }

    /** {@inheritDoc} 使用排期刷新时去重的内存词表。 */
    @Override
    public boolean recognizesFilterKeywords(List<String> keywords) {
        Set<String> filterLabels = warframeArbitrationSnapshotStore.current().filterLabels();
        return keywords.stream().allMatch(
            keyword -> filterLabels.stream().anyMatch(label -> CharSequenceUtil.containsIgnoreCase(label, keyword)));
    }

    /**
     * 查询快照中的任意时间范围；只对当前页重解释静态引用。
     *
     * @param warframeArbitrationQuery 时间、关键词和分页条件。
     * @return 完整快照元数据及分页后的展示行。
     */
    @Override
    public WarframeArbitrationManagementVO page(WarframeArbitrationQuery warframeArbitrationQuery) {
        int current = ObjUtil.defaultIfNull(warframeArbitrationQuery.current(), 1);
        int size = ObjUtil.defaultIfNull(warframeArbitrationQuery.size(), DEFAULT_PAGE_SIZE);
        BusinessAssert.isTrue(current > 0 && size > 0 && size <= MAX_PAGE_SIZE,
            WarframeArbitrationErrorCode.QUERY_INVALID);
        BusinessAssert.isTrue(
            warframeArbitrationQuery.from() == null || warframeArbitrationQuery.until() == null
                || warframeArbitrationQuery.from().isBefore(warframeArbitrationQuery.until()),
            WarframeArbitrationErrorCode.TIME_RANGE_INVALID);
        String keyword = CharSequenceUtil.trimToEmpty(warframeArbitrationQuery.keyword());
        Snapshot snapshot = warframeArbitrationSnapshotStore.current();
        List<ArbitrationScheduleEntryDTO> matches = snapshot.entries().stream()
            .filter(entry -> warframeArbitrationQuery.from() == null
                || entry.expiry().isAfter(warframeArbitrationQuery.from()))
            .filter(entry -> warframeArbitrationQuery.until() == null
                || entry.activation().isBefore(warframeArbitrationQuery.until()))
            .filter(entry -> CharSequenceUtil.isEmpty(keyword)
                || Stream.of(entry.node(), entry.missionType(), entry.enemy(), entry.planet(), entry.nodeReference())
                    .anyMatch(value -> CharSequenceUtil.containsIgnoreCase(value, keyword)))
            .toList();
        int start = (int)Math.min((current - 1L) * size, matches.size());
        List<ArbitrationScheduleEntryDTO> page = matches.subList(start, Math.min(start + size, matches.size()));
        if (page.stream().anyMatch(entry -> entry.nodeReference() != null)) {
            try {
                page = warframeArbitrationScheduleParser.reproject(page);
            } catch (RuntimeException exception) {
                log.warn("仲裁管理页静态引用重投影失败，保留有效快照", exception);
            }
        }
        page = withCommunityReferences(page);
        List<EntryVO> records = page.stream()
            .map(entry -> new EntryVO(entry.id(), entry.activation(), entry.expiry(), entry.node(), entry.missionType(),
                entry.enemy(), entry.planet(), entry.boundsJson(), entry.nodeReference(), entry.essenceAmount(),
                entry.efficiencyGrade()))
            .toList();
        Instant fetchedAt = snapshot.fetchedAt();
        boolean stale = fetchedAt != null
            && !warframeClock.instant().isBefore(fetchedAt.plus(warframeArbitrationProperties.getStaleAfter()));
        Instant from = CollUtil.isEmpty(snapshot.entries()) ? null : snapshot.entries().getFirst().activation();
        Instant until = CollUtil.isEmpty(snapshot.entries()) ? null : snapshot.entries().getLast().expiry();
        return new WarframeArbitrationManagementVO(fetchedAt != null, stale,
            warframeArbitrationSourceProperties.requestUrl().toString(), fetchedAt, from, until,
            PageResult.of(records, current, size, matches.size()), "第三方预测排期，以游戏内实际任务为准；当前页面只查询本实例快照。");
    }

    /**
     * 连续覆盖检查不补造缺失小时；用于提示预测数据的范围缺口。
     *
     * @param records 待批量处理的业务记录。
     * @param from 转换。
     * @param until 截止时间。
     * @return 满足本方法说明的业务条件时返回真，否则返回假。
     */
    private boolean covers(List<ArbitrationScheduleEntryDTO> records, Instant from, Instant until) {
        Instant end = from;
        for (ArbitrationScheduleEntryDTO record : records) {
            if (record.activation().isAfter(end))
                return false;
            if (record.expiry().isAfter(end))
                end = record.expiry();
        }
        return !end.isBefore(until);
    }

    /** 仅把已入库的节点估值与评级附加到本次结果，不改变上游排期快照。 */
    private List<ArbitrationScheduleEntryDTO> withCommunityReferences(List<ArbitrationScheduleEntryDTO> entries) {
        List<WarframeCommunityRecordDTO<EssenceDTO>> records = warframeCommunityCatalogService.arbitrationEssences();
        if (records.isEmpty())
            return entries;
        Map<String, EssenceDTO> byNode = new LinkedHashMap<>();
        for (WarframeCommunityRecordDTO<EssenceDTO> record : records) {
            EssenceDTO details = record.details();
            String nodeKey = CharSequenceUtil.isNotBlank(details.nodeKey()) ? details.nodeKey() : record.recordKey();
            if (CharSequenceUtil.isNotBlank(nodeKey))
                byNode.putIfAbsent(nodeKey, details);
        }
        return entries.stream().map(entry -> {
            EssenceDTO details = entry.nodeReference() == null ? null : byNode.get(entry.nodeReference());
            if (details == null) {
                details = records.stream().map(WarframeCommunityRecordDTO::details)
                    .filter(value -> CharSequenceUtil.equalsIgnoreCase(value.nodeName(), entry.node())).findFirst()
                    .orElse(null);
            }
            if (details == null)
                return entry;
            String grade = details.efficiencyGrade() == null ? null : details.efficiencyGrade().code();
            return entry.withCommunityReference(details.essenceAmount(), grade);
        }).toList();
    }
}
