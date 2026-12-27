package com.risk.dshr.service;

import com.risk.dshr.entity.*;
import com.risk.dshr.entity.enums.*;
import com.risk.dshr.repository.*;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.dto.HostVersionConfirmationResponse;
import com.risk.dshr.service.dto.HostVersionConfirmationResponseRequest;
import com.risk.dshr.service.dto.PublicHostCompatibilityResponse;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class HostVersionConfirmationService {

    private static final int MAX_NOTE_LENGTH = 1000;
    private static final int MAX_EVIDENCE_URL_LENGTH = 500;

    private final HostVersionConfirmationRequestRepository requestRepository;
    private final PluginVersionRepository pluginVersionRepository;
    private final DshVersionRepository dshVersionRepository;
    private final CompatibilityClaimRepository claimRepository;
    private final CompatibilityClaimService claimService;
    private final ReviewTaskService reviewTaskService;
    private final AuditLogService auditLogService;

    public HostVersionConfirmationService(
            HostVersionConfirmationRequestRepository requestRepository,
            PluginVersionRepository pluginVersionRepository,
            DshVersionRepository dshVersionRepository,
            CompatibilityClaimRepository claimRepository,
            CompatibilityClaimService claimService,
            ReviewTaskService reviewTaskService,
            AuditLogService auditLogService
    ) {
        this.requestRepository = requestRepository;
        this.pluginVersionRepository = pluginVersionRepository;
        this.dshVersionRepository = dshVersionRepository;
        this.claimRepository = claimRepository;
        this.claimService = claimService;
        this.reviewTaskService = reviewTaskService;
        this.auditLogService = auditLogService;
    }

    /**
     * 由 DshVersionService.create() 在宿主版本创建事务内调用。
     *
     * MANDATORY 保证请求生成不能脱离宿主版本创建事务。
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public int generateForNewVersion(DshVersion dshVersion) {
        if (dshVersion == null || dshVersion.getId() == null) {
            throw new IllegalArgumentException(
                    "宿主版本必须先保存后才能生成确认请求"
            );
        }

        if (dshVersion.getStatus() != DshVersionStatus.ACTIVE) {
            throw new IllegalArgumentException(
                    "只有 ACTIVE 宿主版本才能生成确认请求"
            );
        }

        return generateMissingRequests(dshVersion);
    }

    /**
     * 发布者查询本人所有宿主版本确认请求。
     */
    public List<HostVersionConfirmationResponse> findMyRequests(
            CurrentUser currentUser
    ) {
        requirePublisher(currentUser);

        return requestRepository
                .findByPluginVersion_Plugin_Publisher_IdOrderByCreatedAtDesc(
                        currentUser.userId()
                )
                .stream()
                .map(HostVersionConfirmationResponse::from)
                .toList();
    }

    /**
     * 发布者响应宿主版本确认请求。
     *
     * DEFER：
     *   PENDING / DEFERRED -> DEFERRED
     *   不创建兼容性声明，不创建审核任务。
     *
     * SUPPORTED / UNSUPPORTED：
     *   PENDING / DEFERRED -> RESPONDED
     *   创建 RECONFIRM 来源的 PENDING 兼容性声明，
     *   并自动提交 CLAIM 审核任务。
     */
    @Transactional
    public HostVersionConfirmationResponse respond(
            CurrentUser currentUser,
            Long requestId,
            HostVersionConfirmationResponseRequest request
    ) {
        requirePublisher(currentUser);
        validateId(requestId);

        if (request == null || request.decision() == null) {
            throw new IllegalArgumentException(
                    "确认响应不能为空"
            );
        }

        HostVersionConfirmationRequest entity =
                requestRepository
                        .findByIdAndPluginVersion_Plugin_Publisher_Id(
                                requestId,
                                currentUser.userId()
                        )
                        .orElseThrow(() ->
                                new EntityNotFoundException(
                                        "确认请求不存在"
                                )
                        );

        if (entity.getDshVersion().getStatus()
                != DshVersionStatus.ACTIVE) {
            throw new IllegalArgumentException(
                    "宿主版本已归档，不能响应该确认请求"
            );
        }

        PluginVersion pluginVersion = entity.getPluginVersion();
        Plugin plugin = pluginVersion.getPlugin();

        if (plugin.getStatus() != PluginStatus.PUBLISHED
                || pluginVersion.getStatus()
                != PluginVersionStatus.ACTIVE) {
            throw new IllegalArgumentException(
                    "插件或插件版本当前不具备重新确认资格"
            );
        }

        if (entity.getStatus()
                == HostVersionConfirmationStatus.RESPONDED) {
            throw new IllegalArgumentException(
                    "该确认请求已经完成响应"
            );
        }

        String responseNote = normalizeNote(
                request.responseNote()
        );

        /*
         * 暂不确认：
         * 只更新请求状态，不创建兼容性声明。
         * 之后仍允许发布者重新响应。
         */
        if (request.decision()
                == HostVersionConfirmationDecision.DEFER) {

            entity.setStatus(
                    HostVersionConfirmationStatus.DEFERRED
            );
            entity.setResponseStatus(null);
            entity.setResponseNote(responseNote);
            entity.setRespondedAt(null);

            HostVersionConfirmationRequest saved =
                    requestRepository.saveAndFlush(entity);

            auditLogService.record(
                    currentUser,
                    "HOST_CONFIRMATION.DEFER",
                    "HOST_CONFIRMATION",
                    saved.getId(),
                    "发布者暂不确认 DSH 版本："
                            + saved.getDshVersion().getVersion()
                            + "，插件版本："
                            + plugin.getName()
                            + "@"
                            + pluginVersion.getVersion()
            );

            return HostVersionConfirmationResponse.from(saved);
        }

        /*
         * 明确支持或不支持：
         * 将响应转换成现有 CompatibilityClaim。
         */
        ClaimSupportStatus supportStatus =
                request.decision()
                        == HostVersionConfirmationDecision.SUPPORTED
                        ? ClaimSupportStatus.SUPPORTED
                        : ClaimSupportStatus.UNSUPPORTED;

        String evidenceUrl = normalizeEvidenceUrl(
                request.evidenceUrl()
        );

        CompatibilityClaim claim = new CompatibilityClaim();
        claim.setSupportStatus(supportStatus);
        claim.setSourceType(ClaimSourceType.RECONFIRM);
        claim.setEvidenceUrl(evidenceUrl);

        /*
         * 复用已有声明 Service：
         * - 检查发布者有效性；
         * - 检查宿主版本 ACTIVE；
         * - 检查声明唯一性；
         * - 创建 PENDING 声明。
         */
        CompatibilityClaim savedClaim =
                claimService.registerClaim(
                        currentUser.userId(),
                        pluginVersion.getId(),
                        entity.getDshVersion().getId(),
                        claim
                );

        /*
         * 自动提交现有 CLAIM 审核任务。
         *
         * 如果提交失败，当前事务回滚，
         * 不会留下“请求已响应但没有审核任务”的半成品。
         */
        reviewTaskService.submit(
                currentUser,
                ReviewTargetType.CLAIM,
                savedClaim.getId()
        );

        entity.setStatus(
                HostVersionConfirmationStatus.RESPONDED
        );
        entity.setResponseStatus(supportStatus);
        entity.setResponseNote(responseNote);
        entity.setCompatibilityClaim(savedClaim);
        entity.setRespondedAt(LocalDateTime.now());

        HostVersionConfirmationRequest saved =
                requestRepository.saveAndFlush(entity);

        auditLogService.record(
                currentUser,
                "HOST_CONFIRMATION.RESPOND",
                "HOST_CONFIRMATION",
                saved.getId(),
                "发布者响应 DSH 版本："
                        + saved.getDshVersion().getVersion()
                        + "，插件版本："
                        + plugin.getName()
                        + "@"
                        + pluginVersion.getVersion()
                        + "，结论："
                        + supportStatus
                        + "，兼容性声明 ID："
                        + savedClaim.getId()
        );

        return HostVersionConfirmationResponse.from(saved);
    }

    /**
     * 公开查询指定 ACTIVE 宿主版本的已审核兼容性声明。
     *
     * 不返回 PENDING、REJECTED、DEFERRED 或未响应记录。
     * 没有出现在结果中的插件版本不能被推断为支持。
     */
    public List<PublicHostCompatibilityResponse>
    findPublicCompatibility(Long dshVersionId) {
        validateId(dshVersionId);

        DshVersion dshVersion = dshVersionRepository
                .findById(dshVersionId)
                .orElseThrow(() ->
                        new EntityNotFoundException(
                                "公开宿主版本不存在"
                        )
                );

        if (dshVersion.getStatus() != DshVersionStatus.ACTIVE) {
            throw new EntityNotFoundException(
                    "公开宿主版本不存在"
            );
        }

        return claimRepository.findPublicVerifiedClaims(
                        dshVersionId,
                        ClaimReviewStatus.VERIFIED,
                        PluginVersionStatus.ACTIVE,
                        PluginStatus.PUBLISHED
                )
                .stream()
                .map(PublicHostCompatibilityResponse::from)
                .toList();
    }

    /**
     * 管理员查询全部请求。
     *
     * dshVersionId 为空时查询全部；
     * 不为空时查询指定宿主版本。
     */
    public List<HostVersionConfirmationResponse> findAllForAdmin(
            CurrentUser currentUser,
            Long dshVersionId
    ) {
        requireAdmin(currentUser);

        List<HostVersionConfirmationRequest> requests;

        if (dshVersionId == null) {
            requests = requestRepository
                    .findAllByOrderByCreatedAtDesc();
        } else {
            validateId(dshVersionId);

            dshVersionRepository.findById(dshVersionId)
                    .orElseThrow(() ->
                            new EntityNotFoundException(
                                    "宿主版本不存在"
                            )
                    );

            requests = requestRepository
                    .findByDshVersion_IdOrderByCreatedAtAsc(
                            dshVersionId
                    );
        }

        return requests.stream()
                .map(HostVersionConfirmationResponse::from)
                .toList();
    }

    /**
     * 管理员查询请求详情。
     */
    public HostVersionConfirmationResponse findAdminRequest(
            CurrentUser currentUser,
            Long requestId
    ) {
        requireAdmin(currentUser);
        validateId(requestId);

        HostVersionConfirmationRequest request =
                requestRepository.findById(requestId)
                        .orElseThrow(() ->
                                new EntityNotFoundException(
                                        "宿主版本确认请求不存在"
                                )
                        );

        return HostVersionConfirmationResponse.from(request);
    }

    /**
     * 管理员补齐缺失请求。
     *
     * 幂等：已存在请求或兼容性声明的插件版本会被跳过。
     */
    @Transactional
    public int regenerateMissingForAdmin(
            CurrentUser currentUser,
            Long dshVersionId
    ) {
        requireAdmin(currentUser);
        validateId(dshVersionId);

        DshVersion dshVersion = dshVersionRepository
                .findById(dshVersionId)
                .orElseThrow(() ->
                        new EntityNotFoundException(
                                "宿主版本不存在"
                        )
                );

        if (dshVersion.getStatus() != DshVersionStatus.ACTIVE) {
            throw new IllegalArgumentException(
                    "只有 ACTIVE 宿主版本才能补齐确认请求"
            );
        }

        int createdCount =
                generateMissingRequests(dshVersion);

        auditLogService.record(
                currentUser,
                "HOST_CONFIRMATION.GENERATE",
                "DSH_VERSION",
                dshVersionId,
                "管理员补齐宿主版本确认请求，新增数量："
                        + createdCount
        );

        return createdCount;
    }

    /**
     * 生成指定宿主版本尚不存在的确认请求。
     *
     * 同时检查：
     * 1. 已存在的确认请求；
     * 2. 已存在的兼容性声明。
     *
     * 第二项防止管理员补齐历史请求时，
     * 对已有声明的插件版本再次生成重复确认任务。
     */
    private int generateMissingRequests(DshVersion dshVersion) {
        Long dshVersionId = dshVersion.getId();

        List<PluginVersion> eligibleVersions =
                pluginVersionRepository.findEligibleVersionsWithPlugin(
                        PluginVersionStatus.ACTIVE,
                        PluginStatus.PUBLISHED
                );

        if (eligibleVersions.isEmpty()) {
            return 0;
        }

        Set<Long> existingRequestPluginIds =
                requestRepository.findByDshVersion_Id(dshVersionId)
                        .stream()
                        .map(item -> item.getPluginVersion().getId())
                        .collect(Collectors.toSet());

        Set<Long> existingClaimPluginIds =
                claimRepository.findByDshVersion_Id(dshVersionId)
                        .stream()
                        .map(item -> item.getPluginVersion().getId())
                        .collect(Collectors.toSet());

        List<HostVersionConfirmationRequest> newRequests =
                new ArrayList<>();

        for (PluginVersion pluginVersion : eligibleVersions) {
            Long pluginVersionId = pluginVersion.getId();

            if (existingRequestPluginIds.contains(pluginVersionId)
                    || existingClaimPluginIds.contains(pluginVersionId)) {
                continue;
            }

            newRequests.add(
                    new HostVersionConfirmationRequest(
                            pluginVersion,
                            dshVersion
                    )
            );
        }

        if (newRequests.isEmpty()) {
            return 0;
        }

        requestRepository.saveAllAndFlush(newRequests);

        return newRequests.size();
    }

    private String normalizeNote(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        String normalized = value.trim();

        if (normalized.length() > MAX_NOTE_LENGTH) {
            throw new IllegalArgumentException(
                    "响应说明不能超过1000个字符"
            );
        }

        return normalized;
    }

    /**
     * 证据链接只接受绝对 HTTP/HTTPS URL。
     */
    private String normalizeEvidenceUrl(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        String normalized = value.trim();

        if (normalized.length() > MAX_EVIDENCE_URL_LENGTH) {
            throw new IllegalArgumentException(
                    "证据地址不能超过500个字符"
            );
        }

        try {
            URI uri = new URI(normalized);
            String scheme = uri.getScheme();

            boolean validScheme =
                    scheme != null
                            && (
                            scheme.equalsIgnoreCase("http")
                                    || scheme.equalsIgnoreCase("https")
                    );

            if (!validScheme
                    || uri.getHost() == null
                    || uri.getUserInfo() != null) {
                throw new IllegalArgumentException(
                        "证据地址必须是有效的 HTTP/HTTPS 地址"
                );
            }

        } catch (URISyntaxException exception) {
            throw new IllegalArgumentException(
                    "证据地址格式不正确"
            );
        }

        return normalized;
    }

    private void validateId(Long id) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException(
                    "ID 必须为正整数"
            );
        }
    }

    private void requirePublisher(CurrentUser currentUser) {
        if (currentUser == null
                || currentUser.userId() == null
                || currentUser.role() != UserRole.PUBLISHER) {
            throw new AccessDeniedException(
                    "需要发布者权限"
            );
        }
    }

    private void requireAdmin(CurrentUser currentUser) {
        if (currentUser == null
                || currentUser.userId() == null
                || currentUser.role() != UserRole.ADMIN) {
            throw new AccessDeniedException(
                    "需要管理员权限"
            );
        }
    }
}