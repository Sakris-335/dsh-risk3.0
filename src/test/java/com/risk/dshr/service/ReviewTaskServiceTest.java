package com.risk.dshr.service;

import com.risk.dshr.entity.*;
import com.risk.dshr.entity.enums.*;
import com.risk.dshr.repository.*;
import com.risk.dshr.security.CurrentUser;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReviewTaskServiceTest {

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
    private SysUser publisher;

    @Mock
    private SysUser admin;

    private ReviewTaskService service;

    private final CurrentUser publisherUser =
            new CurrentUser(10L, "publisher", UserRole.PUBLISHER);

    private final CurrentUser adminUser =
            new CurrentUser(20L, "admin", UserRole.ADMIN);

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

        lenient().when(publisher.getId()).thenReturn(10L);
        lenient().when(publisher.getUsername()).thenReturn("publisher");

        lenient().when(admin.getId()).thenReturn(20L);
        lenient().when(admin.getUsername()).thenReturn("admin");

        lenient().when(sysUserRepository.findById(10L))
                .thenReturn(Optional.of(publisher));
        lenient().when(sysUserRepository.findById(20L))
                .thenReturn(Optional.of(admin));

        lenient().when(reviewTaskRepository.save(any(ReviewTask.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void submitPluginShouldChangeDraftToPending() {
        Plugin plugin = mock(Plugin.class);
        when(pluginRepository.findById(1L))
                .thenReturn(Optional.of(plugin));
        when(plugin.getPublisher()).thenReturn(publisher);
        when(plugin.getStatus()).thenReturn(PluginStatus.DRAFT);

        service.submit(
                publisherUser,
                ReviewTargetType.PLUGIN,
                1L
        );

        verify(plugin).setStatus(PluginStatus.PENDING);
        verify(pluginRepository).save(plugin);

        ArgumentCaptor<ReviewTask> captor =
                ArgumentCaptor.forClass(ReviewTask.class);

        verify(reviewTaskRepository).save(captor.capture());

        assertEquals(
                ReviewTargetType.PLUGIN,
                captor.getValue().getTargetType()
        );
        assertEquals(
                ReviewTaskStatus.PENDING,
                captor.getValue().getStatus()
        );

        verify(auditLogService).record(
                publisherUser,
                "REVIEW.SUBMIT",
                "PLUGIN",
                1L,
                "发布者提交审核任务"
        );
    }

    @Test
    void submitClaimShouldCreatePendingTask() {
        CompatibilityClaim claim = mock(CompatibilityClaim.class);

        when(claimRepository.findById(2L))
                .thenReturn(Optional.of(claim));
        when(claim.getCreatedBy()).thenReturn(publisher);
        when(claim.getReviewStatus())
                .thenReturn(ClaimReviewStatus.PENDING);

        service.submit(
                publisherUser,
                ReviewTargetType.CLAIM,
                2L
        );

        verify(reviewTaskRepository).save(any(ReviewTask.class));
        verify(claimService, never()).reviewClaim(
                anyLong(), anyLong(), any()
        );

        verify(auditLogService).record(
                publisherUser,
                "REVIEW.SUBMIT",
                "CLAIM",
                2L,
                "发布者提交审核任务"
        );
    }

    @Test
    void submitRelationShouldCreatePendingTask() {
        CompatibilityRelation relation =
                mock(CompatibilityRelation.class);

        when(relationRepository.findById(3L))
                .thenReturn(Optional.of(relation));
        when(relation.getCreatedBy()).thenReturn(publisher);
        when(relation.getStatus()).thenReturn(RelationStatus.PENDING);
        when(relation.getSource()).thenReturn(RelationSource.MANUAL);

        service.submit(
                publisherUser,
                ReviewTargetType.MANUAL_RELATION,
                3L
        );

        verify(reviewTaskRepository).save(any(ReviewTask.class));
        verify(relationService, never()).reviewRelation(
                anyLong(), anyLong(), any()
        );

        verify(auditLogService).record(
                publisherUser,
                "REVIEW.SUBMIT",
                "MANUAL_RELATION",
                3L,
                "发布者提交审核任务"
        );
    }

    @Test
    void submitPluginOwnedByAnotherPublisherShouldReturnNotFound() {
        Plugin plugin = mock(Plugin.class);
        SysUser anotherPublisher = mock(SysUser.class);

        when(pluginRepository.findById(1L))
                .thenReturn(Optional.of(plugin));
        when(plugin.getPublisher()).thenReturn(anotherPublisher);
        when(anotherPublisher.getId()).thenReturn(99L);

        assertThrows(
                EntityNotFoundException.class,
                () -> service.submit(
                        publisherUser,
                        ReviewTargetType.PLUGIN,
                        1L
                )
        );

        verify(reviewTaskRepository, never()).save(any());
        verifyNoInteractions(auditLogService);
    }

    @Test
    void duplicatePendingTaskShouldBeRejected() {
        when(reviewTaskRepository
                .existsByTargetTypeAndTargetIdAndStatus(
                        ReviewTargetType.PLUGIN,
                        1L,
                        ReviewTaskStatus.PENDING
                )).thenReturn(true);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.submit(
                        publisherUser,
                        ReviewTargetType.PLUGIN,
                        1L
                )
        );

        verify(pluginRepository, never()).findById(anyLong());
        verifyNoInteractions(auditLogService);
    }

    @Test
    void approvePluginShouldPublishPluginAndTask() {
        ReviewTask task = pendingPluginTask(1L);

        Plugin plugin = mock(Plugin.class);
        when(pluginRepository.findById(1L))
                .thenReturn(Optional.of(plugin));
        when(plugin.getStatus()).thenReturn(PluginStatus.PENDING);

        when(reviewTaskRepository.findById(100L))
                .thenReturn(Optional.of(task));

        service.approve(adminUser, 100L, "审核通过");

        verify(plugin).setStatus(PluginStatus.PUBLISHED);
        verify(pluginRepository).save(plugin);

        verify(task).setStatus(ReviewTaskStatus.APPROVED);
        verify(task).setReviewer(admin);
        verify(task).setComment("审核通过");
        verify(reviewTaskRepository).save(task);

        verify(auditLogService).record(
                adminUser,
                "REVIEW.APPROVE",
                "PLUGIN",
                1L,
                "管理员审核通过"
        );
    }

    @Test
    void approveClaimShouldDelegateToExistingClaimService() {
        ReviewTask task = pendingTask(
                ReviewTargetType.CLAIM,
                2L
        );

        when(reviewTaskRepository.findById(101L))
                .thenReturn(Optional.of(task));

        service.approve(adminUser, 101L, "声明证据符合要求");

        verify(claimService).reviewClaim(
                20L,
                2L,
                ClaimReviewStatus.VERIFIED
        );

        verify(task).setStatus(ReviewTaskStatus.APPROVED);
        verify(reviewTaskRepository).save(task);

        verify(auditLogService).record(
                adminUser,
                "REVIEW.APPROVE",
                "CLAIM",
                2L,
                "管理员审核通过"
        );
    }

    @Test
    void rejectRelationShouldDelegateToExistingRelationService() {
        ReviewTask task = pendingTask(
                ReviewTargetType.MANUAL_RELATION,
                3L
        );

        when(reviewTaskRepository.findById(102L))
                .thenReturn(Optional.of(task));

        service.reject(adminUser, 102L, "证据不足");

        verify(relationService).reviewRelation(
                20L,
                3L,
                RelationStatus.REJECTED
        );

        verify(task).setStatus(ReviewTaskStatus.REJECTED);
        verify(task).setComment("证据不足");
        verify(reviewTaskRepository).save(task);

        verify(auditLogService).record(
                adminUser,
                "REVIEW.REJECT",
                "MANUAL_RELATION",
                3L,
                "管理员驳回审核任务"
        );
    }

    @Test
    void nonPublisherCannotSubmit() {
        CurrentUser adminAsSubmitter =
                new CurrentUser(20L, "admin", UserRole.ADMIN);

        assertThrows(
                AccessDeniedException.class,
                () -> service.submit(
                        adminAsSubmitter,
                        ReviewTargetType.PLUGIN,
                        1L
                )
        );

        verifyNoInteractions(auditLogService);
    }

    @Test
    void nonPendingTaskCannotBeApproved() {
        ReviewTask task = mock(ReviewTask.class);

        when(reviewTaskRepository.findById(100L))
                .thenReturn(Optional.of(task));
        when(task.getStatus()).thenReturn(ReviewTaskStatus.APPROVED);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.approve(adminUser, 100L, "再次审核")
        );

        verify(claimService, never()).reviewClaim(
                anyLong(), anyLong(), any()
        );
        verify(relationService, never()).reviewRelation(
                anyLong(), anyLong(), any()
        );
        verifyNoInteractions(auditLogService);
    }

    private ReviewTask pendingPluginTask(Long targetId) {
        return pendingTask(ReviewTargetType.PLUGIN, targetId);
    }

    private ReviewTask pendingTask(
            ReviewTargetType targetType,
            Long targetId
    ) {
        ReviewTask task = mock(ReviewTask.class);

        when(task.getTargetType()).thenReturn(targetType);
        when(task.getTargetId()).thenReturn(targetId);
        when(task.getStatus()).thenReturn(ReviewTaskStatus.PENDING);
        when(task.getSubmitter()).thenReturn(publisher);

        return task;
    }
}