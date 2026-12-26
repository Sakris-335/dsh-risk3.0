package com.risk.dshr.controller;

import com.risk.dshr.common.ApiResponse;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.AdminStatisticsService;
import com.risk.dshr.service.dto.AdminStatisticsResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/statistics")
public class AdminStatisticsController {

    private final AdminStatisticsService adminStatisticsService;

    public AdminStatisticsController(
            AdminStatisticsService adminStatisticsService
    ) {
        this.adminStatisticsService = adminStatisticsService;
    }

    /**
     * 管理员首页统计概览。
     *
     * GET /api/v1/admin/statistics/overview
     */
    @GetMapping("/overview")
    public ResponseEntity<ApiResponse<AdminStatisticsResponse>> overview(
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        AdminStatisticsResponse result =
                adminStatisticsService.getOverview(currentUser);

        return ResponseEntity.ok(ApiResponse.success(result));
    }
}
