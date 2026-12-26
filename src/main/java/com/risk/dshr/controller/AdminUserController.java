package com.risk.dshr.controller;

import com.risk.dshr.common.ApiResponse;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.AdminUserService;
import com.risk.dshr.service.dto.AdminUserCreateRequest;
import com.risk.dshr.service.dto.AdminUserResetPasswordRequest;
import com.risk.dshr.service.dto.AdminUserResponse;
import com.risk.dshr.service.dto.AdminUserStatusRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/users")
public class AdminUserController {

    private final AdminUserService adminUserService;

    public AdminUserController(AdminUserService adminUserService) {
        this.adminUserService = adminUserService;
    }

    /**
     * 查询全部账号。
     */
    @GetMapping
    public ResponseEntity<ApiResponse<List<AdminUserResponse>>> findAll(
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        adminUserService.findAll(currentUser)
                )
        );
    }

    /**
     * 创建账号。
     */
    @PostMapping
    public ResponseEntity<ApiResponse<AdminUserResponse>> createUser(
            @AuthenticationPrincipal CurrentUser currentUser,
            @Valid @RequestBody AdminUserCreateRequest request
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        adminUserService.createUser(currentUser, request)
                )
        );
    }

    /**
     * 重置账号密码。
     */
    @PostMapping("/{userId}/reset-password")
    public ResponseEntity<ApiResponse<AdminUserResponse>> resetPassword(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long userId,
            @Valid @RequestBody AdminUserResetPasswordRequest request
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        adminUserService.resetPassword(
                                currentUser,
                                userId,
                                request
                        )
                )
        );
    }

    /**
     * 启用或禁用账号。
     */
    @PatchMapping("/{userId}/status")
    public ResponseEntity<ApiResponse<AdminUserResponse>> updateStatus(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long userId,
            @Valid @RequestBody AdminUserStatusRequest request
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        adminUserService.updateStatus(
                                currentUser,
                                userId,
                                request
                        )
                )
        );
    }
}