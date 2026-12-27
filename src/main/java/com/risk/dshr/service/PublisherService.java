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
     *
     * 插件初始状态由 PluginCatalogService 强制设置为 DRAFT。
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

        // 必须先检查版本归属，不能只凭 ID 直接查询。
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

        // 不存在和不属于当前发布者统一按 404 处理。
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
     * A、B 两个版本都必须属于当前发布者。
     * 关系排序、去重、MANUAL 来源和 PENDING 状态
     * 继续由 CompatibilityRelationService 负责。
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

    /**
     * 校验当前用户是否为发布者。
     *
     * 不在这里重新查询用户状态：
     * JwtAuthenticationFilter 已经在每次请求时
     * 从数据库重新加载用户并检查 ACTIVE 状态。
     */
    private void requirePublisher(CurrentUser currentUser) {
        if (currentUser == null
                || currentUser.userId() == null
                || currentUser.role() == null
                || currentUser.role().name().equals("PUBLISHER") == false) {
            throw new AccessDeniedException("仅发布者可以访问该接口");
        }
    }

    /**
     * 查询插件并检查归属。
     *
     * 不存在和不属于当前用户统一返回 404，
     * 避免泄漏其他发布者的资源是否存在。
     */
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

    /**
     * 查询插件版本并检查其所属插件的发布者。
     */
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
}