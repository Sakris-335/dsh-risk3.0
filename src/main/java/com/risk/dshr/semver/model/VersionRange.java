package com.risk.dshr.semver.model;

import java.util.Objects;
import java.util.Optional;

/**
 * 语义化版本区间。
 *
 * 用于表示一个连续的版本范围。
 *
 * 示例：
 *
 * [1.0.0, 2.0.0)
 * 表示大于等于 1.0.0 且小于 2.0.0。
 *
 * (1.0.0, 2.0.0]
 * 表示大于 1.0.0 且小于等于 2.0.0。
 *
 * [1.0.0, +INF)
 * 表示大于等于 1.0.0。
 *
 * (-INF, 2.0.0)
 * 表示小于 2.0.0。
 *
 * null 下界表示负无穷。
 * null 上界表示正无穷。
 *
 * 本类只负责单个连续区间的运算。
 * 多分支 OR 约束由 VersionConstraint 负责。
 */
public final class VersionRange {

    /**
     * 下界版本。
     *
     * null 表示没有下界。
     */
    private final SemanticVersion lowerBound;

    /**
     * 是否包含下界。
     */
    private final boolean includeLower;

    /**
     * 上界版本。
     *
     * null 表示没有上界。
     */
    private final SemanticVersion upperBound;

    /**
     * 是否包含上界。
     */
    private final boolean includeUpper;

    /**
     * 构造版本区间。
     *
     * @param lowerBound 下界，null 表示负无穷
     * @param includeLower 是否包含下界
     * @param upperBound 上界，null 表示正无穷
     * @param includeUpper 是否包含上界
     */
    public VersionRange(
            SemanticVersion lowerBound,
            boolean includeLower,
            SemanticVersion upperBound,
            boolean includeUpper) {

        // 无界端点不具有包含或排除的意义。
        if (lowerBound == null && includeLower) {
            throw new IllegalArgumentException(
                    "无下界区间不能设置 includeLower=true");
        }

        if (upperBound == null && includeUpper) {
            throw new IllegalArgumentException(
                    "无上界区间不能设置 includeUpper=true");
        }

        // 验证上下界顺序。
        if (lowerBound != null && upperBound != null) {

            int comparison = lowerBound.compareTo(upperBound);

            if (comparison > 0) {
                throw new IllegalArgumentException(
                        "区间下界不能大于上界");
            }

            // 上下界相同，只有两端都包含时才不是空区间。
            if (comparison == 0
                    && !(includeLower && includeUpper)) {

                throw new IllegalArgumentException(
                        "上下界相同且至少一端不包含，区间为空");
            }
        }

        this.lowerBound = lowerBound;
        this.includeLower = includeLower;
        this.upperBound = upperBound;
        this.includeUpper = includeUpper;
    }

    /**
     * 创建无界区间。
     *
     * 表示所有版本均可满足。
     */
    public static VersionRange unbounded() {

        return new VersionRange(
                null,
                false,
                null,
                false
        );
    }

    /**
     * 创建精确版本区间。
     *
     * 例如：
     * [1.2.3, 1.2.3]
     *
     * 只允许指定版本。
     */
    public static VersionRange exact(
            SemanticVersion version) {

        Objects.requireNonNull(version, "精确版本不能为 null");

        return new VersionRange(
                version,
                true,
                version,
                true
        );
    }

    /**
     * 创建大于等于指定版本的区间。
     *
     * @param version 最低版本
     */
    public static VersionRange atLeast(
            SemanticVersion version) {

        Objects.requireNonNull(version, "下界版本不能为 null");

        return new VersionRange(
                version,
                true,
                null,
                false
        );
    }

    /**
     * 创建大于指定版本的区间。
     *
     * @param version 下界版本
     */
    public static VersionRange greaterThan(
            SemanticVersion version) {

        Objects.requireNonNull(version, "下界版本不能为 null");

        return new VersionRange(
                version,
                false,
                null,
                false
        );
    }

    /**
     * 创建小于等于指定版本的区间。
     *
     * @param version 上界版本
     */
    public static VersionRange atMost(
            SemanticVersion version) {

        Objects.requireNonNull(version, "上界版本不能为 null");

        return new VersionRange(
                null,
                false,
                version,
                true
        );
    }

    /**
     * 创建小于指定版本的区间。
     *
     * @param version 上界版本
     */
    public static VersionRange lessThan(
            SemanticVersion version) {

        Objects.requireNonNull(version, "上界版本不能为 null");

        return new VersionRange(
                null,
                false,
                version,
                false
        );
    }

    /**
     * 判断指定版本是否属于当前区间。
     *
     * @param version 待判断版本
     * @return 是否属于区间
     */
    public boolean contains(SemanticVersion version) {

        Objects.requireNonNull(version, "待判断版本不能为 null");

        // 检查下界。
        if (lowerBound != null) {

            int comparison = version.compareTo(lowerBound);

            if (comparison < 0) {
                return false;
            }

            if (comparison == 0 && !includeLower) {
                return false;
            }
        }

        // 检查上界。
        if (upperBound != null) {

            int comparison = version.compareTo(upperBound);

            if (comparison > 0) {
                return false;
            }

            if (comparison == 0 && !includeUpper) {
                return false;
            }
        }

        return true;
    }

    /**
     * 判断当前区间是否与另一个区间存在交集。
     *
     * @param other 另一个区间
     * @return 是否存在交集
     */
    public boolean intersects(VersionRange other) {

        return intersection(other).isPresent();
    }

    /**
     * 计算两个区间的交集。
     *
     * 交集不存在时返回 Optional.empty()。
     *
     * 交集存在时返回新的 VersionRange。
     *
     * 例如：
     *
     * [1.0.0, 3.0.0)
     * 与
     * [2.0.0, 4.0.0)
     *
     * 交集为：
     *
     * [2.0.0, 3.0.0)
     *
     * @param other 另一个区间
     * @return 交集区间；没有交集时为空
     */
    public Optional<VersionRange> intersection(
            VersionRange other) {

        Objects.requireNonNull(other, "待计算区间不能为 null");

        // 第一步：确定交集下界。
        SemanticVersion newLowerBound;
        boolean newIncludeLower;

        if (this.lowerBound == null) {

            newLowerBound = other.lowerBound;
            newIncludeLower = other.includeLower;

        } else if (other.lowerBound == null) {

            newLowerBound = this.lowerBound;
            newIncludeLower = this.includeLower;

        } else {

            int comparison = this.lowerBound.compareTo(
                    other.lowerBound);

            if (comparison > 0) {

                newLowerBound = this.lowerBound;
                newIncludeLower = this.includeLower;

            } else if (comparison < 0) {

                newLowerBound = other.lowerBound;
                newIncludeLower = other.includeLower;

            } else {

                // 下界相同，只有双方都包含时才包含。
                newLowerBound = this.lowerBound;
                newIncludeLower =
                        this.includeLower && other.includeLower;
            }
        }

        // 第二步：确定交集上界。
        SemanticVersion newUpperBound;
        boolean newIncludeUpper;

        if (this.upperBound == null) {

            newUpperBound = other.upperBound;
            newIncludeUpper = other.includeUpper;

        } else if (other.upperBound == null) {

            newUpperBound = this.upperBound;
            newIncludeUpper = this.includeUpper;

        } else {

            int comparison = this.upperBound.compareTo(
                    other.upperBound);

            if (comparison < 0) {

                newUpperBound = this.upperBound;
                newIncludeUpper = this.includeUpper;

            } else if (comparison > 0) {

                newUpperBound = other.upperBound;
                newIncludeUpper = other.includeUpper;

            } else {

                // 上界相同，只有双方都包含时才包含。
                newUpperBound = this.upperBound;
                newIncludeUpper =
                        this.includeUpper && other.includeUpper;
            }
        }

        // 第三步：检查交集是否为空。
        if (newLowerBound != null && newUpperBound != null) {

            int comparison = newLowerBound.compareTo(newUpperBound);

            // 下界大于上界，交集为空。
            if (comparison > 0) {
                return Optional.empty();
            }

            // 上下界相同，但至少一端不包含。
            if (comparison == 0
                    && !(newIncludeLower && newIncludeUpper)) {

                return Optional.empty();
            }
        }

        // 第四步：构造交集。
        return Optional.of(
                new VersionRange(
                        newLowerBound,
                        newIncludeLower,
                        newUpperBound,
                        newIncludeUpper
                )
        );
    }

    /**
     * 获取下界。
     */
    public SemanticVersion getLowerBound() {
        return lowerBound;
    }

    /**
     * 判断是否包含下界。
     */
    public boolean isIncludeLower() {
        return includeLower;
    }

    /**
     * 获取上界。
     */
    public SemanticVersion getUpperBound() {
        return upperBound;
    }

    /**
     * 判断是否包含上界。
     */
    public boolean isIncludeUpper() {
        return includeUpper;
    }

    /**
     * 转换为便于查看的区间字符串。
     *
     * 示例：
     * [1.0.0, 2.0.0)
     * [1.0.0, +INF)
     * (-INF, 2.0.0]
     */
    @Override
    public String toString() {

        String left = includeLower ? "[" : "(";
        String right = includeUpper ? "]" : ")";

        String lower = lowerBound == null
                ? "-INF"
                : lowerBound.toString();

        String upper = upperBound == null
                ? "+INF"
                : upperBound.toString();

        return left + lower + ", " + upper + right;
    }
}
