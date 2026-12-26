package com.risk.dshr.service;

import com.risk.dshr.entity.enums.ClaimReviewStatus;
import com.risk.dshr.entity.enums.PluginStatus;
import com.risk.dshr.entity.enums.PluginVersionStatus;
import com.risk.dshr.entity.enums.RelationSource;
import com.risk.dshr.entity.enums.RelationStatus;
import com.risk.dshr.entity.enums.ReviewTaskStatus;
import com.risk.dshr.entity.enums.UserRole;
import com.risk.dshr.repository.CheckRecordRepository;
import com.risk.dshr.repository.CompatibilityClaimRepository;
import com.risk.dshr.repository.CompatibilityRelationRepository;
import com.risk.dshr.repository.PluginRepository;
import com.risk.dshr.repository.PluginVersionRepository;
import com.risk.dshr.repository.ReviewTaskRepository;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.dto.AdminStatisticsResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminStatisticsService {

    private final PluginRepository pluginRepository;

    private final PluginVersionRepository pluginVersionRepository;

    private final ReviewTaskRepository reviewTaskRepository;

    private final CompatibilityClaimRepository claimRepository;

    private final CompatibilityRelationRepository relationRepository;

    private final CheckRecordRepository checkRecordRepository;

    public AdminStatisticsService(
            PluginRepository pluginRepository,
            PluginVersionRepository pluginVersionRepository,
            ReviewTaskRepository reviewTaskRepository,
            CompatibilityClaimRepository claimRepository,
            CompatibilityRelationRepository relationRepository,
            CheckRecordRepository checkRecordRepository
    ) {
        this.pluginRepository = pluginRepository;
        this.pluginVersionRepository = pluginVersionRepository;
        this.reviewTaskRepository = reviewTaskRepository;
        this.claimRepository = claimRepository;
        this.relationRepository = relationRepository;
        this.checkRecordRepository = checkRecordRepository;
    }

    /**
     * 获取管理员首页统计数据。
     *
     * 该接口只执行数据库聚合查询，不修改任何业务数据。
     */
    @Transactional(readOnly = true)
    public AdminStatisticsResponse getOverview(
            CurrentUser currentUser
    ) {
        requireAdmin(currentUser);

        long totalPlugins = pluginRepository.count();

        long publishedPlugins = pluginRepository.countByStatus(
                PluginStatus.PUBLISHED
        );

        long activePluginVersions =
                pluginVersionRepository.countEligibleVersions(
                        PluginVersionStatus.ACTIVE,
                        PluginStatus.PUBLISHED
                );

        long pendingReviewTasks = reviewTaskRepository.countByStatus(
                ReviewTaskStatus.PENDING
        );

        long verifiedCompatibilityClaims =
                claimRepository.countByReviewStatus(
                        ClaimReviewStatus.VERIFIED
                );

        long effectiveManualRelations =
                relationRepository.countBySourceAndStatus(
                        RelationSource.MANUAL,
                        RelationStatus.VERIFIED
                );

        long totalCheckRecords = checkRecordRepository.count();

        return new AdminStatisticsResponse(
                totalPlugins,
                publishedPlugins,
                activePluginVersions,
                pendingReviewTasks,
                verifiedCompatibilityClaims,
                effectiveManualRelations,
                totalCheckRecords
        );
    }

    private void requireAdmin(CurrentUser currentUser) {
        if (currentUser == null
                || currentUser.role() != UserRole.ADMIN) {
            throw new AccessDeniedException("需要管理员权限");
        }
    }
}
