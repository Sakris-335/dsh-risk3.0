package com.risk.dshr.importer;

import com.risk.dshr.entity.enums.ClaimSupportStatus;
import com.risk.dshr.entity.enums.DshVersionChannel;
import com.risk.dshr.importer.model.MetadataSnapshot;
import com.risk.dshr.importer.model.MetadataSnapshot.*;

import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.*;

@Component
public class MetadataValidator {

    private static final int PLUGIN_NAME_MAX = 150;
    private static final int AUTHOR_PREFIX_MAX = 100;
    private static final int PACKAGE_NAME_MAX = 200;
    private static final int REPO_URL_MAX = 500;
    private static final int SUMMARY_MAX = 500;
    private static final int SOURCE_URL_MAX = 500;
    private static final int DEPENDENCY_NAME_MAX = 200;
    private static final int CONSTRAINT_MAX = 500;

    private static final String SEMVER_REGEX =
            "^(0|[1-9]\\d*)\\."
                    + "(0|[1-9]\\d*)\\."
                    + "(0|[1-9]\\d*)"
                    + "(-[0-9A-Za-z.-]+)?"
                    + "(\\+[0-9A-Za-z.-]+)?$";

    public List<ValidationIssue> validate(MetadataSnapshot snapshot) {
        List<ValidationIssue> issues = new ArrayList<>();

        if (snapshot == null) {
            issues.add(issue(
                    "SNAPSHOT_REQUIRED",
                    "$",
                    "元数据快照不能为空"
            ));
            return List.copyOf(issues);
        }

        if (snapshot.plugins().isEmpty()) {
            issues.add(issue(
                    "PLUGINS_REQUIRED",
                    "plugins",
                    "至少需要一个插件"
            ));
        }

        validateDshVersions(snapshot.dshVersions(), issues);
        validatePlugins(snapshot.plugins(), issues);

        return List.copyOf(issues);
    }

    private void validateDshVersions(
            List<DshVersionData> versions,
            List<ValidationIssue> issues
    ) {
        Set<String> seen = new HashSet<>();

        for (int i = 0; i < versions.size(); i++) {
            DshVersionData version = versions.get(i);
            String path = "dshVersions[" + i + "]";

            required(version.version(), path + ".version",
                    "DSH 版本号不能为空", issues);

            semver(version.version(), path + ".version", issues);

            if (version.channel() == null
                    || !enumContains(
                            DshVersionChannel.class,
                            version.channel()
                    )) {
                issues.add(issue(
                        "INVALID_DSH_CHANNEL",
                        path + ".channel",
                        "DSH 发布渠道必须是 STABLE 或 PRERELEASE"
                ));
            }

            validateUrl(
                    version.sourceUrl(),
                    path + ".sourceUrl",
                    false,
                    issues
            );

            if (version.version() != null
                    && !seen.add(version.version())) {
                issues.add(issue(
                        "DUPLICATE_DSH_VERSION",
                        path + ".version",
                        "DSH 版本号重复"
                ));
            }
        }
    }

    private void validatePlugins(
            List<PluginData> plugins,
            List<ValidationIssue> issues
    ) {
        Set<String> pluginKeys = new HashSet<>();

        for (int i = 0; i < plugins.size(); i++) {
            PluginData plugin = plugins.get(i);
            String path = "plugins[" + i + "]";

            required(
                    plugin.name(),
                    path + ".name",
                    "插件名称不能为空",
                    issues
            );

            maxLength(
                    plugin.name(),
                    PLUGIN_NAME_MAX,
                    path + ".name",
                    issues
            );

            maxLength(
                    plugin.authorPrefix(),
                    AUTHOR_PREFIX_MAX,
                    path + ".authorPrefix",
                    issues
            );

            maxLength(
                    plugin.packageName(),
                    PACKAGE_NAME_MAX,
                    path + ".packageName",
                    issues
            );

            maxLength(
                    plugin.repoUrl(),
                    REPO_URL_MAX,
                    path + ".repoUrl",
                    issues
            );

            maxLength(
                    plugin.summary(),
                    SUMMARY_MAX,
                    path + ".summary",
                    issues
            );

            required(
                    plugin.repoUrl(),
                    path + ".repoUrl",
                    "插件仓库地址不能为空",
                    issues
            );

            validateUrl(
                    plugin.repoUrl(),
                    path + ".repoUrl",
                    true,
                    issues
            );

            String key = normalizeRepoUrl(plugin.repoUrl())
                    + "|" + normalize(plugin.name());

            if (plugin.name() != null
                    && plugin.repoUrl() != null
                    && !pluginKeys.add(key)) {
                issues.add(issue(
                        "DUPLICATE_PLUGIN",
                        path,
                        "同一快照中存在重复插件（仓库地址和名称相同）"
                ));
            }

            validatePluginVersions(
                    plugin.versions(),
                    path,
                    issues
            );
        }
    }

    private void validatePluginVersions(
            List<PluginVersionData> versions,
            String pluginPath,
            List<ValidationIssue> issues
    ) {
        if (versions.isEmpty()) {
            issues.add(issue(
                    "PLUGIN_VERSION_REQUIRED",
                    pluginPath + ".versions",
                    "插件至少需要一个版本"
            ));
            return;
        }

        Set<String> versionKeys = new HashSet<>();

        for (int i = 0; i < versions.size(); i++) {
            PluginVersionData version = versions.get(i);
            String path = pluginPath + ".versions[" + i + "]";

            required(
                    version.version(),
                    path + ".version",
                    "插件版本号不能为空",
                    issues
            );

            semver(version.version(), path + ".version", issues);

            if (version.version() != null
                    && !versionKeys.add(version.version())) {
                issues.add(issue(
                        "DUPLICATE_PLUGIN_VERSION",
                        path + ".version",
                        "同一插件内部存在重复版本"
                ));
            }

            validateUrl(
                    version.sourceUrl(),
                    path + ".sourceUrl",
                    false,
                    issues
            );

            validateDependencies(
                    version.dependencies(),
                    path,
                    issues
            );

            validateClaims(
                    version.claims(),
                    path,
                    issues
            );
        }
    }

    private void validateDependencies(
            List<DependencyData> dependencies,
            String parentPath,
            List<ValidationIssue> issues
    ) {
        Set<String> names = new HashSet<>();

        for (int i = 0; i < dependencies.size(); i++) {
            DependencyData dependency = dependencies.get(i);
            String path = parentPath + ".dependencies[" + i + "]";

            required(
                    dependency.name(),
                    path + ".name",
                    "依赖名称不能为空",
                    issues
            );

            required(
                    dependency.constraint(),
                    path + ".constraint",
                    "依赖约束不能为空",
                    issues
            );

            maxLength(
                    dependency.name(),
                    DEPENDENCY_NAME_MAX,
                    path + ".name",
                    issues
            );

            maxLength(
                    dependency.constraint(),
                    CONSTRAINT_MAX,
                    path + ".constraint",
                    issues
            );

            if (dependency.name() != null
                    && !names.add(normalize(dependency.name()))) {
                issues.add(issue(
                        "DUPLICATE_DEPENDENCY",
                        path + ".name",
                        "同一插件版本中存在重复依赖名称"
                ));
            }

            validateUrl(
                    dependency.evidenceUrl(),
                    path + ".evidenceUrl",
                    false,
                    issues
            );
        }
    }

    private void validateClaims(
            List<ClaimData> claims,
            String parentPath,
            List<ValidationIssue> issues
    ) {
        Set<String> dshVersions = new HashSet<>();

        for (int i = 0; i < claims.size(); i++) {
            ClaimData claim = claims.get(i);
            String path = parentPath + ".claims[" + i + "]";

            required(
                    claim.dshVersion(),
                    path + ".dshVersion",
                    "兼容性声明必须指定 DSH 版本",
                    issues
            );

            required(
                    claim.supportStatus(),
                    path + ".supportStatus",
                    "兼容性声明必须指定支持状态",
                    issues
            );

            if (claim.supportStatus() != null
                    && !enumContains(
                            ClaimSupportStatus.class,
                            claim.supportStatus()
                    )) {
                issues.add(issue(
                        "INVALID_SUPPORT_STATUS",
                        path + ".supportStatus",
                        "支持状态必须是 SUPPORTED、UNSUPPORTED 或 UNKNOWN"
                ));
            }

            if (claim.dshVersion() != null
                    && !dshVersions.add(claim.dshVersion())) {
                issues.add(issue(
                        "DUPLICATE_CLAIM",
                        path + ".dshVersion",
                        "同一插件版本不能重复声明同一 DSH 版本"
                ));
            }

            validateUrl(
                    claim.evidenceUrl(),
                    path + ".evidenceUrl",
                    false,
                    issues
            );
        }
    }

    private void semver(
            String value,
            String path,
            List<ValidationIssue> issues
    ) {
        if (value == null || value.isBlank()) {
            return;
        }

        if (!value.matches(SEMVER_REGEX)) {
            issues.add(issue(
                    "INVALID_SEMVER",
                    path,
                    "版本号必须符合 SemVer 格式，例如 1.2.3 或 1.2.3-beta.1"
            ));
        }
    }

    private void validateUrl(
            String value,
            String path,
            boolean required,
            List<ValidationIssue> issues
    ) {
        if (value == null || value.isBlank()) {
            if (required) {
                issues.add(issue(
                        "URL_REQUIRED",
                        path,
                        "URL 不能为空"
                ));
            }
            return;
        }

        try {
            URI uri = new URI(value.trim());

            String scheme = uri.getScheme();

            if (uri.getHost() == null
                    || scheme == null
                    || !(scheme.equalsIgnoreCase("http")
                    || scheme.equalsIgnoreCase("https"))) {
                throw new URISyntaxException(value, "invalid URL");
            }

        } catch (URISyntaxException exception) {
            issues.add(issue(
                    "INVALID_URL",
                    path,
                    "URL 必须是合法的 HTTP 或 HTTPS 地址"
            ));
        }
    }

    private void required(
            String value,
            String path,
            String message,
            List<ValidationIssue> issues
    ) {
        if (value == null || value.isBlank()) {
            issues.add(issue("REQUIRED_FIELD", path, message));
        }
    }

    private void maxLength(
            String value,
            int max,
            String path,
            List<ValidationIssue> issues
    ) {
        if (value != null && value.length() > max) {
            issues.add(issue(
                    "FIELD_TOO_LONG",
                    path,
                    "字段长度不能超过 " + max
            ));
        }
    }

    private boolean enumContains(
            Class<? extends Enum<?>> enumType,
            String value
    ) {
        return Arrays.stream(enumType.getEnumConstants())
                .anyMatch(item -> item.name().equalsIgnoreCase(value));
    }

    private String normalizeRepoUrl(String value) {
        if (value == null) {
            return "";
        }

        String normalized = value.trim().toLowerCase(Locale.ROOT);

        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }

        if (normalized.endsWith(".git")) {
            normalized = normalized.substring(
                    0,
                    normalized.length() - 4
            );
        }

        return normalized;
    }

    private String normalize(String value) {
        return value == null
                ? ""
                : value.trim().toLowerCase(Locale.ROOT);
    }

    private ValidationIssue issue(
            String code,
            String path,
            String message
    ) {
        return new ValidationIssue(code, path, message);
    }

    public record ValidationIssue(
            String errorCode,
            String fieldPath,
            String message
    ) {
    }
}
