package com.risk.dshr.controller;

import com.risk.dshr.common.ApiResponse;
import com.risk.dshr.service.PublicPluginCatalogService;
import com.risk.dshr.service.dto.PageResponse;
import com.risk.dshr.service.dto.PublicPluginDependencyResponse;
import com.risk.dshr.service.dto.PublicPluginDetailResponse;
import com.risk.dshr.service.dto.PublicPluginSummaryResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/plugins")
public class PublicPluginController {

    private final PublicPluginCatalogService catalogService;

    public PublicPluginController(
            PublicPluginCatalogService catalogService
    ) {
        this.catalogService = catalogService;
    }

    /**
     * 公开插件分页检索。
     *
     * GET /api/v1/plugins?keyword=xxx&page=0&size=10
     */
    @GetMapping
    public ResponseEntity<
            ApiResponse<PageResponse<PublicPluginSummaryResponse>>
            > search(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        catalogService.search(keyword, page, size)
                )
        );
    }

    /**
     * 公开插件详情。
     *
     * GET /api/v1/plugins/{pluginId}
     */
    @GetMapping("/{pluginId}")
    public ResponseEntity<ApiResponse<PublicPluginDetailResponse>>
    findDetail(
            @PathVariable Long pluginId
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        catalogService.findDetail(pluginId)
                )
        );
    }

    /**
     * 公开插件依赖声明。
     *
     * GET /api/v1/plugins/{pluginId}/dependencies
     */
    @GetMapping("/{pluginId}/dependencies")
    public ResponseEntity<
            ApiResponse<List<PublicPluginDependencyResponse>>
            > findDependencies(
            @PathVariable Long pluginId
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        catalogService.findDependencies(pluginId)
                )
        );
    }
}