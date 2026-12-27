package com.risk.dshr.service;

import com.risk.dshr.entity.ConstraintConflict;
import com.risk.dshr.entity.ConstraintConflictMember;
import com.risk.dshr.entity.Plugin;
import com.risk.dshr.entity.PluginDependency;
import com.risk.dshr.entity.PluginVersion;
import com.risk.dshr.entity.enums.AnalysisRunStatus;
import com.risk.dshr.entity.enums.ClaimReviewStatus;
import com.risk.dshr.entity.enums.ConstraintConflictStatus;
import com.risk.dshr.entity.enums.DshVersionStatus;
import com.risk.dshr.entity.enums.PluginStatus;
import com.risk.dshr.entity.enums.PluginVersionStatus;
import com.risk.dshr.entity.enums.RelationSource;
import com.risk.dshr.entity.enums.RelationStatus;
import com.risk.dshr.repository.CompatibilityClaimRepository;
import com.risk.dshr.repository.CompatibilityRelationRepository;
import com.risk.dshr.repository.ConstraintConflictMemberRepository;
import com.risk.dshr.repository.ConstraintConflictRepository;
import com.risk.dshr.repository.PluginDependencyRepository;
import com.risk.dshr.repository.PluginRepository;
import com.risk.dshr.repository.PluginVersionRepository;
import com.risk.dshr.service.dto.PageResponse;
import com.risk.dshr.service.dto.PublicCompatibilityClaimResponse;
import com.risk.dshr.service.dto.PublicCompatibilityRelationResponse;
import com.risk.dshr.service.dto.PublicConflictCandidateResponse;
import com.risk.dshr.service.dto.PublicConflictMemberResponse;
import com.risk.dshr.service.dto.PublicPluginDependencyResponse;
import com.risk.dshr.service.dto.PublicPluginDetailResponse;
import com.risk.dshr.service.dto.PublicPluginSummaryResponse;
import com.risk.dshr.service.dto.PublicPluginVersionResponse;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class PublicPluginCatalogService {

    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 50;

    private final PluginRepository pluginRepository;
    private final PluginVersionRepository pluginVersionRepository;
    private final PluginDependencyRepository dependencyRepository;
    private final CompatibilityClaimRepository claimRepository;
    private final CompatibilityRelationRepository relationRepository;
    private final ConstraintConflictRepository conflictRepository;
    private final ConstraintConflictMemberRepository conflictMemberRepository;

    /**
     * Spring 使用完整构造器注入公开详情所需的 Repository。
     */
    @Autowired
    public PublicPluginCatalogService(
            PluginRepository pluginRepository,
            PluginVersionRepository pluginVersionRepository,
            PluginDependencyRepository dependencyRepository,
            CompatibilityClaimRepository claimRepository,
            CompatibilityRelationRepository relationRepository,
            ConstraintConflictRepository conflictRepository,
            ConstraintConflictMemberRepository conflictMemberRepository
    ) {
        this.pluginRepository = pluginRepository;
        this.pluginVersionRepository = pluginVersionRepository;
        this.dependencyRepository = dependencyRepository;
        this.claimRepository = claimRepository;
        this.relationRepository = relationRepository;
        this.conflictRepository = conflictRepository;
        this.conflictMemberRepository = conflictMemberRepository;
    }

    /**
     * 保留原三参数构造器，兼容已有单元测试或旧调用方。
     */
    public PublicPluginCatalogService(
            PluginRepository pluginRepository,
            PluginVersionRepository pluginVersionRepository,
            PluginDependencyRepository dependencyRepository
    ) {
        this(
                pluginRepository,
                pluginVersionRepository,
                dependencyRepository,
                null,
                null,
                null,
                null
        );
    }

    /**
     * 原有公开检索接口。
     */
    public PageResponse<PublicPluginSummaryResponse> search(
            String keyword,
            int page,
            int size
    ) {
        return search(
                keyword,
                null,
                null,
                null,
                null,
                page,
                size
        );
    }

    /**
     * 公开插件多条件分页检索。
     */
    public PageResponse<PublicPluginSummaryResponse> search(
            String keyword,
            String name,
            String authorPrefix,
            String packageName,
            String repoUrl,
            int page,
            int size
    ) {
        if (page < 0) {
            throw new IllegalArgumentException("页码不能小于0");
        }

        int pageSize = size <= 0 ? DEFAULT_PAGE_SIZE : size;

        if (pageSize > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("每页最多查询50条记录");
        }

        Pageable pageable = PageRequest.of(
                page,
                pageSize,
                Sort.by(
                        Sort.Direction.DESC,
                        "updatedAt"
                )
        );

        Page<Plugin> result = pluginRepository.searchPublished(
                PluginStatus.PUBLISHED,
                normalize(keyword),
                normalize(name),
                normalize(authorPrefix),
                normalize(packageName),
                normalize(repoUrl),
                pageable
        );

        return PageResponse.from(
                result,
                PublicPluginSummaryResponse::from
        );
    }

    /**
     * 公开插件详情。
     *
     * 入口插件必须为 PUBLISHED。
     * 版本及依赖仍只返回 ACTIVE 数据。
     * 关联声明、关系和自动候选分别执行公开范围过滤。
     */
    public PublicPluginDetailResponse findDetail(Long pluginId) {
        validateId(pluginId);

        Plugin plugin = findPublishedPlugin(pluginId);

        List<PluginVersion> versions =
                pluginVersionRepository.findByPluginIdAndStatus(
                        pluginId,
                        PluginVersionStatus.ACTIVE
                );

        List<Long> versionIds = versions.stream()
                .map(PluginVersion::getId)
                .toList();

        List<PluginDependency> dependencies =
                versionIds.isEmpty()
                        ? Collections.emptyList()
                        : dependencyRepository.findByPluginVersion_IdIn(
                                versionIds
                        );

        Map<Long, List<PublicPluginDependencyResponse>> dependencyMap =
                dependencies.stream()
                        .map(PublicPluginDependencyResponse::from)
                        .collect(Collectors.groupingBy(
                                PublicPluginDependencyResponse::pluginVersionId
                        ));

        List<PublicPluginVersionResponse> versionResponses =
                versions.stream()
                        .map(version ->
                                PublicPluginVersionResponse.from(
                                        version,
                                        dependencyMap.getOrDefault(
                                                version.getId(),
                                                Collections.emptyList()
                                        )
                                )
                        )
                        .toList();

        List<PublicCompatibilityClaimResponse> claims =
                claimRepository.findPublicVerifiedClaimsByPluginId(
                                pluginId,
                                ClaimReviewStatus.VERIFIED,
                                PluginVersionStatus.ACTIVE,
                                PluginStatus.PUBLISHED,
                                DshVersionStatus.ACTIVE
                        )
                        .stream()
                        .map(PublicCompatibilityClaimResponse::from)
                        .toList();

        List<PublicCompatibilityRelationResponse> relations =
                relationRepository.findPublicManualRelationsForPlugin(
                                pluginId,
                                RelationSource.MANUAL,
                                RelationStatus.VERIFIED,
                                PluginVersionStatus.ACTIVE,
                                PluginStatus.PUBLISHED
                        )
                        .stream()
                        .map(PublicCompatibilityRelationResponse::from)
                        .toList();

        List<PublicConflictCandidateResponse> conflicts =
                findPublicConflictCandidates(pluginId);

        return PublicPluginDetailResponse.from(
                plugin,
                versionResponses,
                claims,
                relations,
                conflicts
        );
    }

    /**
     * 只公开完整且所有成员均可公开的自动冲突候选。
     *
     * memberCount 与公开成员数量不一致时，整个候选不公开。
     * 不返回内部 evidenceSnapshot、分析任务 ID 或审核人信息。
     */
    private List<PublicConflictCandidateResponse>
    findPublicConflictCandidates(Long pluginId) {

        List<ConstraintConflict> candidates =
                conflictRepository.findPublicVerifiedCandidatesForPlugin(
                        pluginId,
                        ConstraintConflictStatus.VERIFIED,
                        List.of(
                                AnalysisRunStatus.COMPLETED,
                                AnalysisRunStatus.PARTIAL
                        ),
                        PluginVersionStatus.ACTIVE,
                        PluginStatus.PUBLISHED
                );

        return candidates.stream()
                .map(candidate -> {
                    List<ConstraintConflictMember> members =
                            conflictMemberRepository.findPublicMembersByConflictId(
                                    candidate.getId(),
                                    PluginVersionStatus.ACTIVE,
                                    PluginStatus.PUBLISHED
                            );

                    if (members.size() != candidate.getMemberCount()) {
                        return null;
                    }

                    List<PublicConflictMemberResponse> memberResponses =
                            members.stream()
                                    .map(PublicConflictMemberResponse::from)
                                    .toList();

                    return PublicConflictCandidateResponse.from(
                            candidate,
                            memberResponses
                    );
                })
                .filter(Objects::nonNull)
                .toList();
    }

    /**
     * 单独查询插件所有 ACTIVE 版本的依赖声明。
     */
    public List<PublicPluginDependencyResponse> findDependencies(
            Long pluginId
    ) {
        validateId(pluginId);

        findPublishedPlugin(pluginId);

        List<PluginVersion> versions =
                pluginVersionRepository.findByPluginIdAndStatus(
                        pluginId,
                        PluginVersionStatus.ACTIVE
                );

        if (versions.isEmpty()) {
            return Collections.emptyList();
        }

        List<Long> versionIds = versions.stream()
                .map(PluginVersion::getId)
                .toList();

        return dependencyRepository.findByPluginVersion_IdIn(versionIds)
                .stream()
                .map(PublicPluginDependencyResponse::from)
                .toList();
    }

    private String normalize(String value) {
        if (value == null) {
            return null;
        }

        String normalized = value.trim();
        return normalized.isEmpty() ? null : normalized;
    }

    private Plugin findPublishedPlugin(Long pluginId) {
        return pluginRepository.findByIdAndStatus(
                        pluginId,
                        PluginStatus.PUBLISHED
                )
                .orElseThrow(() ->
                        new EntityNotFoundException("公开插件不存在")
                );
    }

    private void validateId(Long pluginId) {
        if (pluginId == null || pluginId <= 0) {
            throw new IllegalArgumentException("插件ID必须为正整数");
        }
    }
}