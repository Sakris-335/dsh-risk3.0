package com.risk.dshr.service;

import com.risk.dshr.dto.response.ReviewTaskResponse;
import com.risk.dshr.entity.*;
import com.risk.dshr.entity.enums.*;
import com.risk.dshr.repository.*;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.dto.PageResponse;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class ReviewTaskService {

    private static final String PENDING_TARGET_CONSTRAINT =
            "uk_review_task_pending_target";

    private static final int MAX_PAGE_SIZE = 50;
    private static final int MAX_SUBMITTER_KEYWORD_LENGTH = 100;
    private static final int MAX_COMMENT_LENGTH = 2000;

    private final ReviewTaskRepository reviewTaskRepository;
    private final PluginRepository pluginRepository;
    private final CompatibilityClaimRepository claimRepository;
    private final CompatibilityRelationRepository relationRepository;
    private final ConstraintConflictRepository conflictRepository;
    private final SysUserRepository sysUserRepository;
    private final CompatibilityClaimService claimService;
    private final CompatibilityRelationService relationService;
    private final AuditLogService auditLogService;

    public ReviewTaskService(
            ReviewTaskRepository reviewTaskRepository,
            PluginRepository pluginRepository,
            CompatibilityClaimRepository claimRepository,
            CompatibilityRelationRepository relationRepository,
            ConstraintConflictRepository conflictRepository,
            SysUserRepository sysUserRepository,
            CompatibilityClaimService claimService,
            CompatibilityRelationService relationService,
            AuditLogService auditLogService
    ) {
        this.reviewTaskRepository = reviewTaskRepository;
        this.pluginRepository = pluginRepository;
        this.claimRepository = claimRepository;
        this.relationRepository = relationRepository;
        this.conflictRepository = conflictRepository;
        this.sysUserRepository = sysUserRepository;
        this.claimService = claimService;
        this.relationService = relationService;
        this.auditLogService = auditLogService;
    }

    /**
     * 发布者提交审核。
     *
     * 插件：
     * DRAFT / INSUFFICIENT -> PENDING
     *
     * 声明：
     * 只有 PENDING 声明可以提交。
     *
     * 人工关系：
     * 只有 PENDING 关系可以提交。
     *
     * 冲突候选：
     * 由分析任务自动创建，不允许发布者提交。
     */
    @Transactional
    public ReviewTaskResponse submit(
            CurrentUser currentUser,
            ReviewTargetType targetType,
            Long targetId
    ) {
        requirePublisher(currentUser);

        if (targetType == null || targetId == null) {
            throw new IllegalArgumentException("审核目标不能为空");
        }

        if (targetId <= 0) {
            throw new IllegalArgumentException("审核目标 ID 必须大于0");
        }

        if (targetType == ReviewTargetType.CONSTRAINT_CONFLICT) {
            throw new IllegalArgumentException(
                    "冲突候选由系统分析自动生成，不能由发布者直接提交"
            );
        }

        if (targetType != ReviewTargetType.PLUGIN
                && targetType != ReviewTargetType.CLAIM
                && targetType != ReviewTargetType.MANUAL_RELATION) {
            throw new IllegalArgumentException("不支持的审核目标类型");
        }

        if (reviewTaskRepository.existsByTargetTypeAndTargetIdAndStatus(
                targetType,
                targetId,
                ReviewTaskStatus.PENDING
        )) {
            throw duplicatePendingTaskException();
        }

        SysUser submitter = sysUserRepository.findById(
                currentUser.userId()
        ).orElseThrow(() ->
                new EntityNotFoundException("提交用户不存在")
        );

        switch (targetType) {
            case PLUGIN -> submitPlugin(currentUser, targetId);
            case CLAIM -> validateClaimOwner(currentUser, targetId);
            case MANUAL_RELATION ->
                    validateRelationOwner(currentUser, targetId);
            default -> throw new IllegalArgumentException(
                    "不支持的审核目标类型"
            );
        }

        ReviewTask task = new ReviewTask();
        task.setTargetType(targetType);
        task.setTargetId(targetId);
        task.setSubmitter(submitter);
        task.setStatus(ReviewTaskStatus.PENDING);

        ReviewTask savedTask;

        try {
            savedTask = reviewTaskRepository.save(task);
            reviewTaskRepository.flush();
        } catch (DataIntegrityViolationException exception) {
            if (isPendingTargetConstraintViolation(exception)) {
                throw duplicatePendingTaskException();
            }

            throw exception;
        }

        auditLogService.record(
                currentUser,
                "REVIEW.SUBMIT",
                targetType.name(),
                targetId,
                "发布者提交审核任务"
        );

        return ReviewTaskResponse.from(savedTask);
    }

    /**
     * 保留原有待审核列表行为。
     */
    @Transactional(readOnly = true)
    public List<ReviewTaskResponse> findPending(CurrentUser currentUser) {
        requireAdmin(currentUser);

        return reviewTaskRepository
                .findByStatusOrderByCreatedAtAsc(
                        ReviewTaskStatus.PENDING
                )
                .stream()
                .map(ReviewTaskResponse::from)
                .toList();
    }

    /**
     * 发布者查询自己的审核任务。
     *
     * 只能根据当前登录用户 ID 查询，不能接受客户端传入 submitterId。
     */
    @Transactional(readOnly = true)
    public List<ReviewTaskResponse> findMyTasks(
            CurrentUser currentUser
    ) {
        requirePublisher(currentUser);

        return reviewTaskRepository
                .findBySubmitter_IdOrderByCreatedAtDesc(
                        currentUser.userId()
                )
                .stream()
                .map(ReviewTaskResponse::from)
                .toList();
    }

    /**
     * 管理员审核任务分页查询。
     *
     * status 为 null 时查询所有状态。
     */
    @Transactional(readOnly = true)
    public PageResponse<ReviewTaskResponse> findPage(
            CurrentUser currentUser,
            int page,
            int size,
            ReviewTaskStatus status,
            ReviewTargetType targetType,
            String submitterKeyword,
            Long targetId
    ) {
        requireAdmin(currentUser);
        validatePage(page, size);

        if (targetId != null && targetId <= 0) {
            throw new IllegalArgumentException(
                    "targetId 必须大于0"
            );
        }

        String normalizedKeyword = normalizeOptional(
                submitterKeyword,
                MAX_SUBMITTER_KEYWORD_LENGTH,
                "提交人关键字不能超过100个字符"
        );

        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by(
                        Sort.Order.desc("createdAt"),
                        Sort.Order.desc("id")
                )
        );

        Page<ReviewTask> result = reviewTaskRepository.search(
                status,
                targetType,
                targetId,
                normalizedKeyword,
                pageable
        );

        return PageResponse.from(
                result,
                ReviewTaskResponse::from
        );
    }

    @Transactional(readOnly = true)
    public ReviewTaskResponse findById(
            CurrentUser currentUser,
            Long taskId
    ) {
        requireAdmin(currentUser);

        return ReviewTaskResponse.from(findTask(taskId));
    }

    /**
     * 审核通过。
     */
    @Transactional
    public ReviewTaskResponse approve(
            CurrentUser currentUser,
            Long taskId,
            String comment
    ) {
        requireAdmin(currentUser);

        ReviewTask task = findPendingTask(taskId);
        SysUser reviewer = findReviewer(currentUser);

        switch (task.getTargetType()) {
            case PLUGIN -> approvePlugin(task.getTargetId());

            case CLAIM -> claimService.reviewClaim(
                    currentUser.userId(),
                    task.getTargetId(),
                    ClaimReviewStatus.VERIFIED
            );

            case MANUAL_RELATION -> relationService.reviewRelation(
                    currentUser.userId(),
                    task.getTargetId(),
                    RelationStatus.VERIFIED
            );

            case CONSTRAINT_CONFLICT -> approveConflict(
                    task.getTargetId(),
                    reviewer
            );

            default -> throw new IllegalArgumentException(
                    "当前审核任务类型暂不支持审批"
            );
        }

        task.setStatus(ReviewTaskStatus.APPROVED);
        task.setReviewer(reviewer);
        task.setReviewedAt(LocalDateTime.now());
        task.setComment(normalizeComment(comment));

        ReviewTask savedTask = reviewTaskRepository.save(task);

        auditLogService.record(
                currentUser,
                "REVIEW.APPROVE",
                task.getTargetType().name(),
                task.getTargetId(),
                "管理员审核通过"
        );

        return ReviewTaskResponse.from(savedTask);
    }

    /**
     * 驳回审核。
     */
    @Transactional
    public ReviewTaskResponse reject(
            CurrentUser currentUser,
            Long taskId,
            String comment
    ) {
        requireAdmin(currentUser);

        ReviewTask task = findPendingTask(taskId);
        SysUser reviewer = findReviewer(currentUser);

        switch (task.getTargetType()) {
            case PLUGIN -> rejectPlugin(task.getTargetId());

            case CLAIM -> claimService.reviewClaim(
                    currentUser.userId(),
                    task.getTargetId(),
                    ClaimReviewStatus.REJECTED
            );

            case MANUAL_RELATION -> relationService.reviewRelation(
                    currentUser.userId(),
                    task.getTargetId(),
                    RelationStatus.REJECTED
            );

            case CONSTRAINT_CONFLICT -> rejectConflict(
                    task.getTargetId(),
                    reviewer
            );

            default -> throw new IllegalArgumentException(
                    "当前审核任务类型暂不支持驳回"
            );
        }

        task.setStatus(ReviewTaskStatus.REJECTED);
        task.setReviewer(reviewer);
        task.setReviewedAt(LocalDateTime.now());
        task.setComment(normalizeComment(comment));

        ReviewTask savedTask = reviewTaskRepository.save(task);

        auditLogService.record(
                currentUser,
                "REVIEW.REJECT",
                task.getTargetType().name(),
                task.getTargetId(),
                "管理员驳回审核任务"
        );

        return ReviewTaskResponse.from(savedTask);
    }

    /**
     * 标记审核材料不足。
     *
     * 原因必填，长度最多2000。
     * 审核任务、领域状态和审计记录在同一事务内提交。
     */
    @Transactional
    public ReviewTaskResponse markInsufficient(
            CurrentUser currentUser,
            Long taskId,
            String reason
    ) {
        requireAdmin(currentUser);

        String normalizedReason = normalizeRequiredComment(reason);
        ReviewTask task = findPendingTask(taskId);
        SysUser reviewer = findReviewer(currentUser);

        switch (task.getTargetType()) {
            case PLUGIN -> markPluginInsufficient(task.getTargetId());

            case CLAIM -> claimService.reviewClaim(
                    currentUser.userId(),
                    task.getTargetId(),
                    ClaimReviewStatus.INSUFFICIENT
            );

            case MANUAL_RELATION -> relationService.reviewRelation(
                    currentUser.userId(),
                    task.getTargetId(),
                    RelationStatus.INSUFFICIENT
            );

            case CONSTRAINT_CONFLICT -> markConflictInsufficient(
                    task.getTargetId(),
                    reviewer
            );

            default -> throw new IllegalArgumentException(
                    "当前审核任务类型暂不支持标记材料不足"
            );
        }

        task.setStatus(ReviewTaskStatus.INSUFFICIENT);
        task.setReviewer(reviewer);
        task.setReviewedAt(LocalDateTime.now());
        task.setComment(normalizedReason);

        ReviewTask savedTask = reviewTaskRepository.save(task);

        /*
         * 审计摘要直接记录审核原因。
         * 不将用户提交的原因拼接到更长的固定字符串中，
         * 避免超过 AuditLogService 的摘要长度限制。
         */
        auditLogService.record(
                currentUser,
                "REVIEW.INSUFFICIENT",
                task.getTargetType().name(),
                task.getTargetId(),
                normalizedReason
        );

        return ReviewTaskResponse.from(savedTask);
    }

    /**
     * 管理员撤销人工关系。
     *
     * 状态规则：
     * VERIFIED -> REVOKED
     *
     * 幂等规则：
     * MANUAL + REVOKED 再次请求时直接成功返回，
     * 不重复更新，也不重复写审计。
     *
     * PESSIMISTIC_WRITE 保证并发撤销请求串行执行。
     */
    @Transactional
    public void revokeRelation(
            CurrentUser currentUser,
            Long relationId
    ) {
        requireAdmin(currentUser);

        if (relationId == null || relationId <= 0) {
            throw new IllegalArgumentException(
                    "关系 ID 必须为正整数"
            );
        }

        CompatibilityRelation relation =
                relationRepository.findByIdForUpdate(relationId)
                        .orElseThrow(() ->
                                new EntityNotFoundException("关系不存在")
                        );

        if (relation.getSource() != RelationSource.MANUAL) {
            throw new IllegalArgumentException(
                    "只有 MANUAL 来源的人工关系才能撤销"
            );
        }

        /*
         * 已撤销记录属于幂等成功。
         * 不再重复写审计，避免审计日志被重试请求污染。
         */
        if (relation.getStatus() == RelationStatus.REVOKED) {
            return;
        }

        if (relation.getStatus() != RelationStatus.VERIFIED) {
            throw new IllegalArgumentException(
                    "只有已审核通过的关系才能撤销"
            );
        }

        relationService.revokeRelation(
                currentUser.userId(),
                relationId
        );

        /*
         * 业务状态更新和审计写入处于同一事务。
         * 审计失败时，REVOKED 状态也会回滚。
         */
        auditLogService.record(
                currentUser,
                "RELATION.REVOKE",
                ReviewTargetType.MANUAL_RELATION.name(),
                relationId,
                "管理员撤销已审核通过的人工关系"
        );
    }

    private void submitPlugin(
            CurrentUser currentUser,
            Long pluginId
    ) {
        Plugin plugin = pluginRepository.findById(pluginId)
                .orElseThrow(() ->
                        new EntityNotFoundException("插件不存在")
                );

        if (plugin.getPublisher() == null
                || !currentUser.userId().equals(
                        plugin.getPublisher().getId())) {
            throw new EntityNotFoundException("插件不存在");
        }

        if (plugin.getStatus() != PluginStatus.DRAFT
                && plugin.getStatus() != PluginStatus.INSUFFICIENT) {
            throw new IllegalArgumentException(
                    "只有 DRAFT 或 INSUFFICIENT 状态的插件才能提交审核"
            );
        }

        plugin.setStatus(PluginStatus.PENDING);
        pluginRepository.save(plugin);
    }

    private void validateClaimOwner(
            CurrentUser currentUser,
            Long claimId
    ) {
        CompatibilityClaim claim = claimRepository.findById(claimId)
                .orElseThrow(() ->
                        new EntityNotFoundException("兼容性声明不存在")
                );

        if (claim.getCreatedBy() == null
                || !currentUser.userId().equals(
                        claim.getCreatedBy().getId())) {
            throw new EntityNotFoundException("兼容性声明不存在");
        }

        if (claim.getReviewStatus() != ClaimReviewStatus.PENDING) {
            throw new IllegalArgumentException(
                    "只有 PENDING 状态的声明才能提交审核"
            );
        }
    }

    private void validateRelationOwner(
            CurrentUser currentUser,
            Long relationId
    ) {
        CompatibilityRelation relation = relationRepository
                .findById(relationId)
                .orElseThrow(() ->
                        new EntityNotFoundException("关系不存在")
                );

        if (relation.getCreatedBy() == null
                || !currentUser.userId().equals(
                        relation.getCreatedBy().getId())) {
            throw new EntityNotFoundException("关系不存在");
        }

        if (relation.getSource() != RelationSource.MANUAL) {
            throw new IllegalArgumentException(
                    "只有 MANUAL 来源的关系才能提交审核"
            );
        }

        if (relation.getStatus() != RelationStatus.PENDING) {
            throw new IllegalArgumentException(
                    "只有 PENDING 状态的关系才能提交审核"
            );
        }
    }

    private void approvePlugin(Long pluginId) {
        Plugin plugin = pluginRepository.findById(pluginId)
                .orElseThrow(() ->
                        new EntityNotFoundException("插件不存在")
                );

        if (plugin.getStatus() != PluginStatus.PENDING) {
            throw new IllegalArgumentException(
                    "插件当前状态不是 PENDING"
            );
        }

        plugin.setStatus(PluginStatus.PUBLISHED);
        pluginRepository.save(plugin);
    }

    private void rejectPlugin(Long pluginId) {
        Plugin plugin = pluginRepository.findById(pluginId)
                .orElseThrow(() ->
                        new EntityNotFoundException("插件不存在")
                );

        if (plugin.getStatus() != PluginStatus.PENDING) {
            throw new IllegalArgumentException(
                    "插件当前状态不是 PENDING"
            );
        }

        plugin.setStatus(PluginStatus.REJECTED);
        pluginRepository.save(plugin);
    }

    private void markPluginInsufficient(Long pluginId) {
        Plugin plugin = pluginRepository.findById(pluginId)
                .orElseThrow(() ->
                        new EntityNotFoundException("插件不存在")
                );

        if (plugin.getStatus() != PluginStatus.PENDING) {
            throw new IllegalArgumentException(
                    "只有 PENDING 状态的插件才能标记材料不足"
            );
        }

        plugin.setStatus(PluginStatus.INSUFFICIENT);
        pluginRepository.save(plugin);
    }

    private void approveConflict(
            Long conflictId,
            SysUser reviewer
    ) {
        ConstraintConflict conflict = conflictRepository
                .findById(conflictId)
                .orElseThrow(() ->
                        new EntityNotFoundException("冲突候选不存在")
                );

        conflict.verify(reviewer);
        conflictRepository.save(conflict);
    }

    private void rejectConflict(
            Long conflictId,
            SysUser reviewer
    ) {
        ConstraintConflict conflict = conflictRepository
                .findById(conflictId)
                .orElseThrow(() ->
                        new EntityNotFoundException("冲突候选不存在")
                );

        conflict.reject(reviewer);
        conflictRepository.save(conflict);
    }

    private void markConflictInsufficient(
            Long conflictId,
            SysUser reviewer
    ) {
        ConstraintConflict conflict = conflictRepository
                .findById(conflictId)
                .orElseThrow(() ->
                        new EntityNotFoundException("冲突候选不存在")
                );

        conflict.markInsufficient(reviewer);
        conflictRepository.save(conflict);
    }

    private ReviewTask findTask(Long taskId) {
        if (taskId == null || taskId <= 0) {
            throw new IllegalArgumentException("审核任务 ID 不合法");
        }

        return reviewTaskRepository.findById(taskId)
                .orElseThrow(() ->
                        new EntityNotFoundException("审核任务不存在")
                );
    }

    private ReviewTask findPendingTask(Long taskId) {
        ReviewTask task = findTask(taskId);

        if (task.getStatus() != ReviewTaskStatus.PENDING) {
            throw new IllegalArgumentException(
                    "审核任务不是待审核状态"
            );
        }

        return task;
    }

    private SysUser findReviewer(CurrentUser currentUser) {
        return sysUserRepository.findById(currentUser.userId())
                .orElseThrow(() ->
                        new EntityNotFoundException("审核用户不存在")
                );
    }

    private void requirePublisher(CurrentUser currentUser) {
        if (currentUser == null
                || currentUser.role() != UserRole.PUBLISHER) {
            throw new AccessDeniedException("需要发布者权限");
        }
    }

    private void requireAdmin(CurrentUser currentUser) {
        if (currentUser == null
                || currentUser.role() != UserRole.ADMIN) {
            throw new AccessDeniedException("需要管理员权限");
        }
    }

    private void validatePage(int page, int size) {
        if (page < 0) {
            throw new IllegalArgumentException(
                    "page 不能小于0"
            );
        }

        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException(
                    "size 必须在1到50之间"
            );
        }
    }

    private String normalizeOptional(
            String value,
            int maxLength,
            String lengthMessage
    ) {
        if (value == null || value.isBlank()) {
            return null;
        }

        String normalized = value.trim();

        if (normalized.length() > maxLength) {
            throw new IllegalArgumentException(lengthMessage);
        }

        return normalized;
    }

    private String normalizeRequiredComment(String comment) {
        if (comment == null || comment.isBlank()) {
            throw new IllegalArgumentException(
                    "标记材料不足时必须填写原因"
            );
        }

        String normalized = comment.trim();

        if (normalized.length() > MAX_COMMENT_LENGTH) {
            throw new IllegalArgumentException(
                    "审核原因不能超过2000个字符"
            );
        }

        return normalized;
    }

    private String normalizeComment(String comment) {
        if (comment == null || comment.isBlank()) {
            return null;
        }

        String normalized = comment.trim();

        if (normalized.length() > MAX_COMMENT_LENGTH) {
            throw new IllegalArgumentException(
                    "审核意见不能超过2000个字符"
            );
        }

        return normalized;
    }

    private IllegalArgumentException duplicatePendingTaskException() {
        return new IllegalArgumentException(
                "该目标已有待审核任务"
        );
    }

    private boolean isPendingTargetConstraintViolation(
            Throwable exception
    ) {
        Throwable current = exception;

        while (current != null) {
            String message = current.getMessage();

            if (message != null
                    && message.contains(PENDING_TARGET_CONSTRAINT)) {
                return true;
            }

            current = current.getCause();
        }

        return false;
    }
}