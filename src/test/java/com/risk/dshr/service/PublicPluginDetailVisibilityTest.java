package com.risk.dshr.service;

import com.risk.dshr.entity.ConstraintConflict;
import com.risk.dshr.entity.Plugin;
import com.risk.dshr.entity.enums.*;
import com.risk.dshr.repository.*;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PublicPluginDetailVisibilityTest {

    @Mock
    private PluginRepository pluginRepository;

    @Mock
    private PluginVersionRepository pluginVersionRepository;

    @Mock
    private PluginDependencyRepository dependencyRepository;

    @Mock
    private CompatibilityClaimRepository claimRepository;

    @Mock
    private CompatibilityRelationRepository relationRepository;

    @Mock
    private ConstraintConflictRepository conflictRepository;

    @Mock
    private ConstraintConflictMemberRepository conflictMemberRepository;

    private PublicPluginCatalogService service;

    @BeforeEach
    void setUp() {
        service = new PublicPluginCatalogService(
                pluginRepository,
                pluginVersionRepository,
                dependencyRepository,
                claimRepository,
                relationRepository,
                conflictRepository,
                conflictMemberRepository
        );
    }

    @Test
    void shouldNotQueryRelatedDataForUnpublishedPlugin() {
        when(pluginRepository.findByIdAndStatus(
                99L,
                PluginStatus.PUBLISHED
        )).thenReturn(Optional.empty());

        assertThrows(
                EntityNotFoundException.class,
                () -> service.findDetail(99L)
        );

        verifyNoInteractions(
                pluginVersionRepository,
                dependencyRepository,
                claimRepository,
                relationRepository,
                conflictRepository,
                conflictMemberRepository
        );
    }

    @Test
    void shouldQueryOnlyPublicApprovedRelatedData() {
        Plugin plugin = mock(Plugin.class);

        when(pluginRepository.findByIdAndStatus(
                10L,
                PluginStatus.PUBLISHED
        )).thenReturn(Optional.of(plugin));

        when(pluginVersionRepository.findByPluginIdAndStatus(
                10L,
                PluginVersionStatus.ACTIVE
        )).thenReturn(List.of());

        when(claimRepository.findPublicVerifiedClaimsByPluginId(
                10L,
                ClaimReviewStatus.VERIFIED,
                PluginVersionStatus.ACTIVE,
                PluginStatus.PUBLISHED,
                DshVersionStatus.ACTIVE
        )).thenReturn(List.of());

        when(relationRepository.findPublicManualRelationsForPlugin(
                10L,
                RelationSource.MANUAL,
                RelationStatus.VERIFIED,
                PluginVersionStatus.ACTIVE,
                PluginStatus.PUBLISHED
        )).thenReturn(List.of());

        when(conflictRepository.findPublicVerifiedCandidatesForPlugin(
                eq(10L),
                eq(ConstraintConflictStatus.VERIFIED),
                eq(List.of(
                        AnalysisRunStatus.COMPLETED,
                        AnalysisRunStatus.PARTIAL
                )),
                eq(PluginVersionStatus.ACTIVE),
                eq(PluginStatus.PUBLISHED)
        )).thenReturn(List.of());

        var detail = service.findDetail(10L);

        assertNotNull(detail);
        assertTrue(detail.versions().isEmpty());
        assertTrue(detail.compatibilityClaims().isEmpty());
        assertTrue(detail.relations().isEmpty());
        assertTrue(detail.conflictCandidates().isEmpty());

        verify(claimRepository).findPublicVerifiedClaimsByPluginId(
                10L,
                ClaimReviewStatus.VERIFIED,
                PluginVersionStatus.ACTIVE,
                PluginStatus.PUBLISHED,
                DshVersionStatus.ACTIVE
        );

        verify(relationRepository).findPublicManualRelationsForPlugin(
                10L,
                RelationSource.MANUAL,
                RelationStatus.VERIFIED,
                PluginVersionStatus.ACTIVE,
                PluginStatus.PUBLISHED
        );

        verify(conflictRepository).findPublicVerifiedCandidatesForPlugin(
                10L,
                ConstraintConflictStatus.VERIFIED,
                List.of(
                        AnalysisRunStatus.COMPLETED,
                        AnalysisRunStatus.PARTIAL
                ),
                PluginVersionStatus.ACTIVE,
                PluginStatus.PUBLISHED
        );
    }

    @Test
    void shouldHideConflictWhenSomeMembersAreNotPublic() {
        Plugin plugin = mock(Plugin.class);
        ConstraintConflict conflict = mock(ConstraintConflict.class);

        when(pluginRepository.findByIdAndStatus(
                10L,
                PluginStatus.PUBLISHED
        )).thenReturn(Optional.of(plugin));

        when(pluginVersionRepository.findByPluginIdAndStatus(
                10L,
                PluginVersionStatus.ACTIVE
        )).thenReturn(List.of());

        when(claimRepository.findPublicVerifiedClaimsByPluginId(
                anyLong(),
                any(),
                any(),
                any(),
                any()
        )).thenReturn(List.of());

        when(relationRepository.findPublicManualRelationsForPlugin(
                anyLong(),
                any(),
                any(),
                any(),
                any()
        )).thenReturn(List.of());

        when(conflictRepository.findPublicVerifiedCandidatesForPlugin(
                anyLong(),
                any(),
                anyCollection(),
                any(),
                any()
        )).thenReturn(List.of(conflict));

        when(conflict.getId()).thenReturn(501L);
        when(conflict.getMemberCount()).thenReturn(2);

        // 过滤后只剩一个公开成员，不能公开不完整候选。
        when(conflictMemberRepository.findPublicMembersByConflictId(
                501L,
                PluginVersionStatus.ACTIVE,
                PluginStatus.PUBLISHED
        )).thenReturn(List.of());

        var detail = service.findDetail(10L);

        assertTrue(detail.conflictCandidates().isEmpty());

        verify(conflictMemberRepository).findPublicMembersByConflictId(
                501L,
                PluginVersionStatus.ACTIVE,
                PluginStatus.PUBLISHED
        );
    }
}