package com.risk.dshr.controller;

import com.risk.dshr.common.ApiResponse;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.CheckRecordQueryService;
import com.risk.dshr.service.dto.CheckRecordDetailResponse;
import com.risk.dshr.service.dto.CheckRecordPageResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/check-records")
public class CheckRecordController {

    private final CheckRecordQueryService checkRecordQueryService;

    public CheckRecordController(
            CheckRecordQueryService checkRecordQueryService
    ) {
        this.checkRecordQueryService = checkRecordQueryService;
    }

    /**
     * 分页查询检查历史。
     *
     * 默认 page=0、size=10。
     */
    @GetMapping
    public ResponseEntity<ApiResponse<CheckRecordPageResponse>> findPage(
            @AuthenticationPrincipal CurrentUser currentUser,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        CheckRecordPageResponse result =
                checkRecordQueryService.findPage(currentUser, page, size);

        return ResponseEntity.ok(ApiResponse.success(result));
    }

    /**
     * 查询检查记录详情。
     */
    @GetMapping("/{recordId}")
    public ResponseEntity<ApiResponse<CheckRecordDetailResponse>> findDetail(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long recordId
    ) {
        CheckRecordDetailResponse result =
                checkRecordQueryService.findDetail(currentUser, recordId);

        return ResponseEntity.ok(ApiResponse.success(result));
    }
}
