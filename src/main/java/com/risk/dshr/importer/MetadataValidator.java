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

    /**
     * SemVer 2.0.0 格式。
     *
     * 支持：
     * 1.2.3
     * 1.2.3-beta.1
     * 1.2.3+build.123
     * 1.2.3-beta.1+build.123
     */
    private static final String SEMVER_REGEX =
            "^(0|[1-9]\\d*)\\."
                    + "(0|[1-9]\\d*)\\."
                    + "(0|[1-9]\\d*)"
                    + "(-[0-9A-Za-z.-]+)?"
                    + "(\\+[0-9A-Za-z.-]+)?$";

    /**
     * 对完整元数据快照进行严格校验。
     *
     * 保留原有整体校验行为：
     * 1. 快照不能为空；
     * 2. 插件列表不能为空；
     * 3. 校验全局 DSH 版本；
     * 4. 校验全部插件及其版本、依赖和兼容性声明。
     */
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

    /**
     * 对单个插件组进行校验。
     *
     * originalIndex 表示该插件在原始文件 plugins 数组或插件列表中的位置，
     * 用于保留错误字段路径，例如：
     *
     * plugins[2].name
     * plugins[2].versions[0].version
     *
     * 此方法不执行整体快照校验，也不检查跨插件重复项。
     * 插件自身字段、版本、依赖和兼容性声明的校验规则与 validate() 保持一致。
     *
     * @param plugin       待校验的插件
     * @param originalIndex 插件在原始文件中的索引
     * @return 不可修改的校验问题列表
     */
    public List<ValidationIssue> validatePluginGroup(
            PluginData plugin,
            int originalIndex
    ) {
        List<ValidationIssue> issues = new ArrayList<>();

        String path = "plugins[" + Math.max(originalIndex, 0) + "]";

        if (plugin == null) {
            issues.add(issue(
                    "PLUGIN_REQUIRED",
                    path,
                    "插件数据不能为空"
            ));
            return List.copyOf(issues);
        }

        validatePluginFields(plugin, path, issues);

        return List.copyOf(issues);
    }

    /**
     * 对全局 DSH 版本列表进行独立校验。
     *
     * 供 MetadataGroupParsingService 使用。
     * 校验规则与完整快照 validate() 中的 DSH 版本校验保持一致。
     *
     * @param versions DSH 版本列表
     * @return 不可修改的校验问题列表
     */
    public List<ValidationIssue> validateDshVersions(
            List<DshVersionData> versions
    ) {
        List<ValidationIssue> issues = new ArrayList<>();

        validateDshVersions(versions, issues);

        return List.copyOf(issues);
    }

    /**
     * 校验全局 DSH 版本列表。
     */
    private void validateDshVersions(
            List<DshVersionData> versions,
            List<ValidationIssue> issues
    ) {
        if (versions == null) {
            return;
        }

        Set<String> seen = new HashSet<>();

        for (int i = 0; i < versions.size(); i++) {
            DshVersionData version = versions.get(i);
            String path = "dshVersions[" + i + "]";

            if (version == null) {
                issues.add(issue(
                        "DSH_VERSION_REQUIRED",
                        path,
                        "DSH 版本数据不能为空"
                ));
                continue;
            }

            required(
                    version.version(),
                    path + ".version",
                    "DSH 版本号不能为空",
                    issues
            );

            semver(
                    version.version(),
                    path + ".version",
                    issues
            );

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

    /**
     * 校验完整插件列表。
     *
     * 除单个插件的字段校验外，还负责检查跨插件重复项。
     */
    private void validatePlugins(
            List<PluginData> plugins,
            List<ValidationIssue> issues
    ) {
        Set<String> pluginKeys = new HashSet<>();

        for (int i = 0; i < plugins.size(); i++) {
            PluginData plugin = plugins.get(i);
            String path = "plugins[" + i + "]";

            if (plugin == null) {
                issues.add(issue(
                        "PLUGIN_REQUIRED",
                        path,
                        "插件数据不能为空"
                ));
                continue;
            }

            validatePluginFields(plugin, path, issues);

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
        }
    }

    /**
     * 校验单个插件的字段及其全部版本信息。
     *
     * 此方法是整体插件校验和插件组独立校验共用的核心逻辑，
     * 避免两种导入模式使用不同的校验规则。
     */
    private void validatePluginFields(
            PluginData plugin,
            String path,
            List<ValidationIssue> issues
    ) {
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

        validatePluginVersions(
                plugin.versions(),
                path,
                issues
        );
    }

    /**
     * 校验插件版本列表。
     */
    private void validatePluginVersions(
            List<PluginVersionData> versions,
            String pluginPath,
            List<ValidationIssue> issues
    ) {
        if (versions == null || versions.isEmpty()) {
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

            if (version == null) {
                issues.add(issue(
                        "PLUGIN_VERSION_REQUIRED",
                        path,
                        "插件版本数据不能为空"
                ));
                continue;
            }

            required(
                    version.version(),
                    path + ".version",
                    "插件版本号不能为空",
                    issues
            );

            semver(
                    version.version(),
                    path + ".version",
                    issues
            );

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

    /**
     * 校验插件依赖。
     */
    private void validateDependencies(
            List<DependencyData> dependencies,
            String parentPath,
            List<ValidationIssue> issues
    ) {
        if (dependencies == null) {
            return;
        }

        Set<String> names = new HashSet<>();

        for (int i = 0; i < dependencies.size(); i++) {
            DependencyData dependency = dependencies.get(i);
            String path = parentPath + ".dependencies[" + i + "]";

            if (dependency == null) {
                issues.add(issue(
                        "DEPENDENCY_REQUIRED",
                        path,
                        "依赖数据不能为空"
                ));
                continue;
            }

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

    /**
     * 校验插件兼容性声明。
     */
    private void validateClaims(
            List<ClaimData> claims,
            String parentPath,
            List<ValidationIssue> issues
    ) {
        if (claims == null) {
            return;
        }

        Set<String> dshVersions = new HashSet<>();

        for (int i = 0; i < claims.size(); i++) {
            ClaimData claim = claims.get(i);
            String path = parentPath + ".claims[" + i + "]";

            if (claim == null) {
                issues.add(issue(
                        "CLAIM_REQUIRED",
                        path,
                        "兼容性声明数据不能为空"
                ));
                continue;
            }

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

    /**
     * 校验 SemVer 版本号。
     */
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

    /**
     * 校验 URL。
     *
     * 仅允许合法的 HTTP 或 HTTPS 地址。
     */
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

    /**
     * 必填字段校验。
     */
    private void required(
            String value,
            String path,
            String message,
            List<ValidationIssue> issues
    ) {
        if (value == null || value.isBlank()) {
            issues.add(issue(
                    "REQUIRED_FIELD",
                    path,
                    message
            ));
        }
    }

    /**
     * 字段最大长度校验。
     */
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

    /**
     * 判断字符串是否属于指定枚举。
     */
    private boolean enumContains(
            Class<? extends Enum<?>> enumType,
            String value
    ) {
        return Arrays.stream(enumType.getEnumConstants())
                .anyMatch(item -> item.name().equalsIgnoreCase(value));
    }

    /**
     * 规范化仓库地址，用于重复插件识别。
     */
    private String normalizeRepoUrl(String value) {
        if (value == null) {
            return "";
        }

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

    /**
     * 规范化普通字符串。
     */
    private String normalize(String value) {
        return value == null
                ? ""
                : value.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * 创建校验问题。
     */
    private ValidationIssue issue(
            String code,
            String path,
            String message
    ) {
        return new ValidationIssue(
                code,
                path,
                message
        );
    }

    /**
     * 元数据校验问题。
     */
    public record ValidationIssue(
            String errorCode,
            String fieldPath,
            String message
    ) {
    }
}