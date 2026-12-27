package com.risk.dshr.service;

import com.risk.dshr.entity.enums.ClaimSourceType;
import com.risk.dshr.entity.enums.ReviewTargetType;
import com.risk.dshr.entity.enums.UserRole;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.dto.PublisherClaimBatchRequest;
import com.risk.dshr.service.dto.PublisherClaimCreateRequest;
import com.risk.dshr.service.dto.PublisherClaimResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class PublisherBatchClaimService {

    private static final int MAX_BATCH_SIZE = 50;
    private static final int MAX_EVIDENCE_URL_LENGTH = 500;

    private final PublisherService publisherService;
    private final ReviewTaskService reviewTaskService;

    public PublisherBatchClaimService(
            PublisherService publisherService,
            ReviewTaskService reviewTaskService
    ) {
        this.publisherService = publisherService;
        this.reviewTaskService = reviewTaskService;
    }

    /**
     * 为一个插件版本批量登记多个宿主兼容性声明。
     *
     * 声明创建和审核任务创建处于同一事务：
     * 任一条失败，整批回滚。
     *
     * 每条声明仍然是 PENDING，必须由管理员逐条审核。
     */
    @Transactional
    public List<PublisherClaimResponse> registerBatch(
            CurrentUser currentUser,
            Long pluginVersionId,
            PublisherClaimBatchRequest request
    ) {
        if (currentUser == null
                || currentUser.userId() == null
                || currentUser.role() != UserRole.PUBLISHER) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "需要发布者权限"
            );
        }

        if (request == null) {
            throw new IllegalArgumentException(
                    "批量兼容性声明请求不能为空"
            );
        }

        if (pluginVersionId == null || pluginVersionId <= 0) {
            throw new IllegalArgumentException(
                    "插件版本 ID 必须为正整数"
            );
        }

        List<Long> dshVersionIds = request.dshVersionIds();

        if (dshVersionIds == null
                || dshVersionIds.isEmpty()
                || dshVersionIds.size() > MAX_BATCH_SIZE) {
            throw new IllegalArgumentException(
                    "宿主版本数量必须在1到50之间"
            );
        }

        if (request.supportStatus() == null) {
            throw new IllegalArgumentException(
                    "兼容性支持状态不能为空"
            );
        }

        if (request.evidenceUrl() != null
                && request.evidenceUrl().length()
                > MAX_EVIDENCE_URL_LENGTH) {
            throw new IllegalArgumentException(
                    "证据地址不能超过500个字符"
            );
        }

        Set<Long> uniqueIds = new HashSet<>();

        for (Long dshVersionId : dshVersionIds) {
            if (dshVersionId == null || dshVersionId <= 0) {
                throw new IllegalArgumentException(
                        "宿主版本 ID 必须为正整数"
                );
            }

            if (!uniqueIds.add(dshVersionId)) {
                throw new IllegalArgumentException(
                        "宿主版本列表不能包含重复 ID"
                );
            }
        }

        String evidenceUrl = request.evidenceUrl() == null
                || request.evidenceUrl().isBlank()
                ? null
                : request.evidenceUrl().trim();

        List<PublisherClaimResponse> results =
                new ArrayList<>(dshVersionIds.size());

        for (Long dshVersionId : dshVersionIds) {
            PublisherClaimCreateRequest createRequest =
                    new PublisherClaimCreateRequest(
                            dshVersionId,
                            request.supportStatus(),
                            ClaimSourceType.MANUAL,
                            evidenceUrl
                    );

            PublisherClaimResponse claim =
                    publisherService.registerClaim(
                            currentUser,
                            pluginVersionId,
                            createRequest
                    );

            /*
             * 复用原审核提交流程。
             * 每条声明均生成独立 CLAIM 审核任务和 REVIEW.SUBMIT 审计记录。
             */
            reviewTaskService.submit(
                    currentUser,
                    ReviewTargetType.CLAIM,
                    claim.id()
            );

            results.add(claim);
        }

        return List.copyOf(results);
    }
}