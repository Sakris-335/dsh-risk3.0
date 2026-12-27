package com.risk.dshr.service;

import com.risk.dshr.entity.ConstraintConflict;
import com.risk.dshr.entity.ReviewTask;
import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.*;
import com.risk.dshr.repository.*;
import com.risk.dshr.security.CurrentUser;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ConstraintConflictReviewTest {

    @Mock
    private ReviewTaskRepository reviewTaskRepository;

    @Mock
    private PluginRepository pluginRepository;

    @Mock
    private CompatibilityClaimRepository claimRepository;

    @Mock
    private CompatibilityRelationRepository relationRepository;

    @Mock
    private ConstraintConflictRepository conflictRepository;

    @Mock
    private SysUserRepository sysUserRepository;

    @Mock
    private CompatibilityClaimService claimService;

    @Mock
    private CompatibilityRelationService relationService;

    @Mock
    private AuditLogService auditLogService;

    @Mock
    private SysUser admin;

    private ReviewTaskService service;

    private final CurrentUser adminUser =
            new CurrentUser(20L, "admin", UserRole.ADMIN);

    private final CurrentUser publisherUser =
            new CurrentUser(10L, "publisher", UserRole.PUBLISHER);

    @BeforeEach
    void setUp() {
        service = new ReviewTaskService(
                reviewTaskRepository,
                pluginRepository,
                claimRepository,
                relationRepository,
                conflictRepository,
                sysUserRepository,
                claimService,
                relationService,
                auditLogService
        );

        lenient().when(sysUserRepository.findById(20L))
                .thenReturn(Optional.of(admin));
        lenient().when(admin.getId()).thenReturn(20L);
    }

    @Test
    void approveConflictShouldVerifyCandidateAndTask() {
        ReviewTask task = pendingConflictTask(100L, 500L);
        ConstraintConflict conflict = mock(ConstraintConflict.class);

        when(reviewTaskRepository.findById(100L))
                .thenReturn(Optional.of(task));
        when(conflictRepository.findById(500L))
                .thenReturn(Optional.of(conflict));
        when(reviewTaskRepository.save(any(ReviewTask.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        service.approve(adminUser, 100L, "证据确认");

        verify(conflict).verify(admin);
        verify(conflictRepository).save(conflict);

        verify(task).setStatus(ReviewTaskStatus.APPROVED);
        verify(task).setReviewer(admin);
        verify(task).setComment("证据确认");
        verify(reviewTaskRepository).save(task);

        verify(auditLogService).record(
                adminUser,
                "REVIEW.APPROVE",
                "CONSTRAINT_CONFLICT",
                500L,
                "管理员审核通过"
        );

        verifyNoInteractions(claimService, relationService);
    }

    @Test
    void rejectConflictShouldRejectCandidateAndTask() {
        ReviewTask task = pendingConflictTask(101L, 501L);
        ConstraintConflict conflict = mock(ConstraintConflict.class);

        when(reviewTaskRepository.findById(101L))
                .thenReturn(Optional.of(task));
        when(conflictRepository.findById(501L))
                .thenReturn(Optional.of(conflict));
        when(reviewTaskRepository.save(any(ReviewTask.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        service.reject(adminUser, 101L, "MUS 证据不足");

        verify(conflict).reject(admin);
        verify(conflictRepository).save(conflict);

        verify(task).setStatus(ReviewTaskStatus.REJECTED);
        verify(task).setReviewer(admin);
        verify(task).setComment("MUS 证据不足");
        verify(reviewTaskRepository).save(task);

        verify(auditLogService).record(
                adminUser,
                "REVIEW.REJECT",
                "CONSTRAINT_CONFLICT",
                501L,
                "管理员驳回审核任务"
        );
    }

    @Test
    void publisherCannotApproveConflict() {
        assertThrows(
                AccessDeniedException.class,
                () -> service.approve(
                        publisherUser,
                        100L,
                        "尝试越权"
                )
        );

        verifyNoInteractions(
                reviewTaskRepository,
                conflictRepository,
                auditLogService
        );
    }

    @Test
    void nonPendingTaskCannotApproveConflictAgain() {
        ReviewTask task = mock(ReviewTask.class);

        when(reviewTaskRepository.findById(102L))
                .thenReturn(Optional.of(task));
        when(task.getStatus())
                .thenReturn(ReviewTaskStatus.APPROVED);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.approve(
                        adminUser,
                        102L,
                        "重复审批"
                )
        );

        verifyNoInteractions(conflictRepository, auditLogService);
    }

    private ReviewTask pendingConflictTask(
            Long taskId,
            Long conflictId
    ) {
        ReviewTask task = mock(ReviewTask.class);

        when(task.getId()).thenReturn(taskId);
        when(task.getTargetType())
                .thenReturn(ReviewTargetType.CONSTRAINT_CONFLICT);
        when(task.getTargetId()).thenReturn(conflictId);
        when(task.getStatus())
                .thenReturn(ReviewTaskStatus.PENDING);
        when(task.getSubmitter()).thenReturn(admin);

        return task;
    }
}