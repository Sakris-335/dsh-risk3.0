package com.risk.dshr.importer.model;

import com.risk.dshr.entity.enums.ImportFileFormat;

import java.time.LocalDate;
import java.util.List;

/**
 * 元数据快照统一模型。
 *
 * CSV 和 JSON 解析器都必须输出此结构。
 * 本模型不直接依赖 JPA Entity。
 */
public record MetadataSnapshot(
        String datasetVersion,
        ImportFileFormat sourceFormat,
        List<DshVersionData> dshVersions,
        List<PluginData> plugins
) {

    public MetadataSnapshot {
        dshVersions = dshVersions == null ? List.of() : List.copyOf(dshVersions);
        plugins = plugins == null ? List.of() : List.copyOf(plugins);
    }

    public record DshVersionData(
            String version,
            String channel,
            LocalDate releaseDate,
            String sourceUrl
    ) {
    }

    public record PluginData(
            String name,
            String authorPrefix,
            String packageName,
            String repoUrl,
            String summary,
            String description,
            String sourcePublisher,
            List<PluginVersionData> versions
    ) {

        public PluginData {
            versions = versions == null ? List.of() : List.copyOf(versions);
        }
    }

    public record PluginVersionData(
            String version,
            String packageVersion,
            LocalDate releaseDate,
            String releaseNotes,
            String sourceUrl,
            List<DependencyData> dependencies,
            List<ClaimData> claims
    ) {

        public PluginVersionData {
            dependencies = dependencies == null
                    ? List.of()
                    : List.copyOf(dependencies);

            claims = claims == null ? List.of() : List.copyOf(claims);
        }
    }

    public record DependencyData(
            String name,
            String constraint,
            String evidenceUrl
    ) {
    }

    public record ClaimData(
            String dshVersion,
            String supportStatus,
            String evidenceUrl
    ) {
    }
}