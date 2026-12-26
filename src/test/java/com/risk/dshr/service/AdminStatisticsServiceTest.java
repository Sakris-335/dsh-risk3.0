package com.risk.dshr.service;

import com.risk.dshr.entity.enums.*;
import com.risk.dshr.repository.*;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.dto.AdminStatisticsResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminStatisticsServiceTest {

    @Mock
    private PluginRepository pluginRepository;

    @Mock
    private PluginVersionRepository pluginVersionRepository;

    @Mock
    private ReviewTaskRepository reviewTaskRepository;

    @Mock
    private CompatibilityClaimRepository claimRepository;

    @Mock
    private CompatibilityRelationRepository relationRepository;

    @Mock
    private CheckRecordRepository checkRecordRepository;

    private AdminStatisticsService service;

    private final CurrentUser admin =
            new CurrentUser(1L, "statistics-admin", UserRole.ADMIN);

    private final CurrentUser publisher =
            new CurrentUser(2L, "statistics-publisher", UserRole.PUBLISHER);

    @BeforeEach
    void setUp() {
        service = new AdminStatisticsService(
                pluginRepository,
                pluginVersionRepository,
                reviewTaskRepository,
                claimRepository,
                relationRepository,
                checkRecordRepository
        );
    }

    @Test
    void shouldReturnAllStatisticsForAdmin() {
        when(pluginRepository.count()).thenReturn(100L);

        when(pluginRepository.countByStatus(PluginStatus.PUBLISHED))
                .thenReturn(60L);

        when(pluginVersionRepository.countEligibleVersions(
                PluginVersionStatus.ACTIVE,
                PluginStatus.PUBLISHED
        )).thenReturn(80L);

        when(reviewTaskRepository.countByStatus(ReviewTaskStatus.PENDING))
                .thenReturn(5L);

        when(claimRepository.countByReviewStatus(ClaimReviewStatus.VERIFIED))
                .thenReturn(30L);

        when(relationRepository.countBySourceAndStatus(
                RelationSource.MANUAL,
                RelationStatus.VERIFIED
        )).thenReturn(12L);

        when(checkRecordRepository.count()).thenReturn(500L);

        AdminStatisticsResponse result = service.getOverview(admin);

        assertEquals(100L, result.totalPlugins());
        assertEquals(60L, result.publishedPlugins());
        assertEquals(80L, result.activePluginVersions());
        assertEquals(5L, result.pendingReviewTasks());
        assertEquals(30L, result.verifiedCompatibilityClaims());
        assertEquals(12L, result.effectiveManualRelations());
        assertEquals(500L, result.totalCheckRecords());

        verify(pluginRepository).count();
        verify(pluginRepository).countByStatus(PluginStatus.PUBLISHED);

        verify(pluginVersionRepository).countEligibleVersions(
                PluginVersionStatus.ACTIVE,
                PluginStatus.PUBLISHED
        );

        verify(reviewTaskRepository).countByStatus(
                ReviewTaskStatus.PENDING
        );

        verify(claimRepository).countByReviewStatus(
                ClaimReviewStatus.VERIFIED
        );

        verify(relationRepository).countBySourceAndStatus(
                RelationSource.MANUAL,
                RelationStatus.VERIFIED
        );

        verify(checkRecordRepository).count();
    }

    @Test
    void publisherShouldNotAccessStatistics() {
        assertThrows(
                AccessDeniedException.class,
                () -> service.getOverview(publisher)
        );

        verifyNoInteractions(
                pluginRepository,
                pluginVersionRepository,
                reviewTaskRepository,
                claimRepository,
                relationRepository,
                checkRecordRepository
        );
    }

    @Test
    void shouldRejectNullCurrentUser() {
        assertThrows(
                AccessDeniedException.class,
                () -> service.getOverview(null)
        );

        verifyNoInteractions(
                pluginRepository,
                pluginVersionRepository,
                reviewTaskRepository,
                claimRepository,
                relationRepository,
                checkRecordRepository
        );
    }
}
