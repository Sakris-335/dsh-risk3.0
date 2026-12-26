package com.risk.dshr.semver.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * 语义化版本对象。
 *
 * 遵循 Semantic Versioning 2.0.0 规范。
 *
 * 版本格式：
 * MAJOR.MINOR.PATCH[-PRERELEASE][+BUILD]
 *
 * 示例：
 * 1.2.3
 * 1.2.3-alpha.1
 * 1.2.3+build.123
 * 1.2.3-alpha.1+build.123
 *
 * 注意：
 * 1. 主版本、次版本、修订版本必须为非负整数。
 * 2. 预发布标识符参与版本优先级比较。
 * 3. 构建元数据不参与版本优先级比较。
 */
public final class SemanticVersion
        implements Comparable<SemanticVersion> {

    /**
     * 主版本号。
     */
    private final int major;

    /**
     * 次版本号。
     */
    private final int minor;

    /**
     * 修订版本号。
     */
    private final int patch;

    /**
     * 预发布标识符。
     *
     * 例如：
     * alpha
     * alpha.1
     * beta.2
     *
     * 正式版本为空集合。
     */
    private final List<String> prereleaseIdentifiers;

    /**
     * 构建元数据标识符。
     *
     * 例如：
     * build.123
     *
     * 构建元数据不影响版本优先级。
     */
    private final List<String> buildMetadataIdentifiers;

    /**
     * 创建一个正式版本。
     *
     * 示例：
     * new SemanticVersion(1, 2, 3)
     */
    public SemanticVersion(int major, int minor, int patch) {
        this(major, minor, patch,
                Collections.emptyList(),
                Collections.emptyList());
    }

    /**
     * 创建一个完整的语义化版本。
     *
     * @param major 主版本号
     * @param minor 次版本号
     * @param patch 修订版本号
     * @param prereleaseIdentifiers 预发布标识符
     * @param buildMetadataIdentifiers 构建元数据标识符
     */
    public SemanticVersion(
            int major,
            int minor,
            int patch,
            List<String> prereleaseIdentifiers,
            List<String> buildMetadataIdentifiers) {

        if (major < 0 || minor < 0 || patch < 0) {
            throw new IllegalArgumentException(
                    "版本号的 major、minor、patch 不能为负数");
        }

        this.major = major;
        this.minor = minor;
        this.patch = patch;

        this.prereleaseIdentifiers =
                validateIdentifiers(
                        prereleaseIdentifiers,
                        true,
                        "预发布标识符");

        this.buildMetadataIdentifiers =
                validateIdentifiers(
                        buildMetadataIdentifiers,
                        false,
                        "构建元数据标识符");
    }

    /**
     * 校验并复制标识符列表。
     *
     * @param identifiers 原始标识符
     * @param checkNumericLeadingZero 是否检查数字标识符前导零
     * @param fieldName 字段名称
     * @return 不可修改的标识符列表
     */
    private static List<String> validateIdentifiers(
            List<String> identifiers,
            boolean checkNumericLeadingZero,
            String fieldName) {

        if (identifiers == null) {
            throw new IllegalArgumentException(
                    fieldName + "不能为 null");
        }

        List<String> result = new ArrayList<>();

        for (String identifier : identifiers) {

            if (identifier == null || identifier.isEmpty()) {
                throw new IllegalArgumentException(
                        fieldName + "不能包含空标识符");
            }

            // SemVer 标识符只允许 ASCII 字母、数字和连字符。
            if (!identifier.matches("[0-9A-Za-z-]+")) {
                throw new IllegalArgumentException(
                        fieldName + "包含非法字符：" + identifier);
            }

            // 预发布版本中的纯数字标识符不能有前导零。
            if (checkNumericLeadingZero
                    && isNumeric(identifier)
                    && identifier.length() > 1
                    && identifier.startsWith("0")) {

                throw new IllegalArgumentException(
                        "预发布数字标识符不能包含前导零："
                                + identifier);
            }

            result.add(identifier);
        }

        return Collections.unmodifiableList(result);
    }

    /**
     * 判断字符串是否全部由数字组成。
     */
    private static boolean isNumeric(String value) {

        if (value == null || value.isEmpty()) {
            return false;
        }

        for (int i = 0; i < value.length(); i++) {
            if (value.charAt(i) < '0'
                    || value.charAt(i) > '9') {
                return false;
            }
        }

        return true;
    }

    /**
     * 比较两个语义化版本的优先级。
     *
     * 比较规则：
     *
     * 1. 依次比较 major、minor、patch。
     * 2. 正式版本的优先级高于相同版本号的预发布版本。
     * 3. 预发布标识符按照 SemVer 规则逐项比较。
     * 4. 构建元数据不参与比较。
     *
     * @param other 另一个版本
     * @return 负数：当前版本较低
     *         0：优先级相同
     *         正数：当前版本较高
     */
    @Override
    public int compareTo(SemanticVersion other) {

        Objects.requireNonNull(other, "比较版本不能为 null");

        // 第一步：比较主版本号。
        int result = Integer.compare(this.major, other.major);

        if (result != 0) {
            return result;
        }

        // 第二步：比较次版本号。
        result = Integer.compare(this.minor, other.minor);

        if (result != 0) {
            return result;
        }

        // 第三步：比较修订版本号。
        result = Integer.compare(this.patch, other.patch);

        if (result != 0) {
            return result;
        }

        // 第四步：正式版本高于预发布版本。
        boolean thisIsRelease =
                this.prereleaseIdentifiers.isEmpty();

        boolean otherIsRelease =
                other.prereleaseIdentifiers.isEmpty();

        if (thisIsRelease && otherIsRelease) {
            return 0;
        }

        if (thisIsRelease) {
            return 1;
        }

        if (otherIsRelease) {
            return -1;
        }

        // 第五步：比较预发布标识符。
        return comparePrerelease(
                this.prereleaseIdentifiers,
                other.prereleaseIdentifiers);
    }

    /**
     * 比较两个预发布标识符列表。
     *
     * SemVer 规则：
     *
     * 1. 数字标识符按照数值大小比较。
     * 2. 非数字标识符按照 ASCII 字典顺序比较。
     * 3. 数字标识符优先级低于非数字标识符。
     * 4. 如果前面的标识符完全相同，
     *    标识符数量较多的一方优先级更高。
     *
     * @param first 第一个标识符列表
     * @param second 第二个标识符列表
     * @return 比较结果
     */
    private static int comparePrerelease(
            List<String> first,
            List<String> second) {

        int commonLength = Math.min(
                first.size(),
                second.size());

        for (int i = 0; i < commonLength; i++) {

            String a = first.get(i);
            String b = second.get(i);

            boolean aNumeric = isNumeric(a);
            boolean bNumeric = isNumeric(b);

            int result;

            if (aNumeric && bNumeric) {

                // 避免使用 long 解析超长数字标识符。
                result = compareNumericStrings(a, b);

            } else if (aNumeric) {

                // 数字标识符低于非数字标识符。
                result = -1;

            } else if (bNumeric) {

                result = 1;

            } else {

                // 非数字标识符按照 ASCII 顺序比较。
                result = a.compareTo(b);
            }

            if (result != 0) {
                return result;
            }
        }

        // 前面的标识符完全相同，数量多的一方优先级更高。
        return Integer.compare(first.size(), second.size());
    }

    /**
     * 比较两个非负数字字符串。
     *
     * 不将字符串转换为整数，避免超长数字溢出。
     */
    private static int compareNumericStrings(
            String first,
            String second) {

        if (first.length() != second.length()) {
            return Integer.compare(
                    first.length(),
                    second.length());
        }

        return first.compareTo(second);
    }

    /**
     * 获取主版本号。
     */
    public int getMajor() {
        return major;
    }

    /**
     * 获取次版本号。
     */
    public int getMinor() {
        return minor;
    }

    /**
     * 获取修订版本号。
     */
    public int getPatch() {
        return patch;
    }

    /**
     * 获取预发布标识符。
     */
    public List<String> getPrereleaseIdentifiers() {
        return prereleaseIdentifiers;
    }

    /**
     * 获取构建元数据标识符。
     */
    public List<String> getBuildMetadataIdentifiers() {
        return buildMetadataIdentifiers;
    }

    /**
     * 判断是否为正式版本。
     */
    public boolean isRelease() {
        return prereleaseIdentifiers.isEmpty();
    }

    /**
     * 转换为标准 SemVer 字符串。
     */
    @Override
    public String toString() {

        StringBuilder builder = new StringBuilder();

        builder.append(major)
                .append(".")
                .append(minor)
                .append(".")
                .append(patch);

        if (!prereleaseIdentifiers.isEmpty()) {
            builder.append("-")
                    .append(String.join(
                            ".",
                            prereleaseIdentifiers));
        }

        if (!buildMetadataIdentifiers.isEmpty()) {
            builder.append("+")
                    .append(String.join(
                            ".",
                            buildMetadataIdentifiers));
        }

        return builder.toString();
    }

    /**
     * 判断两个版本对象是否结构相同。
     *
     * 注意：这里包含构建元数据。
     * 因此两个版本可能 compareTo() == 0，
     * 但 equals() == false。
     */
    @Override
    public boolean equals(Object object) {

        if (this == object) {
            return true;
        }

        if (!(object instanceof SemanticVersion that)) {
            return false;
        }

        return major == that.major
                && minor == that.minor
                && patch == that.patch
                && prereleaseIdentifiers.equals(
                        that.prereleaseIdentifiers)
                && buildMetadataIdentifiers.equals(
                        that.buildMetadataIdentifiers);
    }

    /**
     * 生成对象哈希值。
     */
    @Override
    public int hashCode() {

        return Objects.hash(
                major,
                minor,
                patch,
                prereleaseIdentifiers,
                buildMetadataIdentifiers);
    }
}
