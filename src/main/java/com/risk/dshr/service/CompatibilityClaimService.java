package com.risk.dshr.service;

import com.risk.dshr.entity.CompatibilityClaim;
import com.risk.dshr.entity.DshVersion;
import com.risk.dshr.entity.PluginVersion;
import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.ClaimReviewStatus;
import com.risk.dshr.entity.enums.DshVersionStatus;
import com.risk.dshr.entity.enums.UserRole;
import com.risk.dshr.entity.enums.UserStatus;
import com.risk.dshr.repository.CompatibilityClaimRepository;
import com.risk.dshr.repository.DshVersionRepository;
import com.risk.dshr.repository.PluginVersionRepository;
import com.risk.dshr.repository.SysUserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class CompatibilityClaimService {

    private final CompatibilityClaimRepository claimRepository;
    private final PluginVersionRepository pluginVersionRepository;
    private final DshVersionRepository dshVersionRepository;
    private final SysUserRepository userRepository;

    public CompatibilityClaimService(
            CompatibilityClaimRepository claimRepository,
            PluginVersionRepository pluginVersionRepository,
            DshVersionRepository dshVersionRepository,
            SysUserRepository userRepository
    ) {
        this.claimRepository = claimRepository;
        this.pluginVersionRepository = pluginVersionRepository;
        this.dshVersionRepository = dshVersionRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public CompatibilityClaim registerClaim(
            Long publisherId,
            Long pluginVersionId,
            Long dshVersionId,
            CompatibilityClaim claim
    ) {
        if (publisherId == null || pluginVersionId == null || dshVersionId == null) {
            throw new IllegalArgumentException("用户、插件版本和 DSH 版本 ID 不能为空");
        }
        if (claim == null) {
            throw new IllegalArgumentException("兼容性声明不能为空");
        }
        if (claim.getSupportStatus() == null || claim.getSourceType() == null) {
            throw new IllegalArgumentException("兼容结论和声明来源不能为空");
        }

        SysUser publisher = userRepository.findById(publisherId)
                .orElseThrow(() -> new IllegalArgumentException("发布者不存在"));

        if (publisher.getStatus() != UserStatus.ACTIVE
                || publisher.getRole() != UserRole.PUBLISHER) {
            throw new IllegalArgumentException("当前用户无权提交兼容性声明");
        }

        PluginVersion pluginVersion = pluginVersionRepository.findById(pluginVersionId)
                .orElseThrow(() -> new IllegalArgumentException("插件版本不存在"));

        DshVersion dshVersion = dshVersionRepository.findById(dshVersionId)
                .orElseThrow(() -> new IllegalArgumentException("DSH 版本不存在"));

        if (dshVersion.getStatus() != DshVersionStatus.ACTIVE) {
            throw new IllegalArgumentException(
                    "不能为已归档的 DSH 宿主版本提交新的兼容性声明"
            );
        }

        if (claimRepository.existsByPluginVersion_IdAndDshVersion_Id(
                pluginVersionId, dshVersionId)) {
            throw new IllegalArgumentException("该插件版本与 DSH 版本的兼容性声明已存在");
        }

        claim.setPluginVersion(pluginVersion);
        claim.setDshVersion(dshVersion);
        claim.setCreatedBy(publisher);
        claim.setReviewedBy(null);
        claim.setReviewedAt(null);
        claim.setReviewStatus(ClaimReviewStatus.PENDING);

        return claimRepository.save(claim);
    }

    @Transactional
    public CompatibilityClaim reviewClaim(
            Long reviewerId,
            Long claimId,
            ClaimReviewStatus reviewStatus
    ) {
        if (reviewerId == null || claimId == null) {
            throw new IllegalArgumentException("审核人 ID 和声明 ID 不能为空");
        }
        if (reviewStatus == null
                || reviewStatus == ClaimReviewStatus.PENDING) {
            throw new IllegalArgumentException("审核结果必须为 VERIFIED 或 REJECTED");
        }

        SysUser reviewer = userRepository.findById(reviewerId)
                .orElseThrow(() -> new IllegalArgumentException("审核人不存在"));

        if (reviewer.getStatus() != UserStatus.ACTIVE
                || reviewer.getRole() != UserRole.ADMIN) {
            throw new IllegalArgumentException("当前用户无权审核兼容性声明");
        }

        CompatibilityClaim claim = claimRepository.findById(claimId)
                .orElseThrow(() -> new IllegalArgumentException("兼容性声明不存在"));

        if (claim.getReviewStatus() != ClaimReviewStatus.PENDING) {
            throw new IllegalArgumentException("只有待审核的声明才能执行审核");
        }

        claim.setReviewStatus(reviewStatus);
        claim.setReviewedBy(reviewer);
        claim.setReviewedAt(LocalDateTime.now());

        return claimRepository.save(claim);
    }

    public List<CompatibilityClaim> findClaimsByPluginVersion(Long pluginVersionId) {
        if (pluginVersionId == null) {
            throw new IllegalArgumentException("插件版本 ID 不能为空");
        }
        return claimRepository.findByPluginVersion_Id(pluginVersionId);
    }

    public List<CompatibilityClaim> findClaimsByDshVersion(Long dshVersionId) {
        if (dshVersionId == null) {
            throw new IllegalArgumentException("DSH 版本 ID 不能为空");
        }
        return claimRepository.findByDshVersion_Id(dshVersionId);
    }

    public List<CompatibilityClaim> findPendingClaims() {
        return claimRepository.findByReviewStatus(ClaimReviewStatus.PENDING);
    }
}