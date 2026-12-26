package com.risk.dshr.service.dto;

import com.risk.dshr.entity.AuditLog;

import java.time.LocalDateTime;

public record AuditLogResponse(
        Long id,
        Long operatorId,
        String operatorUsername,
        String action,
        String targetType,
        Long targetId,
        String detailSummary,
        String clientIp,
        LocalDateTime createdAt
) {

    public static AuditLogResponse from(AuditLog auditLog) {
        return new AuditLogResponse(
                auditLog.getId(),
                auditLog.getOperator() == null
                        ? null
                        : auditLog.getOperator().getId(),
                auditLog.getOperator() == null
                        ? null
                        : auditLog.getOperator().getUsername(),
                auditLog.getAction(),
                auditLog.getTargetType(),
                auditLog.getTargetId(),
                auditLog.getDetailSummary(),
                auditLog.getClientIp(),
                auditLog.getCreatedAt()
        );
    }
}