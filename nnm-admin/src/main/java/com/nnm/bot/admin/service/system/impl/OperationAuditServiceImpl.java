package com.nnm.bot.admin.service.system.impl;

import cn.hutool.core.text.CharSequenceUtil;

import cn.hutool.core.util.ObjUtil;

import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.context.SaTokenContext;
import cn.dev33.satoken.stp.StpUtil;
import com.nnm.bot.admin.pojo.entity.system.SysOperationLog;
import com.nnm.bot.admin.pojo.entity.system.SysUser;
import com.nnm.bot.admin.pojo.dto.system.OperationLogDTO;
import com.nnm.bot.admin.repository.system.SysOperationLogRepository;
import com.nnm.bot.admin.repository.system.SysUserRepository;
import com.nnm.bot.admin.service.system.OperationAuditService;
import com.nnm.bot.common.response.PageResult;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** 记录管理操作上下文并提供审计日志分页查询。 */
@Service
public class OperationAuditServiceImpl implements OperationAuditService {

    @Resource
    private SysOperationLogRepository sysOperationLogRepository;
    @Resource
    private SysUserRepository sysUserRepository;

    /**
     * 处理记录相关状态。
     *
     * @param action 由当前流程调用的业务回调
     * @param targetType 目标类型
     * @param targetId 目标标识
     * @param detail 明细
     */
    @Override
    @Transactional
    public void record(String action, String targetType, Object targetId, String detail) {
        recordForOperator(StpUtil.getLoginIdAsLong(), action, targetType, targetId, detail);
    }

    /**
     * 处理记录针对操作人相关状态。
     *
     * @param operatorId 操作人标识
     * @param action 由当前流程调用的业务回调
     * @param targetType 目标类型
     * @param targetId 目标标识
     * @param detail 明细
     */
    @Override
    @Transactional
    public void recordForOperator(long operatorId, String action, String targetType, Object targetId, String detail) {
        String operatorName = sysUserRepository.findById(operatorId).map(SysUser::getUsername).orElse("unknown");

        SysOperationLog log = new SysOperationLog();
        log.setOperatorId(operatorId);
        log.setOperatorName(operatorName);
        log.setAction(action);
        log.setTargetType(targetType);
        log.setTargetId(ObjUtil.isNull(targetId) ? null : String.valueOf(targetId));
        log.setDetail(detail);
        log.setIpAddress(clientIp());
        sysOperationLogRepository.save(log);
    }

    /**
     * 返回{@code logs}。
     *
     * @param operatorName 操作人名称
     * @param current 当前
     * @param size 本次处理的数据规模
     * @return 带总条目数的当前页结果
     */
    @Override
    public PageResult<OperationLogDTO> logs(String operatorName, int current, int size) {
        PageRequest pageable = PageRequest.of(Math.max(current, 1) - 1, Math.min(Math.max(size, 1), 100),
            Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<SysOperationLog> page = CharSequenceUtil.isBlank(operatorName)
            ? sysOperationLogRepository.findAll(pageable) : sysOperationLogRepository
                .findByOperatorNameContainingIgnoreCase(CharSequenceUtil.trim(operatorName), pageable);
        List<OperationLogDTO> records = page.getContent().stream()
            .map(log -> new OperationLogDTO(log.getId(), log.getOperatorId(), log.getOperatorName(), log.getAction(),
                log.getTargetType(), log.getTargetId(), log.getDetail(), log.getIpAddress(), log.getCreatedAt()))
            .toList();
        return PageResult.of(records, page.getNumber() + 1, page.getSize(), page.getTotalElements());
    }

    /**
     * 返回客户端IP。
     *
     * @return 客户端IP文本
     */
    private String clientIp() {
        SaTokenContext saTokenContext = SaHolder.getContext();
        if (saTokenContext == null || !saTokenContext.isValid())
            return null;
        Object source = saTokenContext.getRequest().getSource();
        if (!(source instanceof HttpServletRequest request)) {
            return null;
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (CharSequenceUtil.isNotBlank(forwarded)) {
            return CharSequenceUtil.trim(forwarded.split(",")[0]);
        }
        return request.getRemoteAddr();
    }
}
