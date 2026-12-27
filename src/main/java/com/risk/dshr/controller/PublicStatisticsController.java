package com.risk.dshr.controller;

import com.risk.dshr.common.ApiResponse;
import com.risk.dshr.service.PublicStatisticsService;
import com.risk.dshr.service.dto.PublicStatisticsResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PublicStatisticsController {

    private final PublicStatisticsService statisticsService;

    public PublicStatisticsController(
            PublicStatisticsService statisticsService
    ) {
        this.statisticsService = statisticsService;
    }

    /**
     * 公开生态统计。
     *
     * GET /api/v1/stats/overview
     */
    @GetMapping("/api/v1/stats/overview")
    public ResponseEntity<ApiResponse<PublicStatisticsResponse>>
    getOverview() {
        return ResponseEntity.ok(
                ApiResponse.success(
                        statisticsService.getOverview()
                )
        );
    }
}