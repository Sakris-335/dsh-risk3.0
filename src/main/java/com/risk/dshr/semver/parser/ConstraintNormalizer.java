package com.risk.dshr.semver.parser;

import com.risk.dshr.semver.model.SemanticVersion;
import com.risk.dshr.semver.model.VersionConstraint;
import com.risk.dshr.semver.model.VersionRange;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * 版本约束规范化器。
 *
 * 主要负责：
 * 1. 删除重复区间；
 * 2. 按下界升序排列区间；
 * 3. 合并重叠区间；
 * 4. 合并端点相接且至少有一侧包含公共端点的区间；
 * 5. 保留存在真实间隙的区间。
 *
 * 规范化只改变区间集合的表示形式，不改变原约束的语义。
 */
public final class ConstraintNormalizer {

    private ConstraintNormalizer() {
        // Utility class
    }

    /**
     * 对版本约束进行规范化。
     *
     * @param constraint 待规范化的版本约束
     * @return 规范化后的版本约束
     */
    public static VersionConstraint normalize(VersionConstraint constraint) {
        Objects.requireNonNull(constraint, "constraint must not be null");

        if (constraint.isEmpty()) {
            return VersionConstraint.none();
        }

        if (constraint.isAny()) {
            return VersionConstraint.any();
        }

        List<VersionRange> ranges = new ArrayList<>(constraint.getRanges());

        if (ranges.isEmpty()) {
            return VersionConstraint.none();
        }

        // 按下界升序排列；无下界区间排在最前面。
        ranges.sort(LOWER_BOUND_COMPARATOR);

        List<VersionRange> normalizedRanges = new ArrayList<>();

        VersionRange current = ranges.get(0);

        for (int i = 1; i < ranges.size(); i++) {
            VersionRange next = ranges.get(i);

            if (canMerge(current, next)) {
                current = merge(current, next);
            } else {
                normalizedRanges.add(current);
                current = next;
            }
        }

        normalizedRanges.add(current);

        // 单个无界区间等价于任意版本约束。
        if (normalizedRanges.size() == 1
                && isUnbounded(normalizedRanges.get(0))) {
            return VersionConstraint.any();
        }

        return new VersionConstraint(normalizedRanges);
    }

    /**
     * 区间下界排序规则：
     * 1. 无下界优先；
     * 2. 下界版本较小的优先；
     * 3. 下界相同时，包含下界的区间优先。
     */
    private static final Comparator<VersionRange> LOWER_BOUND_COMPARATOR =
            (left, right) -> {
                SemanticVersion leftLower = left.getLowerBound();
                SemanticVersion rightLower = right.getLowerBound();

                if (leftLower == null && rightLower == null) {
                    return compareLowerInclusiveness(left, right);
                }

                if (leftLower == null) {
                    return -1;
                }

                if (rightLower == null) {
                    return 1;
                }

                int result = leftLower.compareTo(rightLower);

                if (result != 0) {
                    return result;
                }

                return compareLowerInclusiveness(left, right);
            };

    private static int compareLowerInclusiveness(
            VersionRange left,
            VersionRange right) {

        if (left.isIncludeLower() == right.isIncludeLower()) {
            return 0;
        }

        return left.isIncludeLower() ? -1 : 1;
    }

    /**
     * 判断两个已经按下界排序的区间是否可以合并。
     */
    private static boolean canMerge(
            VersionRange current,
            VersionRange next) {

        SemanticVersion currentUpper = current.getUpperBound();
        SemanticVersion nextLower = next.getLowerBound();

        // 当前区间没有上界，后续区间必然被其覆盖。
        if (currentUpper == null) {
            return true;
        }

        // 下一个区间没有下界，与当前区间必然重叠。
        if (nextLower == null) {
            return true;
        }

        int comparison = currentUpper.compareTo(nextLower);

        // 两区间存在重叠。
        if (comparison > 0) {
            return true;
        }

        // 两区间端点相接。
        if (comparison == 0) {
            // 至少一个区间包含公共端点，才能连续合并。
            return current.isIncludeUpper() || next.isIncludeLower();
        }

        // 当前区间上界小于下一个区间下界，存在真实间隙。
        return false;
    }

    /**
     * 合并两个可合并区间。
     *
     * 前提：两个区间已经按下界排序，并且可以合并。
     */
    private static VersionRange merge(
            VersionRange current,
            VersionRange next) {

        SemanticVersion lower = current.getLowerBound();
        boolean includeLower = current.isIncludeLower();

        SemanticVersion currentUpper = current.getUpperBound();
        SemanticVersion nextUpper = next.getUpperBound();

        SemanticVersion upper;
        boolean includeUpper;

        // 任一上界无界，合并后的上界仍然无界。
        if (currentUpper == null || nextUpper == null) {
            upper = null;
            includeUpper = false;
        } else {
            int comparison = currentUpper.compareTo(nextUpper);

            if (comparison > 0) {
                upper = currentUpper;
                includeUpper = current.isIncludeUpper();
            } else if (comparison < 0) {
                upper = nextUpper;
                includeUpper = next.isIncludeUpper();
            } else {
                // 上界版本相同，只要一侧包含该端点，合并结果就包含它。
                upper = currentUpper;
                includeUpper =
                        current.isIncludeUpper() || next.isIncludeUpper();
            }
        }

        return new VersionRange(
                lower,
                includeLower,
                upper,
                includeUpper
        );
    }

    private static boolean isUnbounded(VersionRange range) {
        return range.getLowerBound() == null
                && range.getUpperBound() == null;
    }
}
