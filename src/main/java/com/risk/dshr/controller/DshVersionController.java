package com.risk.dshr.controller;

import com.risk.dshr.common.ApiResponse;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.DshVersionService;
import com.risk.dshr.service.dto.DshVersionCreateRequest;
import com.risk.dshr.service.dto.DshVersionResponse;
import com.risk.dshr.service.dto.DshVersionStatusRequest;
import com.risk.dshr.service.dto.DshVersionUpdateRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class DshVersionController {

    private final DshVersionService dshVersionService;

    public DshVersionController(
            DshVersionService dshVersionService
    ) {
        this.dshVersionService = dshVersionService;
    }

    /**
     * 公开宿主版本列表。
     *
     * GET /api/v1/dsh-versions
     *
     * 不需要登录，只返回 ACTIVE 版本。
     */
    @GetMapping("/api/v1/dsh-versions")
    public ResponseEntity<ApiResponse<List<DshVersionResponse>>>
    publicVersions() {
        return ResponseEntity.ok(
                ApiResponse.success(
                        dshVersionService.findPublicActiveVersions()
                )
        );
    }

    /**
     * 管理员查询全部宿主版本。
     *
     * GET /api/v1/admin/dsh-versions
     */
    @GetMapping("/api/v1/admin/dsh-versions")
    public ResponseEntity<ApiResponse<List<DshVersionResponse>>>
    findAll(
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        dshVersionService.findAll(currentUser)
                )
        );
    }

    /**
     * 管理员新增宿主版本。
     *
     * POST /api/v1/admin/dsh-versions
     */
    @PostMapping("/api/v1/admin/dsh-versions")
    public ResponseEntity<ApiResponse<DshVersionResponse>>
    create(
            @AuthenticationPrincipal CurrentUser currentUser,
            @Valid @RequestBody DshVersionCreateRequest request
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        dshVersionService.create(
                                currentUser,
                                request
                        )
                )
        );
    }

    /**
     * 修改宿主版本元数据。
     *
     * PUT /api/v1/admin/dsh-versions/{id}
     *
     * 不允许修改 version。
     */
    @PutMapping("/api/v1/admin/dsh-versions/{id}")
    public ResponseEntity<ApiResponse<DshVersionResponse>>
    update(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long id,
            @Valid @RequestBody DshVersionUpdateRequest request
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        dshVersionService.update(
                                currentUser,
                                id,
                                request
                        )
                )
        );
    }

    /**
     * 归档或恢复宿主版本。
     *
     * PATCH /api/v1/admin/dsh-versions/{id}/status
     */
    @PatchMapping("/api/v1/admin/dsh-versions/{id}/status")
    public ResponseEntity<ApiResponse<DshVersionResponse>>
    changeStatus(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long id,
            @Valid @RequestBody DshVersionStatusRequest request
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        dshVersionService.changeStatus(
                                currentUser,
                                id,
                                request
                        )
                )
        );
    }
}
