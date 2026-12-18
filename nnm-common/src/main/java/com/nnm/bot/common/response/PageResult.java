package com.nnm.bot.common.response;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * 与具体框架无关的分页响应，供各业务模块复用。
 *
 * @param <T> 当前页记录类型
 */
public record PageResult<T>(@JsonPropertyDescription("记录") List<T> records, @JsonPropertyDescription("当前页") int current,
    @JsonPropertyDescription("每页数量") int size, @JsonPropertyDescription("总数量") long total) {

    /**
     * 复制记录列表并校验分页元数据。
     *
     * @param records 当前页记录
     * @param current 从 1 开始的页码
     * @param size 每页记录数
     * @param total 全量记录数
     * @throws IllegalArgumentException 页码小于 1，或数量为负数
     */
    public PageResult {
        records = List.copyOf(Objects.requireNonNull(records, "records must not be null"));
        if (current < 1) {
            throw new IllegalArgumentException("current must be greater than zero");
        }
        if (size < 0) {
            throw new IllegalArgumentException("size must not be negative");
        }
        if (total < 0) {
            throw new IllegalArgumentException("total must not be negative");
        }
    }

    /**
     * 创建不可变分页结果。
     *
     * @param records 当前页记录
     * @param current 从 1 开始的页码
     * @param size 每页记录数
     * @param total 全量记录数
     * @param <T> 记录类型
     * @return 分页结果
     */
    public static <T> PageResult<T> of(List<T> records, int current, int size, long total) {
        return new PageResult<>(records, current, size, total);
    }

    /** 对已过滤且排序的内存结果按一基页码切片。页码超出时保留总数，偏移量运算避免整数溢出。 */
    public static <T> PageResult<T> slice(List<T> records, int current, int size) {
        if (current < 1 || size < 1)
            throw new IllegalArgumentException("current and size must be positive");
        int from = (int)Math.min((current - 1L) * size, records.size());
        int to = (int)Math.min((long)from + size, records.size());
        return new PageResult<>(records.subList(from, to), current, size, records.size());
    }

    /** 只转换当前页记录，原样保留页码、每页数量和查询总数。 */
    public <R> PageResult<R> mapRecords(Function<? super T, R> mapper) {
        return new PageResult<>(records.stream().map(mapper).toList(), current, size, total);
    }
}
