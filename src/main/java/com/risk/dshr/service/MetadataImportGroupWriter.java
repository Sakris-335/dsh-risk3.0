package com.risk.dshr.service;

import com.risk.dshr.entity.*;
import com.risk.dshr.entity.enums.*;
import com.risk.dshr.importer.model.MetadataSnapshot;
import com.risk.dshr.importer.model.MetadataSnapshot.*;
import com.risk.dshr.repository.*;
import com.risk.dshr.semver.model.VersionConstraint;
import com.risk.dshr.semver.parser.ConstraintParser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

@Service
public class MetadataImportGroupWriter {

    private static final String PARSER_VERSION = "1.0.0";

    private final ImportBatchRepository batchRepository;
    private final ImportBatchDetailRepository detailRepository;
    private final SysUserRepository sysUserRepository;
    private final PluginRepository pluginRepository;
    private final PluginVersionRepository pluginVersionRepository;
    private final PluginDependencyRepository dependencyRepository;
    private final DshVersionRepository dshVersionRepository;
    private final CompatibilityClaimRepository claimRepository;
    private final ReviewTaskRepository reviewTaskRepository;

    public MetadataImportGroupWriter(
            ImportBatchRepository batchRepository,
            ImportBatchDetailRepository detailRepository,
            SysUserRepository sysUserRepository,
            PluginRepository pluginRepository,
            PluginVersionRepository pluginVersionRepository,
            PluginDependencyRepository dependencyRepository,
            DshVersionRepository dshVersionRepository,
            CompatibilityClaimRepository claimRepository,
            ReviewTaskRepository reviewTaskRepository
    ) {
        this.batchRepository = batchRepository;
        this.detailRepository = detailRepository;
        this.sysUserRepository = sysUserRepository;
        this.pluginRepository = pluginRepository;
        this.pluginVersionRepository = pluginVersionRepository;
        this.dependencyRepository = dependencyRepository;
        this.dshVersionRepository = dshVersionRepository;
        this.claimRepository = claimRepository;
        this.reviewTaskRepository = reviewTaskRepository;
    }

    /**
     * 单个插件组独立事务。
     *
     * 插件、版本、依赖、兼容性声明、审核任务和成功明细
     * 必须全部成功，才提交当前插件组。
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Long importGroup(
            Long batchId,
            Long systemUserId,
            PluginData pluginData,
            int recordNumber,
            String pluginKey,
            MetadataSnapshot snapshot
    ) {
        ImportBatch batch = batchRepository.findById(batchId)
                .orElseThrow(() ->
                        new IllegalStateException("导入批次不存在")
                );

        SysUser systemUser = sysUserRepository.findById(systemUserId)
                .orElseThrow(() ->
                        new IllegalStateException("系统导入账号不存在")
                );

        Map<String, DshVersion> dshVersionMap =
                ensureDshVersions(snapshot.dshVersions());

        Plugin plugin = new Plugin(
                pluginData.name().trim(),
                trimToNull(pluginData.authorPrefix()),
                trimToNull(pluginData.packageName()),
                pluginData.repoUrl().trim(),
                normalizeRepoUrl(pluginData.repoUrl()),
                trimToNull(pluginData.summary()),
                trimToNull(pluginData.description()),
                PluginStatus.PENDING
        );

        plugin.setPublisher(systemUser);

        Plugin savedPlugin = pluginRepository.saveAndFlush(plugin);

        createReviewTask(
                ReviewTargetType.PLUGIN,
                savedPlugin.getId(),
                systemUser
        );

        for (PluginVersionData versionData : pluginData.versions()) {
            PluginVersion pluginVersion = new PluginVersion(
                    versionData.version().trim(),
                    trimToNull(versionData.packageVersion()),
                    trimToNull(versionData.releaseNotes()),
                    versionData.releaseDate(),
                    trimToNull(versionData.sourceUrl()),
                    PluginVersionStatus.ACTIVE
            );

            pluginVersion.setPlugin(savedPlugin);

            PluginVersion savedVersion =
                    pluginVersionRepository.saveAndFlush(pluginVersion);

            importDependencies(
                    savedVersion,
                    versionData.dependencies()
            );

            importClaims(
                    savedVersion,
                    versionData.claims(),
                    dshVersionMap,
                    systemUser
            );
        }

        /*
         * 关键修正：
         * 成功导入明细直接关联本次创建的真实插件实体。
         * 不使用 pluginName 或 pluginKey 进行后续反向匹配。
         */
        ImportBatchDetail detail = new ImportBatchDetail(
                batch,
                savedPlugin,
                pluginKey,
                pluginData.name(),
                recordNumber,
                ImportDetailStatus.IMPORTED,
                null,
                null,
                null
        );

        detailRepository.save(detail);

        return savedPlugin.getId();
    }

    private Map<String, DshVersion> ensureDshVersions(
            java.util.List<DshVersionData> sourceVersions
    ) {
        Map<String, DshVersion> result = new HashMap<>();

        for (DshVersionData data : sourceVersions) {
            DshVersion existing = dshVersionRepository
                    .findByVersion(data.version())
                    .orElse(null);

            if (existing != null) {
                result.put(data.version(), existing);
                continue;
            }

            DshVersionChannel channel = DshVersionChannel.valueOf(
                    data.channel().trim().toUpperCase(Locale.ROOT)
            );

            DshVersion version = new DshVersion(
                    data.version().trim(),
                    channel,
                    data.releaseDate(),
                    trimToNull(data.sourceUrl()),
                    DshVersionStatus.ACTIVE
            );

            DshVersion saved = dshVersionRepository.saveAndFlush(version);
            result.put(saved.getVersion(), saved);
        }

        return result;
    }

    private void importDependencies(
            PluginVersion pluginVersion,
            java.util.List<DependencyData> dependencies
    ) {
        for (DependencyData data : dependencies) {
            PluginDependency dependency = new PluginDependency();

            dependency.setPluginVersion(pluginVersion);
            dependency.setDependencyName(data.name().trim());
            dependency.setRawConstraint(data.constraint().trim());
            dependency.setSourceType(DependencySourceType.IMPORT);
            dependency.setEvidenceUrl(trimToNull(data.evidenceUrl()));
            dependency.setParserVersion(PARSER_VERSION);

            /*
             * 保留所有原始依赖。
             *
             * 当前求解器无法识别的约束标记为 UNSUPPORTED，
             * 不删除依赖，也不伪装成 PARSED。
             */
            try {
                VersionConstraint parsed = ConstraintParser.parse(
                        data.constraint().trim()
                );

                dependency.setNormalizedConstraint(parsed.toString());
                dependency.setParseStatus(DependencyParseStatus.PARSED);

            } catch (IllegalArgumentException exception) {
                dependency.setNormalizedConstraint(null);
                dependency.setParseStatus(
                        DependencyParseStatus.UNSUPPORTED
                );
            }

            dependencyRepository.save(dependency);
        }
    }

    private void importClaims(
            PluginVersion pluginVersion,
            java.util.List<ClaimData> claims,
            Map<String, DshVersion> dshVersionMap,
            SysUser systemUser
    ) {
        for (ClaimData data : claims) {
            DshVersion dshVersion = dshVersionMap.get(data.dshVersion());

            if (dshVersion == null) {
                throw new IllegalStateException(
                        "兼容性声明引用了未导入的 DSH 版本："
                                + data.dshVersion()
                );
            }

            CompatibilityClaim claim = new CompatibilityClaim();
            claim.setPluginVersion(pluginVersion);
            claim.setDshVersion(dshVersion);
            claim.setSupportStatus(
                    ClaimSupportStatus.valueOf(
                            data.supportStatus()
                                    .trim()
                                    .toUpperCase(Locale.ROOT)
                    )
            );
            claim.setSourceType(ClaimSourceType.IMPORT);
            claim.setEvidenceUrl(trimToNull(data.evidenceUrl()));
            claim.setReviewStatus(ClaimReviewStatus.PENDING);
            claim.setCreatedBy(systemUser);

            CompatibilityClaim savedClaim =
                    claimRepository.saveAndFlush(claim);

            createReviewTask(
                    ReviewTargetType.CLAIM,
                    savedClaim.getId(),
                    systemUser
            );
        }
    }

    private void createReviewTask(
            ReviewTargetType targetType,
            Long targetId,
            SysUser systemUser
    ) {
        ReviewTask task = new ReviewTask();
        task.setTargetType(targetType);
        task.setTargetId(targetId);
        task.setSubmitter(systemUser);
        task.setStatus(ReviewTaskStatus.PENDING);

        reviewTaskRepository.saveAndFlush(task);
    }

    /**
     * 与元数据解析层的插件组 key 规则保持一致。
     */
    private String normalizeRepoUrl(String value) {
        String normalized = value.trim().toLowerCase(Locale.ROOT);

        while (normalized.endsWith("/")) {
            normalized = normalized.substring(
                    0,
                    normalized.length() - 1
            );
        }

        if (normalized.endsWith(".git")) {
            normalized = normalized.substring(
                    0,
                    normalized.length() - 4
            );
        }

        return normalized;
    }

    private String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}