package com.risk.dshr.semver.parser;

import com.risk.dshr.semver.model.SemanticVersion;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 语义化版本解析器。
 *
 * 负责将符合 SemVer 2.0.0 规范的版本字符串
 * 转换为 SemanticVersion 对象。
 *
 * 支持格式：
 *
 * 1. 1.2.3
 * 2. 1.2.3-alpha
 * 3. 1.2.3-alpha.1
 * 4. 1.2.3+build.123
 * 5. 1.2.3-alpha.1+build.123
 *
 * 不负责解析版本约束表达式。
 * 例如 ^1.2.0、>=1.0.0 等由后续 ConstraintParser 处理。
 */
public final class VersionParser {

    /**
     * SemVer 2.0.0 版本格式正则表达式。
     *
     * 主版本、次版本、修订版本：
     * 必须为非负整数，不能包含前导零。
     *
     * 预发布标识符：
     * 允许 ASCII 字母、数字、连字符，
     * 多个标识符之间使用点号分隔。
     *
     * 构建元数据：
     * 允许 ASCII 字母、数字、连字符，
     * 多个标识符之间使用点号分隔。
     */
    private static final Pattern VERSION_PATTERN = Pattern.compile(
            "^(0|[1-9][0-9]*)"
                    + "\\.(0|[1-9][0-9]*)"
                    + "\\.(0|[1-9][0-9]*)"
                    + "(?:-([0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*))?"
                    + "(?:\\+([0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*))?$"
    );

    /**
     * 工具类不允许外部实例化。
     */
    private VersionParser() {
        throw new UnsupportedOperationException(
                "VersionParser 是工具类，不允许实例化");
    }

    /**
     * 解析语义化版本字符串。
     *
     * @param version 原始版本字符串
     * @return SemanticVersion 版本对象
     * @throws IllegalArgumentException 版本格式非法或数值超出当前模型范围
     */
    public static SemanticVersion parse(String version) {

        // 1. 检查 null。
        if (version == null) {
            throw new IllegalArgumentException(
                    "版本字符串不能为 null");
        }

        // 2. 不允许空字符串。
        if (version.isEmpty()) {
            throw new IllegalArgumentException(
                    "版本字符串不能为空");
        }

        // 3. 严格匹配 SemVer 格式。
        // 不自动 trim，避免静默修改原始元数据。
        Matcher matcher = VERSION_PATTERN.matcher(version);

        if (!matcher.matches()) {
            throw new IllegalArgumentException(
                    "非法的 SemVer 版本格式：" + version);
        }

        try {

            // 4. 解析主版本、次版本、修订版本。
            int major = Integer.parseInt(matcher.group(1));
            int minor = Integer.parseInt(matcher.group(2));
            int patch = Integer.parseInt(matcher.group(3));

            // 5. 解析预发布标识符。
            List<String> prereleaseIdentifiers =
                    parseIdentifiers(matcher.group(4));

            // 6. 解析构建元数据。
            List<String> buildMetadataIdentifiers =
                    parseIdentifiers(matcher.group(5));

            // 7. 创建版本对象。
            // SemanticVersion 内部还会校验预发布数字标识符前导零等规则。
            return new SemanticVersion(
                    major,
                    minor,
                    patch,
                    prereleaseIdentifiers,
                    buildMetadataIdentifiers
            );

        } catch (NumberFormatException exception) {

            // 当前 SemanticVersion 使用 int 保存核心版本号。
            // 超出 Integer.MAX_VALUE 时明确报告，不允许静默截断。
            throw new IllegalArgumentException(
                    "版本号超出当前支持的整数范围：" + version,
                    exception
            );
        }
    }

    /**
     * 解析点号分隔的标识符。
     *
     * 例如：
     * alpha.1 -> ["alpha", "1"]
     *
     * 如果对应字段不存在，则返回空列表。
     *
     * @param value 原始标识符字符串
     * @return 标识符列表
     */
    private static List<String> parseIdentifiers(String value) {

        if (value == null || value.isEmpty()) {
            return Collections.emptyList();
        }

        return Arrays.asList(value.split("\\.", -1));
    }
}
