package com.nnm.bot.admin.repository.system;

import com.nnm.bot.admin.pojo.entity.system.SysOperationLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** 分页读取后台操作审计记录。 */
public interface SysOperationLogRepository extends JpaRepository<SysOperationLog, Long> {

    /**
     * 按操作人名称{@code Containing}忽略大小写查找后台操作日志。
     *
     * @param operatorName 操作人名称
     * @param pageable 分页和排序参数
     * @return 带总条目数的当前页结果
     */
    Page<SysOperationLog> findByOperatorNameContainingIgnoreCase(String operatorName, Pageable pageable);
}
