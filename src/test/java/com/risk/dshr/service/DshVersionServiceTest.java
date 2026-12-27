package com.risk.dshr.service;

import com.risk.dshr.entity.DshVersion;
import com.risk.dshr.entity.enums.DshVersionChannel;
import com.risk.dshr.entity.enums.DshVersionStatus;
import com.risk.dshr.entity.enums.UserRole;
import com.risk.dshr.repository.DshVersionRepository;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.dto.DshVersionCreateRequest;
import com.risk.dshr.service.dto.DshVersionStatusRequest;
import com.risk.dshr.service.dto.DshVersionUpdateRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DshVersionServiceTest {

    @Mock
    private DshVersionRepository dshVersionRepository;

    @Mock
    private AuditLogService auditLogService;

    @Mock
    private HostVersionConfirmationService confirmationService;

    @InjectMocks
    private DshVersionService dshVersionService;

    private CurrentUser admin;

    @BeforeEach
    void setUp() {
        admin = new CurrentUser(
                1L,
                "admin",
                UserRole.ADMIN
        );
    }

    @Test
    void publicListShouldOnlyQueryActiveVersions() {
        DshVersion active = new DshVersion(
                "1.2.0",
                DshVersionChannel.STABLE,
                LocalDate.of(2026, 12, 1),
                "https://example.com/releases/1.2.0",
                DshVersionStatus.ACTIVE
        );

        when(dshVersionRepository
                .findByStatusOrderByReleaseDateDescVersionDesc(
                        DshVersionStatus.ACTIVE
                ))
                .thenReturn(List.of(active));

        var result =
                dshVersionService.findPublicActiveVersions();

        assertEquals(1, result.size());
        assertEquals("1.2.0", result.get(0).version());
        assertEquals(
                DshVersionStatus.ACTIVE,
                result.get(0).status()
        );

        verify(dshVersionRepository)
                .findByStatusOrderByReleaseDateDescVersionDesc(
                        DshVersionStatus.ACTIVE
                );

        verifyNoInteractions(auditLogService);
    }

    @Test
    void createShouldSaveActiveVersionAndAudit() {
        when(dshVersionRepository.existsByVersion("1.3.0"))
                .thenReturn(false);

        when(dshVersionRepository.saveAndFlush(any(DshVersion.class)))
                .thenAnswer(invocation -> {
                    DshVersion entity = invocation.getArgument(0);
                    ReflectionTestUtils.setField(entity, "id", 10L);
                    return entity;
                });

        var result = dshVersionService.create(
                admin,
                new DshVersionCreateRequest(
                        " 1.3.0 ",
                        DshVersionChannel.STABLE,
                        LocalDate.of(2026, 12, 10),
                        "https://example.com/releases/1.3.0"
                )
        );

        assertEquals(10L, result.id());
        assertEquals("1.3.0", result.version());
        assertEquals(
                DshVersionStatus.ACTIVE,
                result.status()
        );

        ArgumentCaptor<DshVersion> captor =
                ArgumentCaptor.forClass(DshVersion.class);

        verify(dshVersionRepository)
                .saveAndFlush(captor.capture());

        assertEquals(
                DshVersionStatus.ACTIVE,
                captor.getValue().getStatus()
        );

        verify(confirmationService)
                .generateForNewVersion(any(DshVersion.class));

        verify(auditLogService).record(
                admin,
                "DSH_VERSION.CREATE",
                "DSH_VERSION",
                10L,
                "新增 DSH 宿主版本：1.3.0，渠道：STABLE"
        );
    }

    @Test
    void updateShouldChangeMetadataButKeepVersionIdentity() {
        DshVersion entity = new DshVersion(
                "1.2.0",
                DshVersionChannel.STABLE,
                LocalDate.of(2026, 11, 1),
                "https://example.com/old",
                DshVersionStatus.ACTIVE
        );

        ReflectionTestUtils.setField(entity, "id", 20L);

        when(dshVersionRepository.findById(20L))
                .thenReturn(Optional.of(entity));

        when(dshVersionRepository.saveAndFlush(entity))
                .thenReturn(entity);

        var result = dshVersionService.update(
                admin,
                20L,
                new DshVersionUpdateRequest(
                        DshVersionChannel.PRERELEASE,
                        LocalDate.of(2026, 12, 20),
                        "https://example.com/new"
                )
        );

        assertEquals("1.2.0", result.version());
        assertEquals(
                DshVersionChannel.PRERELEASE,
                result.channel()
        );
        assertEquals(
                "https://example.com/new",
                result.sourceUrl()
        );

        verify(auditLogService).record(
                eq(admin),
                eq("DSH_VERSION.UPDATE"),
                eq("DSH_VERSION"),
                eq(20L),
                anyString()
        );
    }

    @Test
    void archiveShouldChangeStatusWithoutDeletingVersion() {
        DshVersion entity = new DshVersion(
                "1.2.0",
                DshVersionChannel.STABLE,
                LocalDate.of(2026, 11, 1),
                null,
                DshVersionStatus.ACTIVE
        );

        ReflectionTestUtils.setField(entity, "id", 30L);

        when(dshVersionRepository.findById(30L))
                .thenReturn(Optional.of(entity));

        when(dshVersionRepository.saveAndFlush(entity))
                .thenReturn(entity);

        var result = dshVersionService.changeStatus(
                admin,
                30L,
                new DshVersionStatusRequest(
                        DshVersionStatus.ARCHIVED
                )
        );

        assertEquals(
                DshVersionStatus.ARCHIVED,
                result.status()
        );

        verify(dshVersionRepository).saveAndFlush(entity);

        verify(auditLogService).record(
                eq(admin),
                eq("DSH_VERSION.STATUS_CHANGE"),
                eq("DSH_VERSION"),
                eq(30L),
                contains("ACTIVE 变更为 ARCHIVED")
        );
    }

    @Test
    void publisherMustNotManageHostVersions() {
        CurrentUser publisher = new CurrentUser(
                2L,
                "publisher",
                UserRole.PUBLISHER
        );

        assertThrows(
                AccessDeniedException.class,
                () -> dshVersionService.findAll(publisher)
        );

        assertThrows(
                AccessDeniedException.class,
                () -> dshVersionService.create(
                        publisher,
                        new DshVersionCreateRequest(
                                "2.0.0",
                                DshVersionChannel.STABLE,
                                LocalDate.now(),
                                null
                        )
                )
        );

        verifyNoInteractions(dshVersionRepository);
        verifyNoInteractions(auditLogService);
    }
}
