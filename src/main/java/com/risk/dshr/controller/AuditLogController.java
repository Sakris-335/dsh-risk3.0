package com.risk.dshr.controller;

import com.risk.dshr.common.ApiResponse;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.AuditLogService;
import com.risk.dshr.service.dto.AuditLogPageResponse;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;

@RestController
@RequestMapping("/api/v1/admin/audit-logs")
public class AuditLogController {

    private final AuditLogService auditLogService;

    public AuditLogController(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    /**
     * 管理员分页查询操作审计记录。
     *
     * 示例：
     * GET /api/v1/admin/audit-logs?page=0&size=10
     *
     * GET /api/v1/admin/audit-logs
     *     ?operatorId=1
     *     &action=REVIEW.APPROVE
     *     &targetId=100
     *     &startTime=2026-12-26T00:00:00
     *     &endTime=2026-12-26T23:59:59
     */
    @GetMapping
    public ResponseEntity<ApiResponse<AuditLogPageResponse>> findPage(
            @AuthenticationPrincipal CurrentUser currentUser,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) Long operatorId,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) Long targetId,
            @RequestParam(required = false) String targetType,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            LocalDateTime startTime,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            LocalDateTime endTime
    ) {
        AuditLogPageResponse result = auditLogService.findPage(
                currentUser,
                page,
                size,
                operatorId,
                action,
                targetId,
                targetType,
                startTime,
                endTime
        );

        return ResponseEntity.ok(ApiResponse.success(result));
    }
}