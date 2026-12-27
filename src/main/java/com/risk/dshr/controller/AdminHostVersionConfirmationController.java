package com.risk.dshr.controller;

import com.risk.dshr.common.ApiResponse;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.HostVersionConfirmationService;
import com.risk.dshr.service.dto.HostVersionConfirmationResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminHostVersionConfirmationController {

    private final HostVersionConfirmationService confirmationService;

    public AdminHostVersionConfirmationController(
            HostVersionConfirmationService confirmationService
    ) {
        this.confirmationService = confirmationService;
    }

    /**
     * 管理员查询确认请求。
     *
     * 可选参数 dshVersionId：
     * 不传表示全部请求；
     * 传入表示指定宿主版本的请求。
     */
    @GetMapping("/host-version-confirmations")
    public ResponseEntity<
            ApiResponse<List<HostVersionConfirmationResponse>>
            > findAll(
            @AuthenticationPrincipal CurrentUser currentUser,
            @RequestParam(required = false) Long dshVersionId
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        confirmationService.findAllForAdmin(
                                currentUser,
                                dshVersionId
                        )
                )
        );
    }

    /**
     * 管理员查询单条确认请求详情。
     */
    @GetMapping("/host-version-confirmations/{requestId}")
    public ResponseEntity<
            ApiResponse<HostVersionConfirmationResponse>
            > findOne(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long requestId
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        confirmationService.findAdminRequest(
                                currentUser,
                                requestId
                        )
                )
        );
    }

    /**
     * 管理员幂等补齐指定宿主版本缺失的确认请求。
     */
    @PostMapping("/dsh-versions/{dshVersionId}/confirmations/generate")
    public ResponseEntity<ApiResponse<Integer>> regenerateMissing(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long dshVersionId
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        confirmationService.regenerateMissingForAdmin(
                                currentUser,
                                dshVersionId
                        )
                )
        );
    }
}