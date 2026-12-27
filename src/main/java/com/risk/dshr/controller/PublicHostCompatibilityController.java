package com.risk.dshr.controller;

import com.risk.dshr.common.ApiResponse;
import com.risk.dshr.service.HostVersionConfirmationService;
import com.risk.dshr.service.dto.PublicHostCompatibilityResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/dsh-versions")
public class PublicHostCompatibilityController {

    private final HostVersionConfirmationService confirmationService;

    public PublicHostCompatibilityController(
            HostVersionConfirmationService confirmationService
    ) {
        this.confirmationService = confirmationService;
    }

    /**
     * 公开查询指定宿主版本的已审核兼容性声明。
     *
     * 只返回 VERIFIED 声明。
     * 未出现的插件版本仍然属于未知，不代表不支持。
     */
    @GetMapping("/{dshVersionId}/compatibility")
    public ResponseEntity<
            ApiResponse<List<PublicHostCompatibilityResponse>>
            > findPublicCompatibility(
            @PathVariable Long dshVersionId
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        confirmationService.findPublicCompatibility(
                                dshVersionId
                        )
                )
        );
    }
}