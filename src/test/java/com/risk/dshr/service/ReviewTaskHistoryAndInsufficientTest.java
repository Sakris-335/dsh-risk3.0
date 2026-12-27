package com.risk.dshr.service;

import com.risk.dshr.entity.ConstraintConflict;
import com.risk.dshr.entity.Plugin;
import com.risk.dshr.entity.ReviewTask;
import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.*;
import com.risk.dshr.repository.*;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.dto.PageResponse;
import com.risk.dshr.dto.response.ReviewTaskResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReviewTaskHistoryAndInsufficientTest {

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

        lenient().when(admin.getId()).thenReturn(20L);
        lenient().when(admin.getUsername()).thenReturn("admin");

        lenient().when(publisher.getId()).thenReturn(10L);
        lenient().when(publisher.getUsername()).thenReturn("publisher");

        lenient().when(sysUserRepository.findById(20L))
                .thenReturn(Optional.of(admin));
    }

    @Test
    void markInsufficientPluginShouldUpdateDomainTaskAndAudit() {
        ReviewTask task = pendingTask(
                ReviewTargetType.PLUGIN,
                77L
        );

        Plugin plugin = mock(Plugin.class);

        when(reviewTaskRepository.findById(100L))
                .thenReturn(Optional.of(task));

        when(pluginRepository.findById(77L))
                .thenReturn(Optional.of(plugin));

        when(plugin.getStatus())
                .thenReturn(PluginStatus.PENDING);

        when(reviewTaskRepository.save(any(ReviewTask.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ReviewTaskResponse response = service.markInsufficient(
                adminUser,
                100L,
                "请补充插件仓库来源和版本发布证据"
        );

        verify(plugin).setStatus(PluginStatus.INSUFFICIENT);
        verify(pluginRepository).save(plugin);

        assertEquals(
                ReviewTaskStatus.INSUFFICIENT,
                task.getStatus()
        );
        assertEquals(
                "请补充插件仓库来源和版本发布证据",
                task.getComment()
        );
        assertEquals(admin, task.getReviewer());
        assertNotNull(task.getReviewedAt());
        assertEquals(77L, response.targetId());

        verify(auditLogService).record(
                adminUser,
                "REVIEW.INSUFFICIENT",
                "PLUGIN",
                77L,
                "请补充插件仓库来源和版本发布证据"
        );
    }

    @Test
    void markInsufficientClaimAndRelationShouldUpdateDomainStatus()
            throws Exception {
        ReviewTask claimTask = pendingTask(
                ReviewTargetType.CLAIM,
                88L
        );

        ReviewTask relationTask = pendingTask(
                ReviewTargetType.MANUAL_RELATION,
                99L
        );

        when(reviewTaskRepository.findById(101L))
                .thenReturn(Optional.of(claimTask));

        when(reviewTaskRepository.findById(102L))
                .thenReturn(Optional.of(relationTask));

        when(reviewTaskRepository.save(any(ReviewTask.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        service.markInsufficient(
                adminUser,
                101L,
                "请补充兼容性验证证据"
        );

        service.markInsufficient(
                adminUser,
                102L,
                "请补充人工关系的来源说明"
        );

        verify(claimService).reviewClaim(
                20L,
                88L,
                ClaimReviewStatus.INSUFFICIENT
        );

        verify(relationService).reviewRelation(
                20L,
                99L,
                RelationStatus.INSUFFICIENT
        );

        assertEquals(
                ReviewTaskStatus.INSUFFICIENT,
                claimTask.getStatus()
        );

        assertEquals(
                ReviewTaskStatus.INSUFFICIENT,
                relationTask.getStatus()
        );

        verify(auditLogService).record(
                adminUser,
                "REVIEW.INSUFFICIENT",
                "CLAIM",
                88L,
                "请补充兼容性验证证据"
        );

        verify(auditLogService).record(
                adminUser,
                "REVIEW.INSUFFICIENT",
                "MANUAL_RELATION",
                99L,
                "请补充人工关系的来源说明"
        );
    }

    @Test
    void markInsufficientConflictShouldPreserveCandidateAndAudit()
            throws Exception {
        ReviewTask task = pendingTask(
                ReviewTargetType.CONSTRAINT_CONFLICT,
                500L
        );

        ConstraintConflict conflict = mock(ConstraintConflict.class);

        when(reviewTaskRepository.findById(103L))
                .thenReturn(Optional.of(task));

        when(conflictRepository.findById(500L))
                .thenReturn(Optional.of(conflict));

        when(reviewTaskRepository.save(any(ReviewTask.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        service.markInsufficient(
                adminUser,
                103L,
                "当前 MUS 证据需要补充"
        );

        verify(conflict).markInsufficient(admin);
        verify(conflictRepository).save(conflict);

        assertEquals(
                ReviewTaskStatus.INSUFFICIENT,
                task.getStatus()
        );

        verify(auditLogService).record(
                adminUser,
                "REVIEW.INSUFFICIENT",
                "CONSTRAINT_CONFLICT",
                500L,
                "当前 MUS 证据需要补充"
        );
    }

    @Test
    void insufficientRequiresReasonAndAdminPermission() {
        assertThrows(
                IllegalArgumentException.class,
                () -> service.markInsufficient(
                        adminUser,
                        100L,
                        "   "
                )
        );

        assertThrows(
                AccessDeniedException.class,
                () -> service.markInsufficient(
                        publisherUser,
                        100L,
                        "越权操作"
                )
        );

        verifyNoInteractions(
                reviewTaskRepository,
                pluginRepository,
                claimService,
                relationService,
                conflictRepository,
                auditLogService
        );
    }

    @Test
    void historyPageShouldApplyFiltersAndValidatePageBoundary() {
        PageImpl<ReviewTask> sourcePage = new PageImpl<>(
                List.of(),
                PageRequest.of(1, 5),
                12
        );

        when(reviewTaskRepository.search(
                eq(ReviewTaskStatus.INSUFFICIENT),
                eq(ReviewTargetType.CLAIM),
                eq(42L),
                eq("publisher"),
                any(Pageable.class)
        )).thenReturn(sourcePage);

        PageResponse<ReviewTaskResponse> response =
                service.findPage(
                        adminUser,
                        1,
                        5,
                        ReviewTaskStatus.INSUFFICIENT,
                        ReviewTargetType.CLAIM,
                        " publisher ",
                        42L
                );

        assertEquals(1, response.page());
        assertEquals(5, response.size());
        assertEquals(12L, response.totalElements());
        assertEquals(3, response.totalPages());

        ArgumentCaptor<Pageable> pageableCaptor =
                ArgumentCaptor.forClass(Pageable.class);

        verify(reviewTaskRepository).search(
                eq(ReviewTaskStatus.INSUFFICIENT),
                eq(ReviewTargetType.CLAIM),
                eq(42L),
                eq("publisher"),
                pageableCaptor.capture()
        );

        Pageable pageable = pageableCaptor.getValue();

        assertEquals(1, pageable.getPageNumber());
        assertEquals(5, pageable.getPageSize());

        assertEquals(
                org.springframework.data.domain.Sort.Direction.DESC,
                pageable.getSort().getOrderFor("createdAt").getDirection()
        );

        assertEquals(
                org.springframework.data.domain.Sort.Direction.DESC,
                pageable.getSort().getOrderFor("id").getDirection()
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> service.findPage(
                        adminUser,
                        -1,
                        5,
                        null,
                        null,
                        null,
                        null
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> service.findPage(
                        adminUser,
                        0,
                        51,
                        null,
                        null,
                        null,
                        null
                )
        );
    }

    private ReviewTask pendingTask(
            ReviewTargetType targetType,
            Long targetId
    ) {
        ReviewTask task = new ReviewTask();
        task.setTargetType(targetType);
        task.setTargetId(targetId);
        task.setSubmitter(publisher);
        task.setStatus(ReviewTaskStatus.PENDING);
        return task;
    }
}