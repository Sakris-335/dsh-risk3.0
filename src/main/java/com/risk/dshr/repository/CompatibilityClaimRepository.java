package com.risk.dshr.repository;

import com.risk.dshr.entity.CompatibilityClaim;
import com.risk.dshr.entity.enums.ClaimReviewStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CompatibilityClaimRepository
        extends JpaRepository<CompatibilityClaim, Long> {

    boolean existsByPluginVersion_IdAndDshVersion_Id(
            Long pluginVersionId,
            Long dshVersionId
    );

    Optional<CompatibilityClaim> findByPluginVersion_IdAndDshVersion_Id(
            Long pluginVersionId,
            Long dshVersionId
    );

    List<CompatibilityClaim> findByPluginVersion_Id(Long pluginVersionId);

    List<CompatibilityClaim> findByDshVersion_Id(Long dshVersionId);

    List<CompatibilityClaim> findByReviewStatus(
            ClaimReviewStatus reviewStatus
    );

    /**
     * 统计指定审核状态的兼容性声明。
     */
    long countByReviewStatus(ClaimReviewStatus reviewStatus);
}
