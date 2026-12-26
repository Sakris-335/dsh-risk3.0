package com.risk.dshr.semver.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * 版本约束。
 *
 * 一个 VersionConstraint 表示一个或多个 VersionRange 的并集。
 *
 * 例如：
 *
 * >=1.0.0 <2.0.0 || >=3.0.0 <4.0.0
 *
 * 可以表示为：
 *
 * VersionConstraint(
 *     [1.0.0, 2.0.0),
 *     [3.0.0, 4.0.0)
 * )
 *
 * 核心语义：
 *
 * 1. ranges 中的多个区间之间是 OR 关系。
 * 2. 两个 VersionConstraint 求交集时，执行区间两两求交。
 * 3. 空 ranges 表示没有任何版本可满足，即空约束。
 * 4. 包含一个无界区间表示不限制版本。
 *
 * 本类不负责解析原始约束字符串。
 * 原始字符串解析由后续 ConstraintParser 负责。
 */
public final class VersionConstraint {

    /**
     * 析取约束中的区间集合。
     *
     * 多个区间之间为 OR 关系。
     *
     * 使用不可变列表，避免外部修改约束内容。
     */
    private final List<VersionRange> ranges;

    /**
     * 构造版本约束。
     *
     * @param ranges 析取区间集合
     * @throws NullPointerException ranges 或其中的区间为 null
     */
    public VersionConstraint(List<VersionRange> ranges) {

        Objects.requireNonNull(ranges, "区间列表不能为 null");

        List<VersionRange> copiedRanges = new ArrayList<>();

        for (VersionRange range : ranges) {
            copiedRanges.add(
                    Objects.requireNonNull(
                            range,
                            "版本区间不能为 null"
                    )
            );
        }

        this.ranges = Collections.unmodifiableList(copiedRanges);
    }

    /**
     * 创建无约束对象。
     *
     * 表示所有有效版本都允许。
     *
     * 数学含义：
     * (-INF, +INF)
     */
    public static VersionConstraint any() {

        return new VersionConstraint(
                List.of(VersionRange.unbounded())
        );
    }

    /**
     * 创建空约束。
     *
     * 表示没有任何版本允许。
     *
     * 数学含义：
     * ∅
     */
    public static VersionConstraint none() {

        return new VersionConstraint(
                Collections.emptyList()
        );
    }

    /**
     * 创建精确版本约束。
     *
     * 例如：
     * 1.2.3
     *
     * 表示只允许 1.2.3。
     *
     * @param version 精确版本
     */
    public static VersionConstraint exact(
            SemanticVersion version) {

        return new VersionConstraint(
                List.of(VersionRange.exact(version))
        );
    }

    /**
     * 根据多个区间创建析取约束。
     *
     * 例如：
     *
     * of(rangeA, rangeB)
     *
     * 表示：
     * rangeA OR rangeB
     *
     * @param ranges 一个或多个区间
     */
    public static VersionConstraint of(
            VersionRange... ranges) {

        Objects.requireNonNull(ranges, "区间数组不能为 null");

        return new VersionConstraint(
                Arrays.asList(ranges)
        );
    }

    /**
     * 判断是否允许指定版本。
     *
     * 多个区间之间是 OR 关系。
     *
     * 只要至少一个区间包含该版本，
     * 整个 VersionConstraint 就允许该版本。
     *
     * @param version 待检查版本
     * @return 是否允许
     */
    public boolean contains(SemanticVersion version) {

        Objects.requireNonNull(version, "待检查版本不能为 null");

        for (VersionRange range : ranges) {

            if (range.contains(version)) {
                return true;
            }
        }

        return false;
    }

    /**
     * 判断当前约束是否为空。
     *
     * @return 是否不包含任何区间
     */
    public boolean isEmpty() {
        return ranges.isEmpty();
    }

    /**
     * 判断当前约束是否为无约束。
     *
     * 当前实现中：
     *
     * 只有一个无界区间才视为无约束。
     *
     * @return 是否允许所有有效版本
     */
    public boolean isAny() {

        if (ranges.size() != 1) {
            return false;
        }

        VersionRange range = ranges.get(0);

        return range.getLowerBound() == null
                && range.getUpperBound() == null;
    }

    /**
     * 判断两个约束是否存在交集。
     *
     * 两个约束分别包含多个 OR 分支。
     *
     * 只要任意一对区间存在交集，
     * 两个约束就存在交集。
     *
     * @param other 另一个约束
     * @return 是否存在交集
     */
    public boolean intersects(VersionConstraint other) {

        return !intersection(other).isEmpty();
    }

    /**
     * 计算两个约束的交集。
     *
     * 数学关系：
     *
     * (A1 OR A2) AND (B1 OR B2)
     *
     * =
     *
     * (A1 AND B1)
     * OR (A1 AND B2)
     * OR (A2 AND B1)
     * OR (A2 AND B2)
     *
     * 实现方式：
     *
     * 1. 遍历当前约束的所有区间。
     * 2. 遍历另一个约束的所有区间。
     * 3. 计算每一对区间的交集。
     * 4. 保留所有非空交集。
     *
     * 注意：
     * 本方法不会合并重叠区间，也不会去除重复区间。
     *
     * @param other 另一个版本约束
     * @return 两个约束的交集
     */
    public VersionConstraint intersection(
            VersionConstraint other) {

        Objects.requireNonNull(other, "待计算约束不能为 null");

        // 任意一方为空，交集必然为空。
        if (this.isEmpty() || other.isEmpty()) {
            return VersionConstraint.none();
        }

        List<VersionRange> result = new ArrayList<>();

        // 两组 OR 分支进行两两求交。
        for (VersionRange first : this.ranges) {

            for (VersionRange second : other.ranges) {

                first.intersection(second)
                        .ifPresent(result::add);
            }
        }

        return new VersionConstraint(result);
    }

    /**
     * 计算多个约束的交集。
     *
     * 例如：
     *
     * intersection(A, B, C)
     *
     * 等价于：
     *
     * A AND B AND C
     *
     * 采用逐个交集的方式计算。
     *
     * @param constraints 多个约束
     * @return 最终交集
     */
    public static VersionConstraint intersection(
            List<VersionConstraint> constraints) {

        Objects.requireNonNull(
                constraints,
                "约束列表不能为 null"
        );

        // 空约束列表的交集定义为无约束。
        // 即没有任何限制条件时，所有版本均允许。
        VersionConstraint result = VersionConstraint.any();

        for (VersionConstraint constraint : constraints) {

            Objects.requireNonNull(
                    constraint,
                    "约束列表中不能包含 null"
            );

            result = result.intersection(constraint);

            // 已经为空时，无须继续计算。
            if (result.isEmpty()) {
                break;
            }
        }

        return result;
    }

    /**
     * 获取内部区间集合。
     *
     * 返回不可修改的列表。
     *
     * @return 区间列表
     */
    public List<VersionRange> getRanges() {
        return ranges;
    }

    /**
     * 获取析取分支数量。
     *
     * @return 区间数量
     */
    public int getBranchCount() {
        return ranges.size();
    }

    /**
     * 转换为字符串。
     *
     * 多个区间使用 || 连接。
     */
    @Override
    public String toString() {

        if (ranges.isEmpty()) {
            return "EMPTY";
        }

        return String.join(
                " || ",
                ranges.stream()
                        .map(VersionRange::toString)
                        .toList()
        );
    }

    /**
     * 判断约束对象是否相等。
     *
     * 当前按照区间列表的顺序和内容比较。
     *
     * 例如：
     * [A, B] 与 [B, A] 当前视为不同对象。
     *
     * 这不代表两者的数学集合不同，
     * 只是当前没有实现区间规范化。
     */
    @Override
    public boolean equals(Object object) {

        if (this == object) {
            return true;
        }

        if (!(object instanceof VersionConstraint that)) {
            return false;
        }

        return ranges.equals(that.ranges);
    }

    /**
     * 计算对象哈希值。
     */
    @Override
    public int hashCode() {
        return Objects.hash(ranges);
    }
}
