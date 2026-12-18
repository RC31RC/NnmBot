package com.nnm.bot.warframe.persistent.curated.service.worldstate.impl;

import cn.hutool.core.util.StrUtil;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeCircuitRotationTrack;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeCommunityErrorCode;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.worldstate.WarframeCircuitWeekDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.entity.worldstate.WarframeCommunityCircuitWeek;
import com.nnm.bot.warframe.persistent.curated.pojo.vo.worldstate.WarframeCircuitWeekVO;
import com.nnm.bot.warframe.persistent.curated.pojo.vo.worldstate.WarframeCircuitWeekVO.ChoiceVO;
import com.nnm.bot.warframe.persistent.curated.repository.worldstate.WarframeCommunityCircuitWeekRepository;
import com.nnm.bot.warframe.persistent.curated.service.worldstate.WarframeCircuitRotationService;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameIndexDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.service.image.WarframeImageResolver;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialLookupService;
import com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialValues;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.CircuitChoiceDTO;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeWorldStateService;
import jakarta.annotation.Resource;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 编辑社区配置，并用官方快照核对本周选择，无法唯一核对时保留相对周次。 */
@Service
public class WarframeCircuitRotationServiceImpl implements WarframeCircuitRotationService {
    private static final int MAX_WEEK = 104;
    private static final int MAX_CHOICES = 12;
    private static final int CHOICE_RESULT_LIMIT = 30;
    private static final int DAYS_PER_WEEK = 7;

    /** 保存有顺序的社区周配置。 */
    @Resource
    private WarframeCommunityCircuitWeekRepository warframeCommunityCircuitWeekRepository;
    /** 按战甲或武器域验证稳定身份并取展示名。 */
    @Resource
    private WarframeOfficialLookupService warframeOfficialLookupService;
    /** 统一转换已采纳战甲与武器的图标引用。 */
    @Resource
    private WarframeImageResolver warframeImageResolver;
    /** 提供官方实时的当前候选。 */
    @Resource
    private WarframeWorldStateService warframeWorldStateService;
    /** 比较候选的有效期并记录编辑时间。 */
    @Resource
    private Clock warframeClock;

    /** {@inheritDoc} */
    @Override
    public List<WarframeCircuitWeekVO> timeline() {
        List<WarframeCommunityCircuitWeek> weeks =
            warframeCommunityCircuitWeekRepository.findAllByOrderByTrackAscWeekNumberAsc();
        WorldStateDTO worldState = warframeWorldStateService.getCurrentState();
        Instant now = warframeClock.instant();
        List<WarframeCircuitWeekVO> timeline = new ArrayList<>();
        for (WarframeCircuitRotationTrack track : WarframeCircuitRotationTrack.values()) {
            List<WarframeCommunityCircuitWeek> trackWeeks =
                weeks.stream().filter(week -> week.getTrack() == track).toList();
            if (trackWeeks.isEmpty())
                continue;
            WarframeOfficialNameIndexDTO names = warframeOfficialLookupService.nameIndex(track.getItemDomain());
            CircuitChoiceDTO active = currentChoice(worldState, track, now);
            int currentWeek = matchedWeek(trackWeeks, names, active);
            boolean hasSchedule = currentWeek != 0 && contiguous(trackWeeks);
            Set<String> itemKeys =
                trackWeeks.stream().flatMap(week -> week.getItemKeys().stream()).collect(Collectors.toSet());
            Map<String, WarframeOfficialRecordReadDTO> details =
                warframeOfficialLookupService.records(track.getItemDomain(), itemKeys);
            for (WarframeCommunityCircuitWeek week : trackWeeks) {
                boolean current = week.getWeekNumber() == currentWeek;
                int offset = Math.floorMod(week.getWeekNumber() - currentWeek, trackWeeks.size());
                Instant expectedStart = current ? active.activation()
                    : hasSchedule ? active.expiry().plus((long)(offset - 1) * DAYS_PER_WEEK, ChronoUnit.DAYS) : null;
                timeline.add(new WarframeCircuitWeekVO(track, week.getWeekNumber(), week.getVersion(),
                    week.getItemKeys().stream()
                        .map(key -> choice(key, findItem(track, names, key), details.get(key.toLowerCase(Locale.ROOT))))
                        .toList(),
                    current, expectedStart));
            }
        }
        return List.copyOf(timeline);
    }

    /** {@inheritDoc} */
    @Override
    public List<String> nextItems(WarframeCircuitRotationTrack track, CircuitChoiceDTO current) {
        if (current == null || !track.acceptsCategory(current.category())
            || !isActive(current, warframeClock.instant()))
            return List.of();
        List<WarframeCommunityCircuitWeek> weeks =
            warframeCommunityCircuitWeekRepository.findAllByTrackOrderByWeekNumberAsc(track);
        if (weeks.size() < 2 || !contiguous(weeks))
            return List.of();
        WarframeOfficialNameIndexDTO names = warframeOfficialLookupService.nameIndex(track.getItemDomain());
        int currentWeek = matchedWeek(weeks, names, current);
        return currentWeek == 0 ? List.of() : List.copyOf(weeks.get(currentWeek % weeks.size()).getItemKeys());
    }

    /** {@inheritDoc} */
    @Override
    public List<ChoiceVO> choices(WarframeCircuitRotationTrack track, String keyword) {
        String search = WarframeNameNormalizer.item(keyword);
        return warframeOfficialLookupService.nameIndex(track.getItemDomain()).items().values().stream()
            .filter(item -> WarframeNameNormalizer.item(item.localizedName()).contains(search)
                || WarframeNameNormalizer.item(item.officialName()).contains(search))
            .map(item -> choice(item.bkey(), item, null))
            .sorted(Comparator.comparing(ChoiceVO::name).thenComparing(ChoiceVO::key)).limit(CHOICE_RESULT_LIMIT)
            .toList();
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public void save(WarframeCircuitWeekDTO warframeCircuitWeekDTO) {
        BusinessAssert.isTrue(warframeCircuitWeekDTO.track() != null && warframeCircuitWeekDTO.weekNumber() >= 1
            && warframeCircuitWeekDTO.weekNumber() <= MAX_WEEK, WarframeCommunityErrorCode.CIRCUIT_WEEK_INVALID);
        List<String> itemKeys = warframeCircuitWeekDTO.itemKeys();
        BusinessAssert.isTrue(itemKeys != null && !itemKeys.isEmpty() && itemKeys.size() <= MAX_CHOICES
            && itemKeys.stream().allMatch(StrUtil::isNotBlank), WarframeCommunityErrorCode.CIRCUIT_CHOICES_INVALID);
        WarframeCircuitRotationTrack track = warframeCircuitWeekDTO.track();
        WarframeOfficialNameIndexDTO names = warframeOfficialLookupService.nameIndex(track.getItemDomain());
        List<String> identities = itemKeys.stream().map(key -> findItem(track, names, key)).map(item -> {
            BusinessAssert.notNull(item, WarframeCommunityErrorCode.CIRCUIT_CHOICES_INVALID);
            return item.bkey();
        }).toList();
        BusinessAssert.isTrue(new HashSet<>(identities).size() == identities.size(),
            WarframeCommunityErrorCode.CIRCUIT_CHOICES_INVALID);

        WarframeCommunityCircuitWeek week = warframeCommunityCircuitWeekRepository
            .findByTrackAndWeekNumber(track, warframeCircuitWeekDTO.weekNumber()).orElse(null);
        if (week == null) {
            BusinessAssert.isTrue(warframeCircuitWeekDTO.version() == null,
                WarframeCommunityErrorCode.CIRCUIT_WEEK_CONFLICT);
            int last = warframeCommunityCircuitWeekRepository.findFirstByTrackOrderByWeekNumberDesc(track)
                .map(WarframeCommunityCircuitWeek::getWeekNumber).orElse(0);
            BusinessAssert.isTrue(warframeCircuitWeekDTO.weekNumber() == last + 1,
                WarframeCommunityErrorCode.CIRCUIT_WEEK_CONFLICT);
            week = new WarframeCommunityCircuitWeek();
            week.setTrack(track);
            week.setWeekNumber(warframeCircuitWeekDTO.weekNumber());
            week.setRecordKey("circuit:" + track.getCategory() + ":" + warframeCircuitWeekDTO.weekNumber());
        } else {
            BusinessAssert.isTrue(
                warframeCircuitWeekDTO.version() != null && warframeCircuitWeekDTO.version() == week.getVersion(),
                WarframeCommunityErrorCode.CIRCUIT_WEEK_CONFLICT);
        }
        week.setItemKeys(identities);
        week.setUpdatedAt(warframeClock.instant());
        try {
            warframeCommunityCircuitWeekRepository.saveAndFlush(week);
        } catch (OptimisticLockingFailureException | DataIntegrityViolationException failure) {
            throw new BusinessException(WarframeCommunityErrorCode.CIRCUIT_WEEK_CONFLICT, failure);
        }
    }

    /** 仅使用有效期内的官方轮次。 */
    private static CircuitChoiceDTO currentChoice(WorldStateDTO state, WarframeCircuitRotationTrack track,
        Instant now) {
        if (state == null)
            return null;
        return state.circuitChoices().stream()
            .filter(choice -> track.acceptsCategory(choice.category()) && isActive(choice, now))
            .max(Comparator.comparing(CircuitChoiceDTO::activation)).orElse(null);
    }

    /** 回廊生效区间为左闭右开，跨周后旧快照不能继续作为预测锚点。 */
    private static boolean isActive(CircuitChoiceDTO choice, Instant now) {
        return choice.activation() != null && !now.isBefore(choice.activation()) && choice.expiry() != null
            && now.isBefore(choice.expiry());
    }

    /** 只有一个完整配置与官方当前候选吻合时才建立周次锚点。 */
    private static int matchedWeek(List<WarframeCommunityCircuitWeek> weeks, WarframeOfficialNameIndexDTO names,
        CircuitChoiceDTO active) {
        if (active == null || active.choices().isEmpty())
            return 0;
        List<WarframeCommunityCircuitWeek> matches =
            weeks.stream().filter(week -> matchesChoice(week, names, active)).limit(2).toList();
        return matches.size() == 1 ? matches.getFirst().getWeekNumber() : 0;
    }

    /** 禁止跳过缺失的周编号或把残缺配置当成完整循环。 */
    private static boolean contiguous(List<WarframeCommunityCircuitWeek> weeks) {
        return IntStream.range(0, weeks.size()).allMatch(index -> weeks.get(index).getWeekNumber() == index + 1);
    }

    /** 用完整候选集合对照本周，使次序差异不会影响识别。 */
    private static boolean matchesChoice(WarframeCommunityCircuitWeek week, WarframeOfficialNameIndexDTO names,
        CircuitChoiceDTO active) {
        if (week.getItemKeys().size() != active.choices().size())
            return false;
        Set<String> officialChoices = active.choices().stream()
            .map(WarframeCircuitRotationServiceImpl::normalizedChoice).collect(Collectors.toSet());
        if (officialChoices.contains("") || officialChoices.size() != active.choices().size())
            return false;
        Set<String> unmatched = new HashSet<>(officialChoices);
        return week.getItemKeys().stream().allMatch(key -> {
            if (unmatched.remove(normalizedChoice(key)))
                return true;
            WarframeOfficialNameDTO item = findItem(week.getTrack(), names, key);
            return item != null && (unmatched.remove(normalizedChoice(item.officialName()))
                || unmatched.remove(normalizedChoice(item.localizedName())));
        });
    }

    /** 对齐协议连写、空格以及游戏名称中的 &。 */
    private static String normalizedChoice(String name) {
        return WarframeNameNormalizer.item(StrUtil.emptyIfNull(name).replace("&", "and"));
    }

    /** 查询当前轨道允许使用的官方稳定身份。 */
    private static WarframeOfficialNameDTO findItem(WarframeCircuitRotationTrack track,
        WarframeOfficialNameIndexDTO names, String key) {
        return names.items().get(WarframeOfficialNameIndexDTO.identity(track.getItemDomain().domainCode(), key));
    }

    /** 按中文名、英文名、原始键顺序展示，配图仅取同一身份的静态资料。 */
    private ChoiceVO choice(String key, WarframeOfficialNameDTO warframeOfficialNameDTO,
        WarframeOfficialRecordReadDTO record) {
        if (warframeOfficialNameDTO == null)
            return new ChoiceVO(key, key, null, null);
        String imageUrl = adoptedIcon(record);
        return new ChoiceVO(key,
            StrUtil.blankToDefault(warframeOfficialNameDTO.localizedName(),
                StrUtil.blankToDefault(warframeOfficialNameDTO.officialName(), key)),
            warframeOfficialNameDTO.officialName(), imageUrl);
    }

    /** 优先显示物品自带的公开地址，其次从已采纳的图片表解析图标路径。 */
    private String adoptedIcon(WarframeOfficialRecordReadDTO record) {
        if (record == null)
            return null;
        String imageUrl = WarframeOfficialValues.iconUrl(record.data());
        if (!StrUtil.startWith(imageUrl, "https://"))
            imageUrl = warframeImageResolver.resolve(WarframeOfficialValues.icon(record.data()), null);
        return StrUtil.startWith(imageUrl, "https://") ? imageUrl : null;
    }
}
