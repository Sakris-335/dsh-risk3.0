package com.risk.dshr.service;

import com.risk.dshr.dto.response.ReviewTaskResponse;
import com.risk.dshr.entity.*;
import com.risk.dshr.entity.enums.*;
import com.risk.dshr.repository.*;
import com.risk.dshr.security.CurrentUser;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class ReviewTaskService {

    private static final String PENDING_TARGET_CONSTRAINT =
            "uk_review_task_pending_target";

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
     * 插件：DRAFT -> PENDING
     * 声明：只能提交 PENDING 声明
     * 人工关系：只能提交 PENDING 关系
     *
     * 并发安全由 review_task.pending_target_id 唯一索引最终保证。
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
                    "当前版本暂不支持冲突候选审核"
            );
        }

        if (targetType != ReviewTargetType.PLUGIN
                && targetType != ReviewTargetType.CLAIM
                && targetType != ReviewTargetType.MANUAL_RELATION) {
            throw new IllegalArgumentException("不支持的审核目标类型");
        }

        /*
         * 第一层：业务预检查。
         *
         * 正常重复提交直接返回明确错误，不必等待数据库唯一索引报错。
         * 但此查询不是并发安全保证，真正的保证由唯一索引提供。
         */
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
            /*
             * save 后立即 flush。
             *
             * 唯一键冲突必须在当前业务事务内暴露，
             * 不能等到事务提交阶段才暴露给 Controller。
             */
            savedTask = reviewTaskRepository.save(task);
            reviewTaskRepository.flush();

        } catch (DataIntegrityViolationException exception) {
            if (isPendingTargetConstraintViolation(exception)) {
                throw duplicatePendingTaskException();
            }

            throw exception;
        }

        /*
         * 审计记录与审核任务、领域状态处于同一个事务。
         */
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
     * 管理员查询所有待审核任务。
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
     * 管理员查看审核任务详情。
     */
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
     * 管理员驳回。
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
     * 管理员撤销人工关系。
     */
    @Transactional
    public void revokeRelation(
            CurrentUser currentUser,
            Long relationId
    ) {
        requireAdmin(currentUser);

        CompatibilityRelation relation = relationRepository
                .findById(relationId)
                .orElseThrow(() ->
                        new EntityNotFoundException("关系不存在")
                );

        /*
         * 必须明确限定 MANUAL 来源。
         * 不能仅依赖当前 RelationSource 枚举暂时只有 MANUAL。
         */
        if (relation.getSource() != RelationSource.MANUAL) {
            throw new IllegalArgumentException(
                    "只有 MANUAL 来源的人工关系才能撤销"
            );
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

        auditLogService.record(
                currentUser,
                "RELATION.REVOKE",
                ReviewTargetType.MANUAL_RELATION.name(),
                relationId,
                "管理员撤销已审核通过的人工关系"
        );
    }

    private IllegalArgumentException duplicatePendingTaskException() {
        return new IllegalArgumentException(
                "该目标已有待审核任务"
        );
    }

    /**
     * 只转换指定唯一索引的冲突。
     * 其他数据完整性错误必须原样抛出，避免掩盖真正的数据库问题。
     */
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

    private void submitPlugin(CurrentUser currentUser, Long pluginId) {
        Plugin plugin = pluginRepository.findById(pluginId)
                .orElseThrow(() ->
                        new EntityNotFoundException("插件不存在")
                );

        if (plugin.getPublisher() == null
                || !currentUser.userId().equals(
                        plugin.getPublisher().getId())) {
            throw new EntityNotFoundException("插件不存在");
        }

        if (plugin.getStatus() != PluginStatus.DRAFT) {
            throw new IllegalArgumentException(
                    "只有 DRAFT 状态的插件才能提交审核"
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

    private ReviewTask findTask(Long taskId) {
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

    private String normalizeComment(String comment) {
        if (comment == null || comment.isBlank()) {
            return null;
        }

        return comment.trim();
    }
}