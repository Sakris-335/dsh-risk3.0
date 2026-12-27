package com.risk.dshr.service;

import com.risk.dshr.entity.*;
import com.risk.dshr.entity.enums.*;
import com.risk.dshr.repository.*;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.dto.HostVersionConfirmationResponseRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import jakarta.persistence.EntityNotFoundException;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class HostVersionConfirmationServiceTest {

    @Mock
    private HostVersionConfirmationRequestRepository requestRepository;

    @Mock
    private PluginVersionRepository pluginVersionRepository;

    @Mock
    private DshVersionRepository dshVersionRepository;

    @Mock
    private CompatibilityClaimRepository claimRepository;

    @Mock
    private CompatibilityClaimService claimService;

    @Mock
    private ReviewTaskService reviewTaskService;

    @Mock
    private AuditLogService auditLogService;

    @InjectMocks
    private HostVersionConfirmationService service;

    private final CurrentUser publisher = new CurrentUser(
            2L,
            "publisher",
            UserRole.PUBLISHER
    );

    @Test
    void generationShouldOnlyCreateEligibleRequestsAndBeIdempotent() {
        DshVersion dshVersion = activeDshVersion();
        PluginVersion pluginVersion = eligiblePluginVersion();

        HostVersionConfirmationRequest existingRequest =
                new HostVersionConfirmationRequest(
                        pluginVersion,
                        dshVersion
                );

        when(pluginVersionRepository.findEligibleVersionsWithPlugin(
                PluginVersionStatus.ACTIVE,
                PluginStatus.PUBLISHED
        )).thenReturn(List.of(pluginVersion));

        when(requestRepository.findByDshVersion_Id(100L))
                .thenReturn(
                        List.of(),
                        List.of(existingRequest)
                );

        when(claimRepository.findByDshVersion_Id(100L))
                .thenReturn(List.of());

        when(requestRepository.saveAllAndFlush(anyList()))
                .thenAnswer(invocation -> invocation.getArgument(0));

        int firstCreated =
                service.generateForNewVersion(dshVersion);

        int secondCreated =
                service.generateForNewVersion(dshVersion);

        assertEquals(1, firstCreated);
        assertEquals(0, secondCreated);

        verify(pluginVersionRepository, times(2))
                .findEligibleVersionsWithPlugin(
                        PluginVersionStatus.ACTIVE,
                        PluginStatus.PUBLISHED
                );

        verify(requestRepository, times(1))
                .saveAllAndFlush(anyList());

        verifyNoInteractions(auditLogService);
    }

    @Test
    void deferShouldNotCreateClaimOrReviewTask() {
        HostVersionConfirmationRequest entity =
                confirmationRequest(
                        50L,
                        activeDshVersion()
                );

        when(requestRepository
                .findByIdAndPluginVersion_Plugin_Publisher_Id(
                        50L,
                        2L
                ))
                .thenReturn(Optional.of(entity));

        when(requestRepository.saveAndFlush(entity))
                .thenReturn(entity);

        var result = service.respond(
                publisher,
                50L,
                new HostVersionConfirmationResponseRequest(
                        HostVersionConfirmationDecision.DEFER,
                        "暂时无法确认",
                        null
                )
        );

        assertEquals(
                HostVersionConfirmationStatus.DEFERRED,
                entity.getStatus()
        );

        assertNull(entity.getResponseStatus());
        assertNull(entity.getCompatibilityClaim());
        assertNull(entity.getRespondedAt());

        assertEquals(
                HostVersionConfirmationStatus.DEFERRED,
                result.status()
        );

        verifyNoInteractions(claimService);
        verifyNoInteractions(reviewTaskService);

        verify(auditLogService).record(
                eq(publisher),
                eq("HOST_CONFIRMATION.DEFER"),
                eq("HOST_CONFIRMATION"),
                eq(50L),
                anyString()
        );
    }

    @Test
    void supportedResponseShouldCreateReconfirmClaimAndReviewTask() {
        HostVersionConfirmationRequest entity =
                confirmationRequest(
                        60L,
                        activeDshVersion()
                );

        CompatibilityClaim savedClaim =
                new CompatibilityClaim();

        savedClaim.setSupportStatus(
                ClaimSupportStatus.SUPPORTED
        );
        savedClaim.setSourceType(
                ClaimSourceType.RECONFIRM
        );
        savedClaim.setReviewStatus(
                ClaimReviewStatus.PENDING
        );

        ReflectionTestUtils.setField(
                savedClaim,
                "id",
                900L
        );

        when(requestRepository
                .findByIdAndPluginVersion_Plugin_Publisher_Id(
                        60L,
                        2L
                ))
                .thenReturn(Optional.of(entity));

        when(claimService.registerClaim(
                eq(2L),
                eq(10L),
                eq(100L),
                any(CompatibilityClaim.class)
        )).thenReturn(savedClaim);

        when(requestRepository.saveAndFlush(entity))
                .thenReturn(entity);

        var result = service.respond(
                publisher,
                60L,
                new HostVersionConfirmationResponseRequest(
                        HostVersionConfirmationDecision.SUPPORTED,
                        "已在该版本完成验证",
                        "https://example.com/compatibility"
                )
        );

        assertEquals(
                HostVersionConfirmationStatus.RESPONDED,
                entity.getStatus()
        );

        assertEquals(
                ClaimSupportStatus.SUPPORTED,
                entity.getResponseStatus()
        );

        assertEquals(900L, result.compatibilityClaimId());

        ArgumentCaptor<CompatibilityClaim> claimCaptor =
                ArgumentCaptor.forClass(CompatibilityClaim.class);

        verify(claimService).registerClaim(
                eq(2L),
                eq(10L),
                eq(100L),
                claimCaptor.capture()
        );

        assertEquals(
                ClaimSourceType.RECONFIRM,
                claimCaptor.getValue().getSourceType()
        );

        assertEquals(
                ClaimSupportStatus.SUPPORTED,
                claimCaptor.getValue().getSupportStatus()
        );

        verify(reviewTaskService).submit(
                publisher,
                ReviewTargetType.CLAIM,
                900L
        );

        verify(auditLogService).record(
                eq(publisher),
                eq("HOST_CONFIRMATION.RESPOND"),
                eq("HOST_CONFIRMATION"),
                eq(60L),
                anyString()
        );
    }

    @Test
    void publisherMustNotRespondToAnotherPublishersRequest() {
        when(requestRepository
                .findByIdAndPluginVersion_Plugin_Publisher_Id(
                        70L,
                        2L
                ))
                .thenReturn(Optional.empty());

        assertThrows(
                EntityNotFoundException.class,
                () -> service.respond(
                        publisher,
                        70L,
                        new HostVersionConfirmationResponseRequest(
                                HostVersionConfirmationDecision.SUPPORTED,
                                null,
                                null
                        )
                )
        );

        verifyNoInteractions(claimService);
        verifyNoInteractions(reviewTaskService);
        verifyNoInteractions(auditLogService);
    }

    @Test
    void archivedHostVersionMustRejectResponse() {
        DshVersion archived = new DshVersion(
                "3.0.0",
                DshVersionChannel.STABLE,
                LocalDate.of(2026, 12, 1),
                null,
                DshVersionStatus.ARCHIVED
        );

        ReflectionTestUtils.setField(
                archived,
                "id",
                100L
        );

        HostVersionConfirmationRequest entity =
                confirmationRequest(80L, archived);

        when(requestRepository
                .findByIdAndPluginVersion_Plugin_Publisher_Id(
                        80L,
                        2L
                ))
                .thenReturn(Optional.of(entity));

        assertThrows(
                IllegalArgumentException.class,
                () -> service.respond(
                        publisher,
                        80L,
                        new HostVersionConfirmationResponseRequest(
                                HostVersionConfirmationDecision.UNSUPPORTED,
                                "不支持",
                                null
                        )
                )
        );

        verifyNoInteractions(claimService);
        verifyNoInteractions(reviewTaskService);
        verifyNoInteractions(auditLogService);
    }

    private DshVersion activeDshVersion() {
        DshVersion version = new DshVersion(
                "3.0.0",
                DshVersionChannel.STABLE,
                LocalDate.of(2026, 12, 1),
                null,
                DshVersionStatus.ACTIVE
        );

        ReflectionTestUtils.setField(
                version,
                "id",
                100L
        );

        return version;
    }

    private PluginVersion eligiblePluginVersion() {
        SysUser publisher = new SysUser(
                "publisher",
                "password-hash",
                "Publisher",
                UserRole.PUBLISHER,
                UserStatus.ACTIVE
        );

        Plugin plugin = new Plugin(
                "Example Plugin",
                "example",
                "example-plugin",
                "https://example.com/plugin",
                "https://example.com/plugin",
                null,
                null,
                PluginStatus.PUBLISHED
        );

        plugin.setPublisher(publisher);

        PluginVersion version = new PluginVersion(
                "1.0.0",
                null,
                null,
                LocalDate.of(2026, 12, 1),
                null,
                PluginVersionStatus.ACTIVE
        );

        version.setPlugin(plugin);

        ReflectionTestUtils.setField(
                version,
                "id",
                10L
        );

        return version;
    }

    private HostVersionConfirmationRequest confirmationRequest(
            Long requestId,
            DshVersion dshVersion
    ) {
        HostVersionConfirmationRequest request =
                new HostVersionConfirmationRequest(
                        eligiblePluginVersion(),
                        dshVersion
                );

        ReflectionTestUtils.setField(
                request,
                "id",
                requestId
        );

        return request;
    }
}