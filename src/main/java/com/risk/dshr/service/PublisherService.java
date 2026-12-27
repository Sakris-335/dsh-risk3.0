package com.risk.dshr.service;

import com.risk.dshr.entity.CompatibilityClaim;
import com.risk.dshr.entity.CompatibilityRelation;
import com.risk.dshr.entity.Plugin;
import com.risk.dshr.entity.PluginDependency;
import com.risk.dshr.entity.PluginVersion;
import com.risk.dshr.entity.enums.PluginStatus;
import com.risk.dshr.entity.enums.PluginVersionStatus;
import com.risk.dshr.repository.PluginRepository;
import com.risk.dshr.repository.PluginVersionRepository;
import com.risk.dshr.repository.PluginDependencyRepository;
import com.risk.dshr.repository.CompatibilityClaimRepository;
import com.risk.dshr.repository.CompatibilityRelationRepository;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.dto.*;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

@Service
@Transactional(readOnly = true)
public class PublisherService {

    private final PluginCatalogService pluginCatalogService;
    private final CompatibilityClaimService compatibilityClaimService;
    private final DependencyConstraintService dependencyConstraintService;
    private final CompatibilityRelationService compatibilityRelationService;

    private final PluginRepository pluginRepository;
    private final PluginVersionRepository pluginVersionRepository;
    private final PluginDependencyRepository dependencyRepository;
    private final CompatibilityClaimRepository claimRepository;
    private final CompatibilityRelationRepository relationRepository;

    public PublisherService(
            PluginCatalogService pluginCatalogService,
            CompatibilityClaimService compatibilityClaimService,
            DependencyConstraintService dependencyConstraintService,
            CompatibilityRelationService compatibilityRelationService,
            PluginRepository pluginRepository,
            PluginVersionRepository pluginVersionRepository,
            PluginDependencyRepository dependencyRepository,
            CompatibilityClaimRepository claimRepository,
            CompatibilityRelationRepository relationRepository
    ) {
        this.pluginCatalogService = pluginCatalogService;
        this.compatibilityClaimService = compatibilityClaimService;
        this.dependencyConstraintService = dependencyConstraintService;
        this.compatibilityRelationService = compatibilityRelationService;
        this.pluginRepository = pluginRepository;
        this.pluginVersionRepository = pluginVersionRepository;
        this.dependencyRepository = dependencyRepository;
        this.claimRepository = claimRepository;
        this.relationRepository = relationRepository;
    }

    /**
     * 注册插件。
     */
    @Transactional
    public PublisherPluginResponse registerPlugin(
            CurrentUser currentUser,
            PublisherPluginCreateRequest request
    ) {
        requirePublisher(currentUser);
        Objects.requireNonNull(request, "插件注册请求不能为空");

        Plugin plugin = new Plugin(
                request.name(),
                request.authorPrefix(),
                request.packageName(),
                request.repoUrl(),
                request.repoUrlNorm(),
                request.summary(),
                request.description(),
                PluginStatus.DRAFT
        );

        Plugin saved = pluginCatalogService.registerPlugin(
                currentUser.userId(),
                plugin
        );

        return PublisherPluginResponse.from(saved);
    }

    /**
     * 修正审核材料不足的插件。
     *
     * 仅允许修改本人 INSUFFICIENT 状态的插件。
     * 修改后仍保持 INSUFFICIENT，必须显式重新提交审核。
     */
    @Transactional
    public PublisherPluginResponse updateInsufficientPlugin(
            CurrentUser currentUser,
            Long pluginId,
            PublisherPluginUpdateRequest request
    ) {
        requirePublisher(currentUser);
        Objects.requireNonNull(request, "插件修改请求不能为空");

        Plugin plugin = requireOwnedPlugin(currentUser, pluginId);

        if (plugin.getStatus() != PluginStatus.INSUFFICIENT) {
            throw new IllegalArgumentException(
                    "只有 INSUFFICIENT 状态的插件才能通过此接口修正"
            );
        }

        if (pluginRepository.existsByRepoUrlNormAndNameAndIdNot(
                request.repoUrlNorm(),
                request.name(),
                pluginId
        )) {
            throw new IllegalArgumentException(
                    "相同规范化仓库地址和插件名称的记录已经存在"
            );
        }

        plugin.setName(request.name().trim());
        plugin.setAuthorPrefix(normalizeOptional(request.authorPrefix()));
        plugin.setPackageName(normalizeOptional(request.packageName()));
        plugin.setRepoUrl(request.repoUrl().trim());
        plugin.setRepoUrlNorm(request.repoUrlNorm().trim());
        plugin.setSummary(normalizeOptional(request.summary()));
        plugin.setDescription(normalizeOptional(request.description()));

        return PublisherPluginResponse.from(
                pluginRepository.save(plugin)
        );
    }

    /**
     * 查询当前发布者自己的插件。
     */
    public List<PublisherPluginResponse> findMyPlugins(
            CurrentUser currentUser
    ) {
        requirePublisher(currentUser);

        return pluginRepository.findByPublisherId(currentUser.userId())
                .stream()
                .map(PublisherPluginResponse::from)
                .toList();
    }

    /**
     * 为自己的插件登记新版本。
     */
    @Transactional
    public PublisherPluginVersionResponse registerPluginVersion(
            CurrentUser currentUser,
            Long pluginId,
            PublisherPluginVersionCreateRequest request
    ) {
        requirePublisher(currentUser);
        Objects.requireNonNull(request, "插件版本注册请求不能为空");

        requireOwnedPlugin(currentUser, pluginId);

        PluginVersion pluginVersion = new PluginVersion(
                request.version(),
                request.packageVersion(),
                request.releaseNotes(),
                request.releaseDate(),
                request.sourceUrl(),
                PluginVersionStatus.ACTIVE
        );

        PluginVersion saved =
                pluginCatalogService.registerPluginVersion(
                        pluginId,
                        pluginVersion
                );

        return PublisherPluginVersionResponse.from(saved);
    }

    /**
     * 查询自己插件的版本。
     */
    public List<PublisherPluginVersionResponse> findPluginVersions(
            CurrentUser currentUser,
            Long pluginId
    ) {
        requirePublisher(currentUser);
        requireOwnedPlugin(currentUser, pluginId);

        return pluginCatalogService.findPluginVersions(pluginId)
                .stream()
                .map(PublisherPluginVersionResponse::from)
                .toList();
    }

    /**
     * 查询本人插件版本的依赖声明。
     */
    public List<PublisherDependencyResponse> findDependencies(
            CurrentUser currentUser,
            Long pluginVersionId
    ) {
        requirePublisher(currentUser);
        requireOwnedPluginVersion(currentUser, pluginVersionId);

        return dependencyRepository
                .findByPluginVersion_Id(pluginVersionId)
                .stream()
                .map(PublisherDependencyResponse::from)
                .toList();
    }

    /**
     * 查询本人插件版本的宿主兼容性声明。
     */
    public List<PublisherClaimResponse> findClaims(
            CurrentUser currentUser,
            Long pluginVersionId
    ) {
        requirePublisher(currentUser);
        requireOwnedPluginVersion(currentUser, pluginVersionId);

        return claimRepository
                .findByPluginVersion_Id(pluginVersionId)
                .stream()
                .map(PublisherClaimResponse::from)
                .toList();
    }

    /**
     * 查询当前发布者自己提交的人工关系。
     */
    public List<PublisherRelationResponse> findMyRelations(
            CurrentUser currentUser
    ) {
        requirePublisher(currentUser);

        return relationRepository
                .findByCreatedBy_IdOrderByCreatedAtDesc(
                        currentUser.userId()
                )
                .stream()
                .map(PublisherRelationResponse::from)
                .toList();
    }

    /**
     * 为自己的插件版本提交 DSH 兼容性声明。
     *
     * 若相同版本组合已有 INSUFFICIENT 声明，
     * CompatibilityClaimService 会更新原声明并恢复 PENDING。
     */
    @Transactional
    public PublisherClaimResponse registerClaim(
            CurrentUser currentUser,
            Long pluginVersionId,
            PublisherClaimCreateRequest request
    ) {
        requirePublisher(currentUser);
        Objects.requireNonNull(request, "兼容性声明请求不能为空");

        requireOwnedPluginVersion(currentUser, pluginVersionId);

        CompatibilityClaim claim = new CompatibilityClaim();
        claim.setSupportStatus(request.supportStatus());
        claim.setSourceType(request.sourceType());
        claim.setEvidenceUrl(request.evidenceUrl());

        CompatibilityClaim saved =
                compatibilityClaimService.registerClaim(
                        currentUser.userId(),
                        pluginVersionId,
                        request.dshVersionId(),
                        claim
                );

        return PublisherClaimResponse.from(saved);
    }

    /**
     * 为自己的插件版本登记依赖约束。
     */
    @Transactional
    public PublisherDependencyResponse registerDependency(
            CurrentUser currentUser,
            Long pluginVersionId,
            PublisherDependencyCreateRequest request
    ) {
        requirePublisher(currentUser);
        Objects.requireNonNull(request, "依赖登记请求不能为空");

        requireOwnedPluginVersion(currentUser, pluginVersionId);

        PluginDependency dependency = new PluginDependency();
        dependency.setDependencyName(request.dependencyName());
        dependency.setRawConstraint(request.rawConstraint());
        dependency.setSourceType(request.sourceType());
        dependency.setEvidenceUrl(request.evidenceUrl());

        PluginDependency saved =
                dependencyConstraintService.registerDependency(
                        pluginVersionId,
                        dependency
                );

        return PublisherDependencyResponse.from(saved);
    }

    /**
     * 登记两个自己拥有的插件版本之间的人工关系。
     *
     * 若关系已被标记 INSUFFICIENT，
     * CompatibilityRelationService 会修正原记录并恢复 PENDING。
     */
    @Transactional
    public PublisherRelationResponse registerRelation(
            CurrentUser currentUser,
            PublisherRelationCreateRequest request
    ) {
        requirePublisher(currentUser);
        Objects.requireNonNull(request, "关系登记请求不能为空");

        requireOwnedPluginVersion(
                currentUser,
                request.pluginVersionAId()
        );

        requireOwnedPluginVersion(
                currentUser,
                request.pluginVersionBId()
        );

        CompatibilityRelation saved =
                compatibilityRelationService.registerRelation(
                        currentUser.userId(),
                        request.pluginVersionAId(),
                        request.pluginVersionBId(),
                        request.relationType(),
                        request.description(),
                        request.evidenceUrl()
                );

        return PublisherRelationResponse.from(saved);
    }

    private void requirePublisher(CurrentUser currentUser) {
        if (currentUser == null
                || currentUser.userId() == null
                || currentUser.role() == null
                || currentUser.role() !=
                   com.risk.dshr.entity.enums.UserRole.PUBLISHER) {
            throw new AccessDeniedException(
                    "仅发布者可以访问该接口"
            );
        }
    }

    private Plugin requireOwnedPlugin(
            CurrentUser currentUser,
            Long pluginId
    ) {
        if (pluginId == null) {
            throw new EntityNotFoundException("未找到该插件");
        }

        return pluginRepository.findById(pluginId)
                .filter(plugin ->
                        plugin.getPublisher() != null
                                && plugin.getPublisher().getId()
                                .equals(currentUser.userId())
                )
                .orElseThrow(() ->
                        new EntityNotFoundException("未找到该插件")
                );
    }

    private PluginVersion requireOwnedPluginVersion(
            CurrentUser currentUser,
            Long pluginVersionId
    ) {
        if (pluginVersionId == null) {
            throw new EntityNotFoundException("未找到该插件版本");
        }

        return pluginVersionRepository.findById(pluginVersionId)
                .filter(version ->
                        version.getPlugin() != null
                                && version.getPlugin().getPublisher() != null
                                && version.getPlugin().getPublisher()
                                .getId().equals(currentUser.userId())
                )
                .orElseThrow(() ->
                        new EntityNotFoundException("未找到该插件版本")
                );
    }

    private String normalizeOptional(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        return value.trim();
    }
}