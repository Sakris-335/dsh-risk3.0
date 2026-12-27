package com.risk.dshr.controller;

import com.risk.dshr.common.ApiResponse;
import com.risk.dshr.entity.enums.PluginStatus;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.AdminPluginManagementService;
import com.risk.dshr.service.dto.AdminPluginResponse;
import com.risk.dshr.service.dto.AdminPluginStatusRequest;
import com.risk.dshr.service.dto.AdminPluginTransferRequest;
import com.risk.dshr.service.dto.PageResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/plugins")
public class AdminPluginManagementController {

    private final AdminPluginManagementService service;

    public AdminPluginManagementController(
            AdminPluginManagementService service
    ) {
        this.service = service;
    }

    /**
     * 管理员分页查询全部插件。
     *
     * GET /api/v1/admin/plugins?page=0&size=10
     * GET /api/v1/admin/plugins?status=DELISTED
     * GET /api/v1/admin/plugins?keyword=xxx
     */
    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<AdminPluginResponse>>>
    findPage(
            @AuthenticationPrincipal CurrentUser currentUser,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) PluginStatus status,
            @RequestParam(required = false) String keyword
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        service.findPage(
                                currentUser,
                                page,
                                size,
                                status,
                                keyword
                        )
                )
        );
    }

    /**
     * 下架或重新上架插件。
     *
     * PATCH /api/v1/admin/plugins/{pluginId}/status
     *
     * 下架：
     * {"status":"DELISTED"}
     *
     * 重新上架：
     * {"status":"PUBLISHED"}
     */
    @PatchMapping("/{pluginId}/status")
    public ResponseEntity<ApiResponse<AdminPluginResponse>>
    updateStatus(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long pluginId,
            @Valid @RequestBody AdminPluginStatusRequest request
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        service.updateStatus(
                                currentUser,
                                pluginId,
                                request.status()
                        )
                )
        );
    }

    /**
     * 管理员转移插件归属。
     *
     * PUT /api/v1/admin/plugins/{pluginId}/ownership
     *
     * {
     *   "publisherId": 12
     * }
     */
    @PutMapping("/{pluginId}/ownership")
    public ResponseEntity<ApiResponse<AdminPluginResponse>>
    transferOwnership(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long pluginId,
            @Valid @RequestBody AdminPluginTransferRequest request
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        service.transferOwnership(
                                currentUser,
                                pluginId,
                                request.publisherId()
                        )
                )
        );
    }
}
