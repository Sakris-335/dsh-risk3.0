package com.risk.dshr.controller;

import com.risk.dshr.common.ApiResponse;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.CombinationCompatibilityCheckService;
import com.risk.dshr.service.dto.CombinationCheckApiRequest;
import com.risk.dshr.service.dto.CombinationCheckRequest;
import com.risk.dshr.service.dto.CombinationCheckResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/compatibility")
public class CombinationCheckController {

    private final CombinationCompatibilityCheckService
            combinationCompatibilityCheckService;

    public CombinationCheckController(
            CombinationCompatibilityCheckService
                    combinationCompatibilityCheckService
    ) {
        this.combinationCompatibilityCheckService =
                combinationCompatibilityCheckService;
    }

    @PostMapping("/check")
    public ResponseEntity<ApiResponse<CombinationCheckResponse>> check(

            @AuthenticationPrincipal CurrentUser currentUser,

            @Valid @RequestBody CombinationCheckApiRequest request
    ) {

        CombinationCheckRequest serviceRequest =
                new CombinationCheckRequest(
                        currentUser.userId(),
                        request.dshVersionId(),
                        request.pluginVersionIds()
                );

        CombinationCheckResponse result =
                combinationCompatibilityCheckService.checkAndSave(
                        serviceRequest
                );

        return ResponseEntity.ok(
                ApiResponse.success(result)
        );
    }
}