package com.risk.dshr.controller;

import com.risk.dshr.common.ApiResponse;
import com.risk.dshr.service.PublicStatisticsService;
import com.risk.dshr.service.dto.PublicConstraintStatisticsResponse;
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
     * 公开首页统计。
     *
     * GET /api/v1/stats/overview
     *
     * 保留原有接口和响应结构。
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

    /**
     * P07 生态与算法统计。
     *
     * GET /api/v1/stats/constraints
     *
     * 返回生态规模、约束解析、依赖模块、
     * 冲突候选、MUS、检查结论及算法性能聚合统计。
     */
    @GetMapping("/api/v1/stats/constraints")
    public ResponseEntity<ApiResponse<PublicConstraintStatisticsResponse>>
    getConstraints() {

        return ResponseEntity.ok(
                ApiResponse.success(
                        statisticsService.getConstraints()
                )
        );
    }
}
