package com.risk.dshr.semver.parser;

import com.risk.dshr.semver.model.SemanticVersion;
import com.risk.dshr.semver.model.VersionConstraint;
import com.risk.dshr.semver.model.VersionRange;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 插件依赖版本约束解析器。
 *
 * 支持：
 *
 * 1. 精确版本：1.2.3
 * 2. 任意版本：*
 * 3. 通配符：1.x、1.2.x、1.*
 * 4. 比较器：>、>=、<、<=、=
 * 5. Caret：^1.2.3
 * 6. Tilde：~1.2.3
 * 7. AND：空格或逗号
 * 8. OR：||
 *
 * 逻辑结构：
 *
 * OR 分支之间是并集。
 * 同一个 OR 分支内的条件之间是交集。
 *
 * 例如：
 *
 * >=1.0.0 <2.0.0 || >=3.0.0 <4.0.0
 *
 * 表示：
 *
 * ([1.0.0, 2.0.0) OR [3.0.0, 4.0.0))
 *
 * 注意：
 * 本类不负责检查插件元数据是否完整，
 * 也不负责宿主版本兼容性判断。
 */
public final class ConstraintParser {

    private ConstraintParser() {
    }

    /**
     * 匹配主版本号、次版本号和通配符。
     */
    private static final Pattern WILDCARD_PATTERN =
            Pattern.compile(
                    "^(\\d+|[xX*])(?:\\.(\\d+|[xX*]))?(?:\\.(\\d+|[xX*]))?$"
            );

    /**
     * 解析完整版本约束表达式。
     *
     * @param expression 原始约束表达式
     * @return 解析后的版本约束
     */
    public static VersionConstraint parse(String expression) {

        if (expression == null || expression.isBlank()) {
            throw new IllegalArgumentException(
                    "版本约束表达式不能为空"
            );
        }

        String normalized = expression.trim();

        // 按 OR 分支切分。
        String[] orBranches = normalized.split("\\|\\|", -1);

        List<VersionRange> resultRanges = new ArrayList<>();

        for (String branch : orBranches) {

            if (branch.isBlank()) {
                throw new IllegalArgumentException(
                        "OR 运算符两侧不能存在空分支：" + expression
                );
            }

            VersionConstraint branchConstraint =
                    parseAndBranch(branch.trim());

            // 某个 AND 分支本身为空，不影响其他 OR 分支。
            resultRanges.addAll(branchConstraint.getRanges());
        }

        if (resultRanges.isEmpty()) {
            return VersionConstraint.none();
        }

        return VersionConstraint.of(
                resultRanges.toArray(new VersionRange[0])
        );
    }

    /**
     * 解析一个 AND 分支。
     *
     * 例如：
     *
     * >=1.0.0 <2.0.0
     *
     * 需要将多个条件依次求交集。
     */
    private static VersionConstraint parseAndBranch(String branch) {

        String[] tokens = branch.split("[\\s,]+");

        VersionConstraint result = VersionConstraint.any();

        for (String token : tokens) {

            if (token.isBlank()) {
                continue;
            }

            VersionConstraint current = parseToken(token);

            result = result.intersection(current);

            if (result.isEmpty()) {
                break;
            }
        }

        return result;
    }

    /**
     * 解析单个约束条件。
     */
    private static VersionConstraint parseToken(String token) {

        Objects.requireNonNull(token, "约束条件不能为 null");

        if (token.isBlank()) {
            throw new IllegalArgumentException(
                    "约束条件不能为空"
            );
        }

        // 任意版本。
        if (token.equals("*")
                || token.equalsIgnoreCase("x")) {
            return VersionConstraint.any();
        }

        // Caret 兼容版本。
        if (token.startsWith("^")) {
            return parseCaret(token.substring(1));
        }

        // Tilde 兼容版本。
        if (token.startsWith("~")) {
            return parseTilde(token.substring(1));
        }

        // 比较器。
        if (token.startsWith(">=")) {
            return VersionConstraint.of(
                    VersionRange.atLeast(
                            parseVersion(token.substring(2))
                    )
            );
        }

        if (token.startsWith("<=")) {
            return VersionConstraint.of(
                    VersionRange.atMost(
                            parseVersion(token.substring(2))
                    )
            );
        }

        if (token.startsWith(">")) {
            return VersionConstraint.of(
                    VersionRange.greaterThan(
                            parseVersion(token.substring(1))
                    )
            );
        }

        if (token.startsWith("<")) {
            return VersionConstraint.of(
                    VersionRange.lessThan(
                            parseVersion(token.substring(1))
                    )
            );
        }

        if (token.startsWith("=")) {
            return VersionConstraint.exact(
                    parseVersion(token.substring(1))
            );
        }

        // 通配符版本。
        if (containsWildcard(token)) {
            return parseWildcard(token);
        }

        // 默认按照精确版本处理。
        return VersionConstraint.exact(
                parseVersion(token)
        );
    }

    /**
     * 解析 Caret 兼容版本。
     *
     * ^1.2.3 -> >=1.2.3 <2.0.0
     * ^0.2.3 -> >=0.2.3 <0.3.0
     * ^0.0.3 -> >=0.0.3 <0.0.4
     */
    private static VersionConstraint parseCaret(String value) {

        SemanticVersion base = parseVersion(value);

        SemanticVersion upper;

        if (base.getMajor() > 0) {

            upper = new SemanticVersion(
                    base.getMajor() + 1,
                    0,
                    0,
                    List.of(),
                    List.of()
            );

        } else if (base.getMinor() > 0) {

            upper = new SemanticVersion(
                    0,
                    base.getMinor() + 1,
                    0,
                    List.of(),
                    List.of()
            );

        } else {

            upper = new SemanticVersion(
                    0,
                    0,
                    base.getPatch() + 1,
                    List.of(),
                    List.of()
            );
        }

        return VersionConstraint.of(
                new VersionRange(
                        base,
                        true,
                        upper,
                        false
                )
        );
    }

    /**
     * 解析 Tilde 兼容版本。
     *
     * ~1.2.3 -> >=1.2.3 <1.3.0
     */
    private static VersionConstraint parseTilde(String value) {

        SemanticVersion base = parseVersion(value);

        SemanticVersion upper = new SemanticVersion(
                base.getMajor(),
                base.getMinor() + 1,
                0,
                List.of(),
                List.of()
        );

        return VersionConstraint.of(
                new VersionRange(
                        base,
                        true,
                        upper,
                        false
                )
        );
    }

    /**
     * 判断表达式是否包含通配符。
     */
    private static boolean containsWildcard(String value) {

        return value.contains("*")
                || value.contains("x")
                || value.contains("X");
    }

    /**
     * 解析通配符版本。
     *
     * 支持：
     *
     * *
     * 1.x
     * 1.*
     * 1.2.x
     * 1.2.*
     *
     * 不允许通配符后再出现具体数字。
     */
    private static VersionConstraint parseWildcard(String value) {

        Matcher matcher = WILDCARD_PATTERN.matcher(value);

        if (!matcher.matches()) {
            throw new IllegalArgumentException(
                    "非法通配符版本表达式：" + value
            );
        }

        String majorPart = matcher.group(1);
        String minorPart = matcher.group(2);
        String patchPart = matcher.group(3);

        if (isWildcard(majorPart)) {

            if (minorPart != null || patchPart != null) {
                throw new IllegalArgumentException(
                        "主版本为通配符时，不能继续指定次版本或补丁版本：" + value
                );
            }

            return VersionConstraint.any();
        }

        int major = parseNumber(majorPart);

        if (minorPart == null || isWildcard(minorPart)) {

            if (patchPart != null) {
                throw new IllegalArgumentException(
                        "次版本为通配符时不能继续指定补丁版本：" + value
                );
            }

            SemanticVersion lower = new SemanticVersion(
                    major,
                    0,
                    0,
                    List.of(),
                    List.of()
            );

            SemanticVersion upper = new SemanticVersion(
                    major + 1,
                    0,
                    0,
                    List.of(),
                    List.of()
            );

            return VersionConstraint.of(
                    new VersionRange(
                            lower,
                            true,
                            upper,
                            false
                    )
            );
        }

        int minor = parseNumber(minorPart);

        if (patchPart == null || isWildcard(patchPart)) {

            SemanticVersion lower = new SemanticVersion(
                    major,
                    minor,
                    0,
                    List.of(),
                    List.of()
            );

            SemanticVersion upper = new SemanticVersion(
                    major,
                    minor + 1,
                    0,
                    List.of(),
                    List.of()
            );

            return VersionConstraint.of(
                    new VersionRange(
                            lower,
                            true,
                            upper,
                            false
                    )
            );
        }

        throw new IllegalArgumentException(
                "通配符表达式不合法：" + value
        );
    }

    /**
     * 判断是否为通配符标识。
     */
    private static boolean isWildcard(String value) {

        return value != null
                && (value.equals("*")
                || value.equalsIgnoreCase("x"));
    }

    /**
     * 解析非负整数。
     */
    private static int parseNumber(String value) {

        try {

            if (value.length() > 1 && value.startsWith("0")) {
                throw new IllegalArgumentException(
                        "版本数字不能包含前导零：" + value
                );
            }

            return Integer.parseInt(value);

        } catch (NumberFormatException exception) {

            throw new IllegalArgumentException(
                    "非法版本数字：" + value,
                    exception
            );
        }
    }

    /**
     * 解析完整 SemVer 版本。
     */
    private static SemanticVersion parseVersion(String value) {

        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                    "版本号不能为空"
            );
        }

        return VersionParser.parse(value);
    }
}
