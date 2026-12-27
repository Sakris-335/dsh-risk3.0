package com.risk.dshr.service;

import com.risk.dshr.entity.AuditLog;
import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.UserRole;
import com.risk.dshr.repository.AuditLogRepository;
import com.risk.dshr.repository.SysUserRepository;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.dto.AuditLogPageResponse;
import com.risk.dshr.service.dto.AuditLogResponse;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;
import java.util.Objects;

@Service
public class AuditLogService {

    private static final int MAX_PAGE_SIZE = 50;
    private static final int MAX_ACTION_LENGTH = 80;
    private static final int MAX_TARGET_TYPE_LENGTH = 40;
    private static final int MAX_SUMMARY_LENGTH = 2000;

    private final AuditLogRepository auditLogRepository;
    private final SysUserRepository sysUserRepository;

    public AuditLogService(
            AuditLogRepository auditLogRepository,
            SysUserRepository sysUserRepository
    ) {
        this.auditLogRepository = auditLogRepository;
        this.sysUserRepository = sysUserRepository;
    }

    /**
     * 写入审计记录。
     *
     * MANDATORY 确保审计写入必须加入当前业务事务。
     * 如果没有活动事务，直接拒绝写入。
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(
            CurrentUser currentUser,
            String action,
            String targetType,
            Long targetId,
            String detailSummary
    ) {
        Objects.requireNonNull(currentUser, "当前操作者不能为空");

        if (currentUser.userId() == null) {
            throw new IllegalArgumentException("操作者 ID 不能为空");
        }

        String normalizedAction = normalizeRequired(
                action,
                "审计动作不能为空",
                MAX_ACTION_LENGTH,
                "审计动作长度不能超过80"
        );

        String normalizedTargetType = normalizeOptional(
                targetType,
                MAX_TARGET_TYPE_LENGTH,
                "对象类型长度不能超过40"
        );

        String normalizedSummary = normalizeOptional(
                detailSummary,
                MAX_SUMMARY_LENGTH,
                "审计摘要长度不能超过2000"
        );

        SysUser operator = sysUserRepository.findById(
                currentUser.userId()
        ).orElseThrow(() ->
                new EntityNotFoundException("审计操作者不存在")
        );

        AuditLog auditLog = AuditLog.create(
                operator,
                normalizedAction,
                normalizedTargetType,
                targetId,
                normalizedSummary,
                resolveClientIp()
        );

        auditLogRepository.save(auditLog);
    }

    /**
     * 管理员分页查询审计记录。
     *
     * 支持：
     * 1. 操作者 ID
     * 2. 动作标识
     * 3. 对象 ID
     * 4. 起始时间
     * 5. 结束时间
     */
    @Transactional(readOnly = true)
    public AuditLogPageResponse findPage(
            CurrentUser currentUser,
            int page,
            int size,
            Long operatorId,
            String action,
            Long targetId,
            String targetType,
            LocalDateTime startTime,
            LocalDateTime endTime
    ) {
        requireAdmin(currentUser);
        validatePage(page, size);
        validateTimeRange(startTime, endTime);

        String normalizedAction = normalizeOptional(
                action,
                MAX_ACTION_LENGTH,
                "动作标识长度不能超过80"
        );

        String normalizedTargetType = normalizeOptional(
                targetType,
                MAX_TARGET_TYPE_LENGTH,
                "对象类型长度不能超过40"
        );

        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by(
                        Sort.Order.desc("createdAt"),
                        Sort.Order.desc("id")
                )
        );

        Page<AuditLog> result = auditLogRepository.search(
                operatorId,
                normalizedAction,
                targetId,
                normalizedTargetType,
                startTime,
                endTime,
                pageable
        );

        return new AuditLogPageResponse(
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages(),
                result.isFirst(),
                result.isLast(),
                result.getContent()
                        .stream()
                        .map(AuditLogResponse::from)
                        .toList()
        );
    }

    private void requireAdmin(CurrentUser currentUser) {
        if (currentUser == null
                || currentUser.role() != UserRole.ADMIN) {
            throw new AccessDeniedException("需要管理员权限");
        }
    }

    private void validatePage(int page, int size) {
        if (page < 0) {
            throw new IllegalArgumentException(
                    "page 不能小于0"
            );
        }

        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException(
                    "size 必须在1到50之间"
            );
        }
    }

    private void validateTimeRange(
            LocalDateTime startTime,
            LocalDateTime endTime
    ) {
        if (startTime != null
                && endTime != null
                && startTime.isAfter(endTime)) {
            throw new IllegalArgumentException(
                    "起始时间不能晚于结束时间"
            );
        }
    }

    private String normalizeRequired(
            String value,
            String emptyMessage,
            int maxLength,
            String lengthMessage
    ) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(emptyMessage);
        }

        String normalized = value.trim();

        if (normalized.length() > maxLength) {
            throw new IllegalArgumentException(lengthMessage);
        }

        return normalized;
    }

    private String normalizeOptional(
            String value,
            int maxLength,
            String lengthMessage
    ) {
        if (value == null || value.isBlank()) {
            return null;
        }

        String normalized = value.trim();

        if (normalized.length() > maxLength) {
            throw new IllegalArgumentException(lengthMessage);
        }

        return normalized;
    }

    /**
     * 只使用 Servlet 容器提供的 remoteAddr。
     *
     * 不直接信任 X-Forwarded-For，避免客户端伪造审计来源 IP。
     */
    private String resolveClientIp() {
        if (RequestContextHolder.getRequestAttributes()
                instanceof ServletRequestAttributes attributes) {

            String remoteAddr = attributes.getRequest().getRemoteAddr();

            if (remoteAddr != null && !remoteAddr.isBlank()) {
                return remoteAddr.length() <= 45
                        ? remoteAddr
                        : remoteAddr.substring(0, 45);
            }
        }

        return null;
    }
}