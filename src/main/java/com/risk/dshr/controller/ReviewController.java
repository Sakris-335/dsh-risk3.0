package com.risk.dshr.controller;

import com.risk.dshr.common.ApiResponse;
import com.risk.dshr.dto.request.ReviewDecisionRequest;
import com.risk.dshr.dto.response.ReviewTaskResponse;
import com.risk.dshr.entity.enums.ReviewTargetType;
import com.risk.dshr.entity.enums.ReviewTaskStatus;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.ReviewTaskService;
import com.risk.dshr.service.dto.PageResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class ReviewController {

    private final ReviewTaskService reviewTaskService;

    public ReviewController(ReviewTaskService reviewTaskService) {
        this.reviewTaskService = reviewTaskService;
    }

    /**
     * 发布者提交审核。
     */
    @PostMapping("/publisher/submit/{targetType}/{targetId}")
    public ApiResponse<ReviewTaskResponse> submit(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable ReviewTargetType targetType,
            @PathVariable Long targetId
    ) {
        return ApiResponse.success(
                reviewTaskService.submit(
                        currentUser,
                        targetType,
                        targetId
                )
        );
    }

    /**
     * 发布者查询本人审核任务。
     *
     * 返回审核意见，使发布者能够看到 INSUFFICIENT 的具体补充要求。
     */
    @GetMapping("/publisher/reviews")
    public ApiResponse<List<ReviewTaskResponse>> myReviews(
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ApiResponse.success(
                reviewTaskService.findMyTasks(currentUser)
        );
    }

    /**
     * 管理员查询待审核任务。
     *
     * 兼容原有接口：
     * 返回 List，不分页，按创建时间升序。
     */
    @GetMapping("/admin/reviews")
    public ApiResponse<List<ReviewTaskResponse>> pending(
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ApiResponse.success(
                reviewTaskService.findPending(currentUser)
        );
    }

    /**
     * 管理员查询审核历史和全部状态任务。
     *
     * status 不传时查询全部状态。
     * 可选筛选：
     * - status
     * - targetType
     * - submitter（提交人用户名模糊匹配）
     * - targetId
     *
     * page 从0开始，size 最大50。
     */
    @GetMapping("/admin/reviews/history")
    public ResponseEntity<ApiResponse<PageResponse<ReviewTaskResponse>>>
    history(
            @AuthenticationPrincipal CurrentUser currentUser,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) ReviewTaskStatus status,
            @RequestParam(required = false) ReviewTargetType targetType,
            @RequestParam(required = false) String submitter,
            @RequestParam(required = false) Long targetId
    ) {
        PageResponse<ReviewTaskResponse> result =
                reviewTaskService.findPage(
                        currentUser,
                        page,
                        size,
                        status,
                        targetType,
                        submitter,
                        targetId
                );

        return ResponseEntity.ok(ApiResponse.success(result));
    }

    /**
     * 管理员查看审核任务详情。
     */
    @GetMapping("/admin/reviews/{id}")
    public ApiResponse<ReviewTaskResponse> detail(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long id
    ) {
        return ApiResponse.success(
                reviewTaskService.findById(currentUser, id)
        );
    }

    /**
     * 管理员审核通过。
     */
    @PostMapping("/admin/reviews/{id}/approve")
    public ApiResponse<ReviewTaskResponse> approve(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long id,
            @Valid @RequestBody(required = false)
            ReviewDecisionRequest request
    ) {
        return ApiResponse.success(
                reviewTaskService.approve(
                        currentUser,
                        id,
                        request == null ? null : request.comment()
                )
        );
    }

    /**
     * 管理员驳回。
     */
    @PostMapping("/admin/reviews/{id}/reject")
    public ApiResponse<ReviewTaskResponse> reject(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long id,
            @Valid @RequestBody(required = false)
            ReviewDecisionRequest request
    ) {
        return ApiResponse.success(
                reviewTaskService.reject(
                        currentUser,
                        id,
                        request == null ? null : request.comment()
                )
        );
    }

    /**
     * 管理员标记材料不足。
     *
     * comment 必须填写，作为任务审核意见和审计摘要保存。
     */
    @PostMapping("/admin/reviews/{id}/insufficient")
    public ApiResponse<ReviewTaskResponse> insufficient(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long id,
            @Valid @RequestBody ReviewDecisionRequest request
    ) {
        return ApiResponse.success(
                reviewTaskService.markInsufficient(
                        currentUser,
                        id,
                        request.comment()
                )
        );
    }

    /**
     * 管理员撤销已通过的人工关系。
     */
    @PostMapping("/admin/relations/{id}/revoke")
    public ApiResponse<Void> revokeRelation(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long id
    ) {
        reviewTaskService.revokeRelation(currentUser, id);
        return ApiResponse.success(null);
    }
}