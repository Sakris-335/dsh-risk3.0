package com.risk.dshr.controller;

import com.risk.dshr.common.ApiResponse;
import com.risk.dshr.security.CurrentUser;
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

    public PublisherController(PublisherService publisherService) {
        this.publisherService = publisherService;
    }

    /**
     * 注册插件。
     */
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
     * 查询当前发布者的插件列表。
     */
    @GetMapping("/plugins")
    public ResponseEntity<ApiResponse<List<PublisherPluginResponse>>> findMyPlugins(
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        List<PublisherPluginResponse> result =
                publisherService.findMyPlugins(currentUser);

        return ResponseEntity.ok(ApiResponse.success(result));
    }

    /**
     * 为指定插件登记新版本。
     */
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

    /**
     * 查询指定插件的版本列表。
     */
    @GetMapping("/plugins/{pluginId}/versions")
    public ResponseEntity<ApiResponse<List<PublisherPluginVersionResponse>>>
    findPluginVersions(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long pluginId
    ) {
        List<PublisherPluginVersionResponse> result =
                publisherService.findPluginVersions(
                        currentUser,
                        pluginId
                );

        return ResponseEntity.ok(ApiResponse.success(result));
    }

    /**
     * 查询本人插件版本的依赖声明。
     */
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

    /**
     * 查询本人插件版本的宿主兼容性声明。
     */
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

    /**
     * 查询当前发布者提交的人工关系。
     */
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

    /**
     * 提交插件版本的 DSH 兼容性声明。
     */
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
     * 登记插件版本的依赖约束。
     */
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

    /**
     * 登记两个插件版本之间的人工兼容性关系。
     */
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