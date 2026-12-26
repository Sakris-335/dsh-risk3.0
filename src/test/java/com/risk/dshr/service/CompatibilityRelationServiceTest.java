package com.risk.dshr.service;

import com.risk.dshr.entity.CompatibilityRelation;
import com.risk.dshr.entity.PluginVersion;
import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.*;
import com.risk.dshr.repository.CompatibilityRelationRepository;
import com.risk.dshr.repository.PluginVersionRepository;
import com.risk.dshr.repository.SysUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CompatibilityRelationServiceTest {

    @Mock
    private CompatibilityRelationRepository relationRepository;

    @Mock
    private PluginVersionRepository pluginVersionRepository;

    @Mock
    private SysUserRepository sysUserRepository;

    @InjectMocks
    private CompatibilityRelationService service;

    private SysUser publisher;
    private SysUser admin;
    private PluginVersion versionA;
    private PluginVersion versionB;

    @BeforeEach
    void setUp() {
        publisher = new SysUser(
                "publisher",
                "hash",
                "Publisher",
                UserRole.PUBLISHER,
                UserStatus.ACTIVE
        );

        admin = new SysUser(
                "admin",
                "hash",
                "Admin",
                UserRole.ADMIN,
                UserStatus.ACTIVE
        );

        versionA = new PluginVersion(
                "1.0.0", "1.0.0", null, null, null,
                PluginVersionStatus.ACTIVE
        );

        versionB = new PluginVersion(
                "2.0.0", "2.0.0", null, null, null,
                PluginVersionStatus.ACTIVE
        );
    }

    @Test
    void shouldRegisterManualConflictAsPending() {
        when(sysUserRepository.findById(1L))
                .thenReturn(Optional.of(publisher));
        when(pluginVersionRepository.findById(10L))
                .thenReturn(Optional.of(versionA));
        when(pluginVersionRepository.findById(20L))
                .thenReturn(Optional.of(versionB));
        when(relationRepository
                .existsByRelationTypeAndPluginVersionA_IdAndPluginVersionB_Id(
                        RelationType.CONFLICT, 10L, 20L
                )).thenReturn(false);
        when(relationRepository.save(any(CompatibilityRelation.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        CompatibilityRelation result = service.registerRelation(
                1L, 10L, 20L, RelationType.CONFLICT,
                "两个插件不能同时启用",
                "https://example.com/evidence"
        );

        assertEquals(RelationType.CONFLICT, result.getRelationType());
        assertEquals(RelationSource.MANUAL, result.getSource());
        assertEquals(RelationStatus.PENDING, result.getStatus());
        assertEquals("两个插件不能同时启用", result.getDescription());
        assertEquals("https://example.com/evidence", result.getEvidenceUrl());
        assertSame(publisher, result.getCreatedBy());
    }

    @Test
    void shouldNormalizeSymmetricConflictVersionIds() {
        when(sysUserRepository.findById(1L))
                .thenReturn(Optional.of(publisher));
        when(pluginVersionRepository.findById(10L))
                .thenReturn(Optional.of(versionA));
        when(pluginVersionRepository.findById(20L))
                .thenReturn(Optional.of(versionB));
        when(relationRepository
                .existsByRelationTypeAndPluginVersionA_IdAndPluginVersionB_Id(
                        RelationType.CONFLICT, 10L, 20L
                )).thenReturn(false);
        when(relationRepository.save(any(CompatibilityRelation.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        CompatibilityRelation result = service.registerRelation(
                1L, 20L, 10L, RelationType.CONFLICT,
                "conflict", null
        );

        assertSame(versionA, result.getPluginVersionA());
        assertSame(versionB, result.getPluginVersionB());

        verify(relationRepository)
                .existsByRelationTypeAndPluginVersionA_IdAndPluginVersionB_Id(
                        RelationType.CONFLICT, 10L, 20L
                );
    }

    @Test
    void shouldRejectDuplicateRelation() {
        when(sysUserRepository.findById(1L))
                .thenReturn(Optional.of(publisher));
        when(relationRepository
                .existsByRelationTypeAndPluginVersionA_IdAndPluginVersionB_Id(
                        RelationType.CONFLICT, 10L, 20L
                )).thenReturn(true);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.registerRelation(
                        1L, 10L, 20L, RelationType.CONFLICT,
                        "duplicate", null
                )
        );

        verify(pluginVersionRepository, never()).findById(anyLong());
        verify(relationRepository, never()).save(any());
    }

    @Test
    void shouldRejectSelfRelation() {
        assertThrows(
                IllegalArgumentException.class,
                () -> service.registerRelation(
                        1L, 10L, 10L, RelationType.CONFLICT,
                        "self", null
                )
        );

        verifyNoInteractions(
                sysUserRepository,
                pluginVersionRepository,
                relationRepository
        );
    }

    @Test
    void shouldRejectInactivePublisher() {
        SysUser inactivePublisher = new SysUser(
                "inactive",
                "hash",
                "Inactive",
                UserRole.PUBLISHER,
                UserStatus.DISABLED
        );

        when(sysUserRepository.findById(1L))
                .thenReturn(Optional.of(inactivePublisher));

        assertThrows(
                IllegalArgumentException.class,
                () -> service.registerRelation(
                        1L, 10L, 20L, RelationType.CONFLICT,
                        "reason", null
                )
        );

        verifyNoInteractions(pluginVersionRepository, relationRepository);
    }

    @Test
    void shouldRejectAdminRegisteringAsPublisher() {
        when(sysUserRepository.findById(1L))
                .thenReturn(Optional.of(admin));

        assertThrows(
                IllegalArgumentException.class,
                () -> service.registerRelation(
                        1L, 10L, 20L, RelationType.CONFLICT,
                        "reason", null
                )
        );
    }

    @Test
    void shouldRejectWhenPluginVersionDoesNotExist() {
        when(sysUserRepository.findById(1L))
                .thenReturn(Optional.of(publisher));
        when(pluginVersionRepository.findById(10L))
                .thenReturn(Optional.empty());

        assertThrows(
                IllegalArgumentException.class,
                () -> service.registerRelation(
                        1L, 10L, 20L, RelationType.CONFLICT,
                        "reason", null
                )
        );

        verify(relationRepository, never()).save(any());
    }

    @Test
    void shouldApprovePendingRelation() {
        CompatibilityRelation relation = new CompatibilityRelation(
                RelationType.CONFLICT,
                versionA,
                versionB,
                "reason",
                null,
                RelationSource.MANUAL,
                RelationStatus.PENDING,
                publisher
        );

        when(sysUserRepository.findById(2L))
                .thenReturn(Optional.of(admin));
        when(relationRepository.findById(30L))
                .thenReturn(Optional.of(relation));
        when(relationRepository.save(relation)).thenReturn(relation);

        CompatibilityRelation result = service.reviewRelation(
                2L, 30L, RelationStatus.VERIFIED
        );

        assertEquals(RelationStatus.VERIFIED, result.getStatus());
        assertSame(admin, result.getReviewedBy());
        assertNotNull(result.getReviewedAt());
    }

    @Test
    void shouldRejectPendingRelation() {
        CompatibilityRelation relation = new CompatibilityRelation(
                RelationType.CONFLICT,
                versionA,
                versionB,
                "reason",
                null,
                RelationSource.MANUAL,
                RelationStatus.PENDING,
                publisher
        );

        when(sysUserRepository.findById(2L))
                .thenReturn(Optional.of(admin));
        when(relationRepository.findById(30L))
                .thenReturn(Optional.of(relation));
        when(relationRepository.save(relation)).thenReturn(relation);

        CompatibilityRelation result = service.reviewRelation(
                2L, 30L, RelationStatus.REJECTED
        );

        assertEquals(RelationStatus.REJECTED, result.getStatus());
    }

    @Test
    void shouldRejectReviewByPublisher() {
        when(sysUserRepository.findById(1L))
                .thenReturn(Optional.of(publisher));

        assertThrows(
                IllegalArgumentException.class,
                () -> service.reviewRelation(
                        1L, 30L, RelationStatus.VERIFIED
                )
        );

        verify(relationRepository, never()).findById(any());
    }

    @Test
    void shouldNotAllowReviewingAlreadyVerifiedRelation() {
        CompatibilityRelation relation = new CompatibilityRelation(
                RelationType.CONFLICT,
                versionA,
                versionB,
                "reason",
                null,
                RelationSource.MANUAL,
                RelationStatus.VERIFIED,
                publisher
        );

        when(sysUserRepository.findById(2L))
                .thenReturn(Optional.of(admin));
        when(relationRepository.findById(30L))
                .thenReturn(Optional.of(relation));

        assertThrows(
                IllegalStateException.class,
                () -> service.reviewRelation(
                        2L, 30L, RelationStatus.REJECTED
                )
        );

        verify(relationRepository, never()).save(any());
    }

    @Test
    void shouldRevokeVerifiedRelation() {
        CompatibilityRelation relation = new CompatibilityRelation(
                RelationType.CONFLICT,
                versionA,
                versionB,
                "reason",
                null,
                RelationSource.MANUAL,
                RelationStatus.VERIFIED,
                publisher
        );

        when(sysUserRepository.findById(2L))
                .thenReturn(Optional.of(admin));
        when(relationRepository.findById(30L))
                .thenReturn(Optional.of(relation));
        when(relationRepository.save(relation)).thenReturn(relation);

        CompatibilityRelation result = service.revokeRelation(2L, 30L);

        assertEquals(RelationStatus.REVOKED, result.getStatus());
    }

    @Test
    void shouldNotRevokePendingRelation() {
        CompatibilityRelation relation = new CompatibilityRelation(
                RelationType.CONFLICT,
                versionA,
                versionB,
                "reason",
                null,
                RelationSource.MANUAL,
                RelationStatus.PENDING,
                publisher
        );

        when(sysUserRepository.findById(2L))
                .thenReturn(Optional.of(admin));
        when(relationRepository.findById(30L))
                .thenReturn(Optional.of(relation));

        assertThrows(
                IllegalStateException.class,
                () -> service.revokeRelation(2L, 30L)
        );

        verify(relationRepository, never()).save(any());
    }
}