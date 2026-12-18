package com.nnm.bot.admin.pojo.vo.system;

import java.time.Instant;
import java.util.List;

/** 本次查询可见的节点。共享快照不可用时仅返回响应节点，不能当作整个集群。 */
public record PerformanceClusterVO(Instant sampledAt, String respondingInstance, boolean shared,
    List<PerformanceVO> instances) {
}
