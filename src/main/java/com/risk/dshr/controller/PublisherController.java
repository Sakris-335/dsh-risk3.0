package com.risk.dshr.controller;

import com.risk.dshr.common.ApiResponse;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.PublisherBatchClaimService;
import com.risk.dshr.service.PublisherService;
import com.risk.dshr.service.dto.*;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/publisher")
public class PublisherController {

    private final PublisherService publisherService;
    private final PublisherBatchClaimService publisherBatchClaimService;

    public PublisherController(
            PublisherService publisherService,
            PublisherBatchClaimService publisherBatchClaimService
    ) {
        this.publisherService = publisherService;
        this.publisherBatchClaimService = publisherBatchClaimService;
    }

    @PostMapping("/plugins")
    public ResponseEntity<ApiResponse<PublisherPluginResponse>> registerPlugin(
            @AuthenticationPrincipal CurrentUser currentUser,
            @Valid @RequestBody PublisherPluginCreateRequest request
    ) {
        PublisherPluginResponse result =
                publisherService.registerPlugin(currentUser, request);

        return ResponseEntity.ok(ApiResponse.success(result));
    }

    /**
     * 修正审核材料不足的本人插件。
     */
    @PutMapping("/plugins/{pluginId}")
    public ResponseEntity<ApiResponse<PublisherPluginResponse>>
    updateInsufficientPlugin(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long pluginId,
            @Valid @RequestBody PublisherPluginUpdateRequest request
    ) {
        PublisherPluginResponse result =
                publisherService.updateInsufficientPlugin(
                        currentUser,
                        pluginId,
                        request
                );

        return ResponseEntity.ok(ApiResponse.success(result));
    }

    @GetMapping("/plugins")
    public ResponseEntity<ApiResponse<List<PublisherPluginResponse>>> findMyPlugins(
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        List<PublisherPluginResponse> result =
                publisherService.findMyPlugins(currentUser);

        return ResponseEntity.ok(ApiResponse.success(result));
    }

    @PostMapping("/plugins/{pluginId}/versions")
    public ResponseEntity<ApiResponse<PublisherPluginVersionResponse>>
    registerPluginVersion(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long pluginId,
            @Valid @RequestBody PublisherPluginVersionCreateRequest request
    ) {
        PublisherPluginVersionResponse result =
                publisherService.registerPluginVersion(
                        currentUser,
                        pluginId,
                        request
                );

        return ResponseEntity.ok(ApiResponse.success(result));
    }

    @GetMapping("/plugins/{pluginId}/versions")
    public ResponseEntity<ApiResponse<List<PublisherPluginVersionResponse>>>
    findPluginVersions(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long pluginId
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        publisherService.findPluginVersions(
                                currentUser,
                                pluginId
                        )
                )
        );
    }

    @GetMapping("/plugin-versions/{versionId}/dependencies")
    public ResponseEntity<ApiResponse<List<PublisherDependencyResponse>>>
    findDependencies(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long versionId
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        publisherService.findDependencies(
                                currentUser,
                                versionId
                        )
                )
        );
    }

    @GetMapping("/plugin-versions/{versionId}/claims")
    public ResponseEntity<ApiResponse<List<PublisherClaimResponse>>>
    findClaims(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long versionId
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        publisherService.findClaims(
                                currentUser,
                                versionId
                        )
                )
        );
    }

    @GetMapping("/relations")
    public ResponseEntity<ApiResponse<List<PublisherRelationResponse>>>
    findMyRelations(
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        publisherService.findMyRelations(currentUser)
                )
        );
    }

    @PostMapping("/plugin-versions/{versionId}/claims")
    public ResponseEntity<ApiResponse<PublisherClaimResponse>> registerClaim(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long versionId,
            @Valid @RequestBody PublisherClaimCreateRequest request
    ) {
        PublisherClaimResponse result =
                publisherService.registerClaim(
                        currentUser,
                        versionId,
                        request
                );

        return ResponseEntity.ok(ApiResponse.success(result));
    }

    /**
     * 为一个插件版本批量登记多个宿主兼容性声明。
     *
     * 每条声明分别生成 CLAIM 审核任务。
     * 批量声明创建与审核任务创建在同一事务内。
     */
    @PostMapping("/plugin-versions/{versionId}/claims/batch")
    public ResponseEntity<ApiResponse<List<PublisherClaimResponse>>>
    registerClaimsBatch(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long versionId,
            @RequestBody PublisherClaimBatchRequest request
    ) {
        List<PublisherClaimResponse> result =
                publisherBatchClaimService.registerBatch(
                        currentUser,
                        versionId,
                        request
                );

        return ResponseEntity.ok(ApiResponse.success(result));
    }

    @PostMapping("/plugin-versions/{versionId}/dependencies")
    public ResponseEntity<ApiResponse<PublisherDependencyResponse>>
    registerDependency(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long versionId,
            @Valid @RequestBody PublisherDependencyCreateRequest request
    ) {
        PublisherDependencyResponse result =
                publisherService.registerDependency(
                        currentUser,
                        versionId,
                        request
                );

        return ResponseEntity.ok(ApiResponse.success(result));
    }

    @PostMapping("/relations")
    public ResponseEntity<ApiResponse<PublisherRelationResponse>>
    registerRelation(
            @AuthenticationPrincipal CurrentUser currentUser,
            @Valid @RequestBody PublisherRelationCreateRequest request
    ) {
        PublisherRelationResponse result =
                publisherService.registerRelation(
                        currentUser,
                        request
                );

        return ResponseEntity.ok(ApiResponse.success(result));
    }
}