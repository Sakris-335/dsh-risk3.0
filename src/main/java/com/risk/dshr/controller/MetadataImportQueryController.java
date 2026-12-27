package com.risk.dshr.controller;

import com.risk.dshr.common.ApiResponse;
import com.risk.dshr.entity.enums.ImportBatchStatus;
import com.risk.dshr.entity.enums.ImportDetailStatus;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.MetadataImportQueryService;
import com.risk.dshr.service.dto.MetadataImportBatchResponse;
import com.risk.dshr.service.dto.MetadataImportDetailResponse;
import com.risk.dshr.service.dto.PageResponse;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/v1/admin/metadata-imports")
public class MetadataImportQueryController {

    private final MetadataImportQueryService queryService;

    public MetadataImportQueryController(
            MetadataImportQueryService queryService
    ) {
        this.queryService = queryService;
    }

    /**
     * 分页查询导入批次历史。
     *
     * GET /api/v1/admin/metadata-imports?page=0&size=20
     * GET /api/v1/admin/metadata-imports?status=PARTIAL
     */
    @GetMapping
    public ResponseEntity<
            ApiResponse<PageResponse<MetadataImportBatchResponse>>
            > findBatches(
            @AuthenticationPrincipal CurrentUser currentUser,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) ImportBatchStatus status
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        queryService.findBatches(
                                currentUser,
                                status,
                                page,
                                size
                        )
                )
        );
    }

    /**
     * 查询批次元信息及汇总统计。
     */
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<MetadataImportBatchResponse>>
    findBatch(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long id
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        queryService.findBatch(currentUser, id)
                )
        );
    }

    /**
     * 分页查询插件组导入明细。
     *
     * status 可选：IMPORTED / SKIPPED / FAILED。
     */
    @GetMapping("/{id}/details")
    public ResponseEntity<
            ApiResponse<PageResponse<MetadataImportDetailResponse>>
            > findDetails(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) ImportDetailStatus status
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        queryService.findDetails(
                                currentUser,
                                id,
                                status,
                                page,
                                size
                        )
                )
        );
    }

    /**
     * 下载批次失败明细。
     *
     * 文件名只由服务端生成，不使用上传文件名或请求参数。
     */
    @GetMapping("/{id}/errors/export")
    public ResponseEntity<byte[]> exportErrors(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long id,
            @RequestParam(defaultValue = "csv") String format
    ) {
        String normalizedFormat = format == null
                ? "csv"
                : format.trim().toLowerCase();

        if (!normalizedFormat.equals("csv")
                && !normalizedFormat.equals("json")) {
            throw new IllegalArgumentException(
                    "仅支持 csv 或 json 格式"
            );
        }

        byte[] content = queryService.exportErrors(
                currentUser,
                id,
                normalizedFormat
        );

        String extension = normalizedFormat;
        String fileName = "metadata-import-" + id
                + "-errors." + extension;

        MediaType contentType = normalizedFormat.equals("json")
                ? MediaType.APPLICATION_JSON
                : new MediaType("text", "csv", StandardCharsets.UTF_8);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(contentType);
        headers.setContentLength(content.length);
        headers.setContentDisposition(
                ContentDisposition.attachment()
                        .filename(fileName, StandardCharsets.UTF_8)
                        .build()
        );
        headers.setCacheControl("no-store");

        return ResponseEntity.ok()
                .headers(headers)
                .body(content);
    }
}
