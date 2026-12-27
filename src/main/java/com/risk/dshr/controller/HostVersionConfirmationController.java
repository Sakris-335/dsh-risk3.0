package com.risk.dshr.controller;

import com.risk.dshr.common.ApiResponse;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.HostVersionConfirmationService;
import com.risk.dshr.service.dto.HostVersionConfirmationResponse;
import com.risk.dshr.service.dto.HostVersionConfirmationResponseRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/publisher/host-version-confirmations")
public class HostVersionConfirmationController {

    private final HostVersionConfirmationService confirmationService;

    public HostVersionConfirmationController(
            HostVersionConfirmationService confirmationService
    ) {
        this.confirmationService = confirmationService;
    }

    /**
     * 查询当前发布者自己的确认请求。
     */
    @GetMapping
    public ResponseEntity<
            ApiResponse<List<HostVersionConfirmationResponse>>
            > findMine(
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        confirmationService.findMyRequests(currentUser)
                )
        );
    }

    /**
     * 响应确认请求：
     * SUPPORTED / UNSUPPORTED / DEFER。
     */
    @PostMapping("/{requestId}/response")
    public ResponseEntity<
            ApiResponse<HostVersionConfirmationResponse>
            > respond(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long requestId,
            @Valid @RequestBody
            HostVersionConfirmationResponseRequest request
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        confirmationService.respond(
                                currentUser,
                                requestId,
                                request
                        )
                )
        );
    }
}