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
     * 原有调用：
     * GET /api/v1/plugins?keyword=xxx&page=0&size=10
     *
     * 新增字段：
     * name、authorPrefix、packageName、repoUrl
     *
     * 多个独立字段之间采用 AND 关系。
     * keyword 内部对名称、作者、包名和仓库地址采用 OR 关系。
     *
     * 公开范围固定为 PUBLISHED 插件。
     */
    @GetMapping
    public ResponseEntity<
            ApiResponse<PageResponse<PublicPluginSummaryResponse>>
            > search(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String authorPrefix,
            @RequestParam(required = false) String packageName,
            @RequestParam(required = false) String repoUrl,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        catalogService.search(
                                keyword,
                                name,
                                authorPrefix,
                                packageName,
                                repoUrl,
                                page,
                                size
                        )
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
