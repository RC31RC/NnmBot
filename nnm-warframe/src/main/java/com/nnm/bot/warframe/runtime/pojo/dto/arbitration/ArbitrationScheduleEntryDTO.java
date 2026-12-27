package com.nnm.bot.warframe.runtime.pojo.dto.arbitration;

import java.time.Instant;
import java.util.stream.Stream;

/**
 * 仲裁运行时解析与内存查询共用的不可变排期行。
 *
 * @param id 上游排期身份；不是数据库自增 ID
 * @param activation 开始时刻，含此边界，也是排期快照中的小时身份
 * @param expiry 结束时刻，不含此边界
 * @param node 经代码簿解析的节点显示名
 * @param missionType 经代码簿解析的任务类型，用于高效筛选
 * @param enemy 经代码簿解析的敌方阵营
 * @param planet 经代码簿解析的星球，用于高效筛选
 * @param nodeReference 文本上游的原始星图键；直接给出展示字段的 JSON 上游为空
 * @param boundsJson 上游边界信息；arbys.txt 未提供时保留空对象，不推算补造
 * @param essenceAmount 公开战绩的每小时精华中位数；没有可信估值时为空
 * @param upperQuartileAmount 每小时收益第 75 百分位，样本不足时为空
 * @param sampleCount 该节点的去重战绩数，未提供场数时为空
 * @param efficiencyGrade 社区评级代码；没有评级资料时为空
 */
public record ArbitrationScheduleEntryDTO(String id, Instant activation, Instant expiry, String node,
    String missionType, String enemy, String planet, String boundsJson, String nodeReference, Integer essenceAmount,
    Integer upperQuartileAmount, Integer sampleCount, String efficiencyGrade) {

    /**
     * @return 仲裁命令允许检索的节点、任务、阵营和星球显示名
     */
    public Stream<String> filterLabels() {
        return Stream.of(node, missionType, enemy, planet);
    }

    /**
     * 添加当前节点的战绩统计，不改变原始排期字段。
     *
     * @param amount 精华每小时估值。
     * @param upperQuartile 高效收益。
     * @param samples 统计样本数。
     * @param grade 战绩效率评级。
     * @return 附带战绩统计的排期行。
     */
    public ArbitrationScheduleEntryDTO withRating(Integer amount, Integer upperQuartile, Integer samples,
        String grade) {
        return new ArbitrationScheduleEntryDTO(id, activation, expiry, node, missionType, enemy, planet, boundsJson,
            nodeReference, amount, upperQuartile, samples, grade);
    }
}
