package com.risk.dshr.service;

import com.risk.dshr.entity.PluginDependency;
import com.risk.dshr.entity.PluginVersion;
import com.risk.dshr.entity.enums.DependencyParseStatus;
import com.risk.dshr.semver.model.VersionConstraint;
import com.risk.dshr.semver.parser.ConstraintParser;
import com.risk.dshr.semver.solver.PluginConstraintIndex;
import com.risk.dshr.semver.solver.UnsatCoreExtractor;
import com.risk.dshr.repository.PluginDependencyRepository;
import com.risk.dshr.repository.PluginVersionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
@Transactional(readOnly = true)
public class DependencyConstraintService {

    private static final String PARSER_VERSION = "1.0.0";

    private final PluginDependencyRepository dependencyRepository;
    private final PluginVersionRepository pluginVersionRepository;

    public DependencyConstraintService(
            PluginDependencyRepository dependencyRepository,
            PluginVersionRepository pluginVersionRepository
    ) {
        this.dependencyRepository = dependencyRepository;
        this.pluginVersionRepository = pluginVersionRepository;
    }

    @Transactional
    public PluginDependency registerDependency(
            Long pluginVersionId,
            PluginDependency dependency
    ) {
        if (pluginVersionId == null) {
            throw new IllegalArgumentException("插件版本 ID 不能为空");
        }
        if (dependency == null) {
            throw new IllegalArgumentException("依赖信息不能为空");
        }

        String dependencyName = dependency.getDependencyName();
        String rawConstraint = dependency.getRawConstraint();

        if (dependencyName == null || dependencyName.isBlank()) {
            throw new IllegalArgumentException("依赖模块名称不能为空");
        }
        if (dependencyName.length() > 200) {
            throw new IllegalArgumentException("依赖模块名称长度不能超过 200");
        }
        if (rawConstraint == null || rawConstraint.isBlank()) {
            throw new IllegalArgumentException("原始版本约束不能为空");
        }
        if (rawConstraint.length() > 500) {
            throw new IllegalArgumentException("原始版本约束长度不能超过 500");
        }
        if (dependency.getSourceType() == null) {
            throw new IllegalArgumentException("依赖来源不能为空");
        }

        PluginVersion pluginVersion = pluginVersionRepository.findById(pluginVersionId)
                .orElseThrow(() -> new IllegalArgumentException("插件版本不存在"));

        if (dependencyRepository.existsByPluginVersion_IdAndDependencyName(
                pluginVersionId, dependencyName)) {
            throw new IllegalArgumentException("该插件版本已登记此依赖模块");
        }

        dependency.setPluginVersion(pluginVersion);
        dependency.setDependencyName(dependencyName.trim());
        dependency.setRawConstraint(rawConstraint.trim());
        dependency.setParserVersion(PARSER_VERSION);

        try {
            VersionConstraint parsed =
                    ConstraintParser.parse(rawConstraint.trim());

            dependency.setNormalizedConstraint(parsed.toString());
            dependency.setParseStatus(DependencyParseStatus.PARSED);

        } catch (IllegalArgumentException exception) {
            dependency.setNormalizedConstraint(null);
            dependency.setParseStatus(DependencyParseStatus.UNSUPPORTED);
        }

        return dependencyRepository.save(dependency);
    }

    public List<PluginDependency> findByPluginVersion(Long pluginVersionId) {
        if (pluginVersionId == null) {
            throw new IllegalArgumentException("插件版本 ID 不能为空");
        }

        return dependencyRepository.findByPluginVersion_Id(pluginVersionId);
    }

    /**
     * 构建插件组合的约束索引。
     *
     * 注意：
     * 这里只将当前能够成功解析的约束放入索引。
     * 对于解析失败的依赖，由 findUnknownReasons() 负责
     * 将其识别为 UNKNOWN，防止解析失败被误判为 SAT。
     */
    public PluginConstraintIndex buildIndex(Set<Long> pluginVersionIds) {
        validatePluginVersionIds(pluginVersionIds);

        if (pluginVersionIds.isEmpty()) {
            return new PluginConstraintIndex(List.of());
        }

        List<PluginDependency> dependencies =
                dependencyRepository.findByPluginVersion_IdInAndParseStatus(
                        pluginVersionIds,
                        DependencyParseStatus.PARSED
                );

        List<UnsatCoreExtractor.ConstraintEntry> entries =
                new ArrayList<>();

        for (PluginDependency dependency : dependencies) {
            try {
                VersionConstraint constraint =
                        ConstraintParser.parse(dependency.getRawConstraint());

                String pluginId = String.valueOf(
                        dependency.getPluginVersion().getId()
                );

                entries.add(new UnsatCoreExtractor.ConstraintEntry(
                        pluginId,
                        dependency.getDependencyName(),
                        constraint
                ));

            } catch (IllegalArgumentException exception) {
                // 不将无法解析的约束放入求解索引。
                // findUnknownReasons() 会将该情况转换为 UNKNOWN。
            }
        }

        return new PluginConstraintIndex(entries);
    }

    /**
     * 检查所选插件版本是否存在无法参与约束求解的依赖。
     *
     * 检查两类情况：
     * 1. parseStatus 不是 PARSED；
     * 2. parseStatus 虽然是 PARSED，但 rawConstraint 重新解析失败。
     */
    public List<String> findUnknownReasons(Set<Long> pluginVersionIds) {
        validatePluginVersionIds(pluginVersionIds);

        if (pluginVersionIds.isEmpty()) {
            return List.of();
        }

        List<PluginDependency> dependencies =
                dependencyRepository.findByPluginVersion_IdIn(pluginVersionIds);

        Set<String> reasons = new LinkedHashSet<>();

        for (PluginDependency dependency : dependencies) {

            Long versionId = dependency.getPluginVersion() == null
                    ? null
                    : dependency.getPluginVersion().getId();

            String dependencyName = dependency.getDependencyName();

            if (dependency.getParseStatus() != DependencyParseStatus.PARSED) {

                reasons.add(
                        buildUnknownReason(
                                versionId,
                                dependencyName,
                                "解析状态为 " + dependency.getParseStatus()
                        )
                );

                continue;
            }

            try {
                ConstraintParser.parse(dependency.getRawConstraint());

            } catch (IllegalArgumentException exception) {

                reasons.add(
                        buildUnknownReason(
                                versionId,
                                dependencyName,
                                "解析状态标记为 PARSED，但原始约束重新解析失败："
                                        + safeMessage(exception)
                        )
                );
            }
        }

        return new ArrayList<>(reasons);
    }

    private String buildUnknownReason(
            Long pluginVersionId,
            String dependencyName,
            String detail
    ) {
        return "插件版本 " + pluginVersionId
                + " 的依赖模块 " + dependencyName
                + " 无法参与约束求解：" + detail;
    }

    private String safeMessage(Exception exception) {
        String message = exception.getMessage();

        if (message == null || message.isBlank()) {
            return exception.getClass().getSimpleName();
        }

        return message;
    }

    private void validatePluginVersionIds(Set<Long> pluginVersionIds) {
        if (pluginVersionIds == null) {
            throw new IllegalArgumentException("插件版本 ID 集合不能为空");
        }

        for (Long id : pluginVersionIds) {
            if (id == null || id <= 0) {
                throw new IllegalArgumentException("插件版本 ID 必须为正整数");
            }
        }
    }
}