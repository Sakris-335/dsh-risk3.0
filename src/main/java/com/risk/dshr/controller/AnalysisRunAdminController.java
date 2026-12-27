package com.risk.dshr.controller;

import com.risk.dshr.common.ApiResponse;
import com.risk.dshr.entity.enums.ConstraintConflictStatus;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.AnalysisRunAdminService;
import com.risk.dshr.service.dto.*;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/analysis-runs")
public class AnalysisRunAdminController {

    private final AnalysisRunAdminService analysisRunAdminService;

    public AnalysisRunAdminController(
            AnalysisRunAdminService analysisRunAdminService
    ) {
        this.analysisRunAdminService = analysisRunAdminService;
    }

    /**
     * 创建并启动全量分析任务。
     *
     * POST /api/v1/admin/analysis-runs
     */
    @PostMapping
    public ResponseEntity<ApiResponse<AnalysisRunResponse>> start(
            @AuthenticationPrincipal CurrentUser currentUser,
            @Valid @RequestBody AnalysisRunCreateRequest request
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        analysisRunAdminService.start(
                                currentUser,
                                request
                        )
                )
        );
    }

    /**
     * 分页查询分析任务。
     *
     * GET /api/v1/admin/analysis-runs?page=0&size=20
     */
    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<AnalysisRunResponse>>> findRuns(
            @AuthenticationPrincipal CurrentUser currentUser,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        analysisRunAdminService.findRuns(
                                currentUser,
                                page,
                                size
                        )
                )
        );
    }

    /**
     * 查询任务详情。
     */
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<AnalysisRunResponse>> detail(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long id
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        analysisRunAdminService.findRun(
                                currentUser,
                                id
                        )
                )
        );
    }

    /**
     * 分页查询任务中的冲突候选。
     *
     * status 可选：
     * PENDING / VERIFIED / REJECTED / REVOKED
     */
    @GetMapping("/{id}/conflicts")
    public ResponseEntity<
            ApiResponse<PageResponse<ConstraintConflictSummaryResponse>>
            > conflicts(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long id,
            @RequestParam(required = false)
            ConstraintConflictStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        analysisRunAdminService.findConflicts(
                                currentUser,
                                id,
                                status,
                                page,
                                size
                        )
                )
        );
    }

    /**
     * 查询候选详情及完整证据。
     */
    @GetMapping("/{id}/conflicts/{conflictId}")
    public ResponseEntity<ApiResponse<ConstraintConflictResponse>>
    conflictDetail(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long id,
            @PathVariable Long conflictId
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        analysisRunAdminService.findConflict(
                                currentUser,
                                id,
                                conflictId
                        )
                )
        );
    }
}