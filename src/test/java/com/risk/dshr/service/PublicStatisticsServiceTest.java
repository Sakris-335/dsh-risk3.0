package com.risk.dshr.service;

import com.risk.dshr.entity.enums.*;
import com.risk.dshr.repository.*;
import com.risk.dshr.service.dto.PublicConstraintStatisticsResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PublicStatisticsServiceTest {

    @Mock
    private PluginRepository pluginRepository;

    @Mock
    private PluginVersionRepository pluginVersionRepository;

    @Mock
    private CompatibilityClaimRepository claimRepository;

    @Mock
    private CompatibilityRelationRepository relationRepository;

    @Mock
    private PluginDependencyRepository dependencyRepository;

    @Mock
    private ConstraintConflictRepository conflictRepository;

    @Mock
    private AnalysisRunRepository analysisRunRepository;

    @Mock
    private CheckRecordRepository checkRecordRepository;

    private PublicStatisticsService service;

    @BeforeEach
    void setUp() {

        service = new PublicStatisticsService(
                pluginRepository,
                pluginVersionRepository,
                claimRepository,
                relationRepository,
                dependencyRepository,
                conflictRepository,
                analysisRunRepository,
                checkRecordRepository
        );
    }

    @Test
    void shouldCalculatePublicCoverageAndParseDistribution() {

        when(pluginRepository.countByStatus(PluginStatus.PUBLISHED))
                .thenReturn(3L);

        when(pluginVersionRepository.countEligibleVersions(
                PluginVersionStatus.ACTIVE,
                PluginStatus.PUBLISHED
        )).thenReturn(4L);

        when(claimRepository.countPublicVerifiedClaims(
                ClaimReviewStatus.VERIFIED,
                PluginVersionStatus.ACTIVE,
                PluginStatus.PUBLISHED
        )).thenReturn(2L);

        when(relationRepository.countPublicEffectiveRelations(
                RelationSource.MANUAL,
                RelationStatus.VERIFIED
        )).thenReturn(1L);

        when(claimRepository.countDistinctPublicVersionsWithVerifiedClaims(
                ClaimReviewStatus.VERIFIED,
                PluginVersionStatus.ACTIVE,
                PluginStatus.PUBLISHED,
                DshVersionStatus.ACTIVE
        )).thenReturn(1L);

        when(dependencyRepository.countDistinctPublicVersionsByParseStatus(
                PluginVersionStatus.ACTIVE,
                PluginStatus.PUBLISHED,
                DependencyParseStatus.PARSED
        )).thenReturn(2L);

        when(dependencyRepository.countPublicParseStatusDistribution(
                PluginVersionStatus.ACTIVE,
                PluginStatus.PUBLISHED
        )).thenReturn(
                List.of(
                        new Object[]{
                                DependencyParseStatus.PARSED,
                                3L
                        },
                        new Object[]{
                                DependencyParseStatus.UNSUPPORTED,
                                1L
                        }
                )
        );

        when(dependencyRepository.findPublicDependencyModuleDistribution(
                eq(PluginVersionStatus.ACTIVE),
                eq(PluginStatus.PUBLISHED),
                any()
        )).thenReturn(
                Collections.singletonList(
                        new Object[]{"react", 2L}
                )
        );

        when(analysisRunRepository
                .findFirstByImportBatchIsNullAndStatusInOrderByCreatedAtDescIdDesc(
                        anyCollection()
                )).thenReturn(Optional.empty());

        when(checkRecordRepository.countByVerdict())
                .thenReturn(
                        Collections.singletonList(
                                new Object[]{
                                        CheckVerdict.SAT,
                                        5L
                                }
                        )
                );

        when(pluginRepository.findPublicDuplicateNameGroups(
                eq(PluginStatus.PUBLISHED),
                any()
        )).thenReturn(
                Collections.singletonList(
                        new Object[]{"plugin-a", 2L}
                )
        );

        PublicConstraintStatisticsResponse result =
                service.getConstraints();

        assertEquals(3L, result.publishedPlugins());
        assertEquals(4L, result.activePluginVersions());

        assertEquals(
                1L,
                result.versionsWithHostCompatibilityClaims()
        );

        assertEquals(
                0.25,
                result.hostCompatibilityCoverageRate()
        );

        assertEquals(
                2L,
                result.versionsWithParsedDependencies()
        );

        assertEquals(
                0.5,
                result.dependencyCoverageRate()
        );

        assertEquals(
                4L,
                result.totalDependencyDeclarations()
        );

        assertEquals(
                3L,
                result.parseStatusDistribution()
                        .stream()
                        .filter(item -> item.key().equals("PARSED"))
                        .findFirst()
                        .orElseThrow()
                        .count()
        );

        assertEquals(
                1L,
                result.parseStatusDistribution()
                        .stream()
                        .filter(item -> item.key().equals("UNSUPPORTED"))
                        .findFirst()
                        .orElseThrow()
                        .count()
        );

        assertEquals(
                "react",
                result.dependencyModuleDistribution()
                        .get(0)
                        .dependencyName()
        );

        assertEquals(
                2L,
                result.dependencyModuleDistribution()
                        .get(0)
                        .pluginVersionCount()
        );

        assertEquals(
                5L,
                result.checkVerdictDistribution()
                        .stream()
                        .filter(item -> item.key().equals("SAT"))
                        .findFirst()
                        .orElseThrow()
                        .count()
        );

        assertFalse(result.algorithmPerformance().available());

        assertEquals(0L, result.verifiedConflictCandidates());

        assertEquals(
                "plugin-a",
                result.duplicatePluginNameGroups()
                        .get(0)
                        .pluginName()
        );
    }

    @Test
    void shouldReturnZeroStatisticsWhenNoPublicDataExists() {

        when(analysisRunRepository
                .findFirstByImportBatchIsNullAndStatusInOrderByCreatedAtDescIdDesc(
                        anyCollection()
                )).thenReturn(Optional.empty());

        PublicConstraintStatisticsResponse result =
                service.getConstraints();

        assertEquals(0L, result.publishedPlugins());
        assertEquals(0L, result.activePluginVersions());

        assertEquals(0.0, result.hostCompatibilityCoverageRate());
        assertEquals(0.0, result.dependencyCoverageRate());

        assertEquals(0L, result.totalDependencyDeclarations());

        assertEquals(0L, result.verifiedConflictCandidates());

        assertFalse(result.algorithmPerformance().available());

        assertEquals(
                4,
                result.parseStatusDistribution().size()
        );

        assertEquals(
                CheckVerdict.values().length,
                result.checkVerdictDistribution().size()
        );
    }
}
