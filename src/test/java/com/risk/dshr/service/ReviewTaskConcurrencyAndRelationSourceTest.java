package com.risk.dshr.service;

import com.risk.dshr.entity.*;
import com.risk.dshr.entity.enums.*;
import com.risk.dshr.repository.*;
import com.risk.dshr.security.CurrentUser;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReviewTaskConcurrencyAndRelationSourceTest {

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
    private Plugin plugin;

    private SysUser admin;
    private SysUser publisher;

    private CompatibilityRelationService compatibilityRelationService;
    private ReviewTaskService reviewTaskService;

    private final CurrentUser adminUser =
            new CurrentUser(1L, "admin", UserRole.ADMIN);

    private final CurrentUser publisherUser =
            new CurrentUser(2L, "publisher", UserRole.PUBLISHER);

    @BeforeEach
    void setUp() {
        admin = new SysUser(
                "admin",
                "hash",
                "Administrator",
                UserRole.ADMIN,
                UserStatus.ACTIVE
        );

        publisher = new SysUser(
                "publisher",
                "hash",
                "Publisher",
                UserRole.PUBLISHER,
                UserStatus.ACTIVE
        );

        compatibilityRelationService =
                new CompatibilityRelationService(
                        relationRepository,
                        mock(PluginVersionRepository.class),
                        sysUserRepository
                );

        reviewTaskService = new ReviewTaskService(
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
    }

    @Test
    void relationEntityShouldRejectRevokeWhenSourceIsNotManual() {
        CompatibilityRelation relation = createVerifiedRelation(null);

        assertThrows(
                IllegalStateException.class,
                relation::revoke
        );

        assertEquals(
                RelationStatus.VERIFIED,
                relation.getStatus()
        );
    }

    @Test
    void compatibilityRelationServiceShouldRejectNonManualSource()
    {
        CompatibilityRelation relation = createVerifiedRelation(null);

        when(sysUserRepository.findById(1L))
                .thenReturn(Optional.of(admin));

        when(relationRepository.findById(100L))
                .thenReturn(Optional.of(relation));

        assertThrows(
                IllegalArgumentException.class,
                () -> compatibilityRelationService.revokeRelation(
                        1L,
                        100L
                )
        );

        verify(relationRepository, never()).save(any());
        assertEquals(
                RelationStatus.VERIFIED,
                relation.getStatus()
        );
    }

    @Test
    void reviewTaskServiceShouldRejectNonManualSource()
    {
        CompatibilityRelation relation = createVerifiedRelation(null);

        when(relationRepository.findByIdForUpdate(100L))
                .thenReturn(Optional.of(relation));

        assertThrows(
                IllegalArgumentException.class,
                () -> reviewTaskService.revokeRelation(
                        adminUser,
                        100L
                )
        );

        verify(relationService, never()).revokeRelation(
                anyLong(),
                anyLong()
        );

        verifyNoInteractions(auditLogService);

        assertEquals(
                RelationStatus.VERIFIED,
                relation.getStatus()
        );
    }

    @Test
    void shouldTranslatePendingTargetUniqueConstraintViolation()
    {
        SysUser publisherForSubmission = mock(SysUser.class);

        when(publisherForSubmission.getId()).thenReturn(2L);

        when(reviewTaskRepository
                .existsByTargetTypeAndTargetIdAndStatus(
                        ReviewTargetType.PLUGIN,
                        200L,
                        ReviewTaskStatus.PENDING
                )).thenReturn(false);

        when(sysUserRepository.findById(2L))
                .thenReturn(Optional.of(publisherForSubmission));

        when(pluginRepository.findById(200L))
                .thenReturn(Optional.of(plugin));

        when(plugin.getPublisher())
                .thenReturn(publisherForSubmission);

        when(plugin.getStatus())
                .thenReturn(PluginStatus.DRAFT);

        when(reviewTaskRepository.save(any(ReviewTask.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        doThrow(new DataIntegrityViolationException(
                "Duplicate entry for key "
                        + "uk_review_task_pending_target"
        )).when(reviewTaskRepository).flush();

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> reviewTaskService.submit(
                        publisherUser,
                        ReviewTargetType.PLUGIN,
                        200L
                )
        );

        assertEquals(
                "该目标已有待审核任务",
                exception.getMessage()
        );

        verify(plugin).setStatus(PluginStatus.PENDING);
        verifyNoInteractions(auditLogService);
    }

    private CompatibilityRelation createVerifiedRelation(
            RelationSource source
    ) {
        return new CompatibilityRelation(
                RelationType.CONFLICT,
                null,
                null,
                "Test relation",
                null,
                source,
                RelationStatus.VERIFIED,
                publisher
        );
    }
}