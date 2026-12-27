package com.risk.dshr.service;

import com.risk.dshr.entity.CompatibilityRelation;
import com.risk.dshr.entity.enums.*;
import com.risk.dshr.repository.*;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.dto.PublisherClaimBatchRequest;
import com.risk.dshr.service.dto.PublisherClaimResponse;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class F5BatchClaimAndRelationRevocationTest {

    private PublisherService publisherService;
    private ReviewTaskService reviewTaskService;
    private PublisherBatchClaimService batchClaimService;

    private CompatibilityRelationRepository relationRepository;
    private CompatibilityRelationService relationService;
    private AuditLogService auditLogService;
    private ReviewTaskService reviewTaskServiceForRevoke;

    private CurrentUser publisher;
    private CurrentUser admin;

    @BeforeEach
    void setUp() {
        publisherService = mock(PublisherService.class);
        reviewTaskService = mock(ReviewTaskService.class);

        batchClaimService = new PublisherBatchClaimService(
                publisherService,
                reviewTaskService
        );

        relationRepository = mock(CompatibilityRelationRepository.class);
        relationService = mock(CompatibilityRelationService.class);
        auditLogService = mock(AuditLogService.class);

        reviewTaskServiceForRevoke = new ReviewTaskService(
                mock(ReviewTaskRepository.class),
                mock(PluginRepository.class),
                mock(CompatibilityClaimRepository.class),
                relationRepository,
                mock(ConstraintConflictRepository.class),
                mock(SysUserRepository.class),
                mock(CompatibilityClaimService.class),
                relationService,
                auditLogService
        );

        publisher = new CurrentUser(
                10L,
                "publisher",
                UserRole.PUBLISHER
        );

        admin = new CurrentUser(
                1L,
                "admin",
                UserRole.ADMIN
        );
    }

    @Test
    void batchClaimsShouldCreateOneReviewTaskPerHostVersion() {
        AtomicLong claimId = new AtomicLong(100);

        when(publisherService.registerClaim(
                eq(publisher),
                eq(77L),
                any()
        )).thenAnswer(invocation -> {
            long id = claimId.incrementAndGet();

            return new PublisherClaimResponse(
                    id,
                    77L,
                    id,
                    ClaimSupportStatus.SUPPORTED,
                    ClaimSourceType.MANUAL,
                    null,
                    ClaimReviewStatus.PENDING,
                    java.time.LocalDateTime.now()
            );
        });

        List<PublisherClaimResponse> result =
                batchClaimService.registerBatch(
                        publisher,
                        77L,
                        new PublisherClaimBatchRequest(
                                List.of(1L, 2L, 3L),
                                ClaimSupportStatus.SUPPORTED,
                                null
                        )
                );

        assertEquals(3, result.size());

        verify(publisherService, times(3))
                .registerClaim(eq(publisher), eq(77L), any());

        verify(reviewTaskService, times(3))
                .submit(
                        eq(publisher),
                        eq(ReviewTargetType.CLAIM),
                        anyLong()
                );
    }

    @Test
    void batchClaimsShouldRejectDuplicateHostVersionIds() {
        assertThrows(
                IllegalArgumentException.class,
                () -> batchClaimService.registerBatch(
                        publisher,
                        77L,
                        new PublisherClaimBatchRequest(
                                List.of(1L, 1L),
                                ClaimSupportStatus.SUPPORTED,
                                null
                        )
                )
        );

        verifyNoInteractions(publisherService, reviewTaskService);
    }

    @Test
    void batchClaimsShouldRejectNonPublisher() {
        assertThrows(
                AccessDeniedException.class,
                () -> batchClaimService.registerBatch(
                        admin,
                        77L,
                        new PublisherClaimBatchRequest(
                                List.of(1L),
                                ClaimSupportStatus.SUPPORTED,
                                null
                        )
                )
        );

        verifyNoInteractions(publisherService, reviewTaskService);
    }

    @Test
    void verifiedManualRelationShouldBeRevokedAndAudited() {
        CompatibilityRelation relation = relation(
                RelationStatus.VERIFIED
        );

        when(relationRepository.findByIdForUpdate(88L))
                .thenReturn(Optional.of(relation));

        reviewTaskServiceForRevoke.revokeRelation(admin, 88L);

        verify(relationService).revokeRelation(1L, 88L);

        verify(auditLogService).record(
                admin,
                "RELATION.REVOKE",
                ReviewTargetType.MANUAL_RELATION.name(),
                88L,
                "管理员撤销已审核通过的人工关系"
        );
    }

    @Test
    void revokedRelationShouldBeIdempotentAndOtherStatusesRejected() {
        CompatibilityRelation revoked = relation(
                RelationStatus.REVOKED
        );

        when(relationRepository.findByIdForUpdate(88L))
                .thenReturn(Optional.of(revoked));

        assertDoesNotThrow(
                () -> reviewTaskServiceForRevoke.revokeRelation(
                        admin,
                        88L
                )
        );

        verifyNoInteractions(relationService, auditLogService);

        reset(relationRepository);

        CompatibilityRelation pending = relation(
                RelationStatus.PENDING
        );

        when(relationRepository.findByIdForUpdate(89L))
                .thenReturn(Optional.of(pending));

        assertThrows(
                IllegalArgumentException.class,
                () -> reviewTaskServiceForRevoke.revokeRelation(
                        admin,
                        89L
                )
        );

        verifyNoInteractions(relationService, auditLogService);
    }

    private CompatibilityRelation relation(RelationStatus status) {
        return new CompatibilityRelation(
                RelationType.CONFLICT,
                null,
                null,
                "测试关系",
                "https://example.com/evidence",
                RelationSource.MANUAL,
                status,
                null
        );
    }
}