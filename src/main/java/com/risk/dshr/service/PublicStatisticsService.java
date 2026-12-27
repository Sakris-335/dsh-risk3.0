package com.risk.dshr.service;

import com.risk.dshr.entity.enums.ClaimReviewStatus;
import com.risk.dshr.entity.enums.PluginStatus;
import com.risk.dshr.entity.enums.PluginVersionStatus;
import com.risk.dshr.entity.enums.RelationSource;
import com.risk.dshr.entity.enums.RelationStatus;
import com.risk.dshr.repository.CompatibilityClaimRepository;
import com.risk.dshr.repository.CompatibilityRelationRepository;
import com.risk.dshr.repository.PluginRepository;
import com.risk.dshr.repository.PluginVersionRepository;
import com.risk.dshr.service.dto.PublicStatisticsResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PublicStatisticsService {

    private final PluginRepository pluginRepository;
    private final PluginVersionRepository pluginVersionRepository;
    private final CompatibilityClaimRepository claimRepository;
    private final CompatibilityRelationRepository relationRepository;

    public PublicStatisticsService(
            PluginRepository pluginRepository,
            PluginVersionRepository pluginVersionRepository,
            CompatibilityClaimRepository claimRepository,
            CompatibilityRelationRepository relationRepository
    ) {
        this.pluginRepository = pluginRepository;
        this.pluginVersionRepository = pluginVersionRepository;
        this.claimRepository = claimRepository;
        this.relationRepository = relationRepository;
    }

    @Transactional(readOnly = true)
    public PublicStatisticsResponse getOverview() {
        long publishedPlugins = pluginRepository.countByStatus(
                PluginStatus.PUBLISHED
        );

        long activePluginVersions =
                pluginVersionRepository.countEligibleVersions(
                        PluginVersionStatus.ACTIVE,
                        PluginStatus.PUBLISHED
                );

        long verifiedClaims =
                claimRepository.countPublicVerifiedClaims(
                        ClaimReviewStatus.VERIFIED,
                        PluginVersionStatus.ACTIVE,
                        PluginStatus.PUBLISHED
                );

        long effectiveRelations =
                relationRepository.countPublicEffectiveRelations(
                        RelationSource.MANUAL,
                        RelationStatus.VERIFIED
                );

        return new PublicStatisticsResponse(
                publishedPlugins,
                activePluginVersions,
                verifiedClaims,
                effectiveRelations
        );
    }
}