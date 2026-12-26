package com.risk.dshr.semver.model;

import com.risk.dshr.semver.parser.VersionParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * VersionConstraint 单元测试。
 *
 * 测试范围：
 * 1. 无约束和空约束。
 * 2. 精确版本约束。
 * 3. 单区间约束。
 * 4. 多区间 OR 约束。
 * 5. 约束包含关系。
 * 6. 两个约束的交集。
 * 7. 多个约束的交集。
 * 8. 空交集判断。
 * 9. 参数校验。
 * 10. 集合不可修改。
 */
@DisplayName("版本约束 VersionConstraint 单元测试")
class VersionConstraintTest {

    /**
     * 测试辅助方法：解析版本。
     */
    private SemanticVersion version(String value) {
        return VersionParser.parse(value);
    }

    /**
     * 测试无约束对象。
     */
    @Test
    @DisplayName("无约束对象允许所有版本")
    void testAnyConstraint() {

        VersionConstraint constraint =
                VersionConstraint.any();

        assertTrue(constraint.isAny());
        assertFalse(constraint.isEmpty());

        assertTrue(constraint.contains(version("0.0.0")));
        assertTrue(constraint.contains(version("1.2.3")));
        assertTrue(constraint.contains(version("999.0.0")));
    }

    /**
     * 测试空约束对象。
     */
    @Test
    @DisplayName("空约束不允许任何版本")
    void testNoneConstraint() {

        VersionConstraint constraint =
                VersionConstraint.none();

        assertTrue(constraint.isEmpty());
        assertFalse(constraint.isAny());

        assertFalse(constraint.contains(version("1.0.0")));
        assertFalse(constraint.contains(version("2.0.0")));

        assertEquals(0, constraint.getBranchCount());
    }

    /**
     * 测试精确版本约束。
     */
    @Test
    @DisplayName("精确版本约束")
    void testExactConstraint() {

        VersionConstraint constraint =
                VersionConstraint.exact(version("1.2.3"));

        assertTrue(constraint.contains(version("1.2.3")));

        assertFalse(constraint.contains(version("1.2.2")));
        assertFalse(constraint.contains(version("1.2.4")));

        assertEquals(1, constraint.getBranchCount());
    }

    /**
     * 测试单区间约束。
     */
    @Test
    @DisplayName("单区间约束")
    void testSingleRangeConstraint() {

        VersionConstraint constraint =
                VersionConstraint.of(
                        new VersionRange(
                                version("1.0.0"),
                                true,
                                version("2.0.0"),
                                false
                        )
                );

        assertTrue(constraint.contains(version("1.0.0")));
        assertTrue(constraint.contains(version("1.5.0")));

        assertFalse(constraint.contains(version("2.0.0")));
        assertFalse(constraint.contains(version("0.9.9")));
    }

    /**
     * 测试多个区间组成 OR 约束。
     */
    @Test
    @DisplayName("多个区间组成 OR 约束")
    void testOrConstraint() {

        VersionConstraint constraint =
                VersionConstraint.of(
                        new VersionRange(
                                version("1.0.0"),
                                true,
                                version("2.0.0"),
                                false
                        ),
                        new VersionRange(
                                version("3.0.0"),
                                true,
                                version("4.0.0"),
                                false
                        )
                );

        assertEquals(2, constraint.getBranchCount());

        assertTrue(constraint.contains(version("1.5.0")));
        assertTrue(constraint.contains(version("3.5.0")));

        assertFalse(constraint.contains(version("2.5.0")));
        assertFalse(constraint.contains(version("4.0.0")));
    }

    /**
     * 测试 OR 约束中的所有分支都不匹配。
     */
    @Test
    @DisplayName("OR 约束所有分支均不匹配")
    void testOrConstraintNoBranchMatches() {

        VersionConstraint constraint =
                VersionConstraint.of(
                        VersionRange.exact(version("1.0.0")),
                        VersionRange.exact(version("3.0.0"))
                );

        assertFalse(constraint.contains(version("2.0.0")));
    }

    /**
     * 测试 OR 约束的字符串表示。
     */
    @Test
    @DisplayName("OR 约束字符串表示")
    void testToString() {

        VersionConstraint constraint =
                VersionConstraint.of(
                        new VersionRange(
                                version("1.0.0"),
                                true,
                                version("2.0.0"),
                                false
                        ),
                        new VersionRange(
                                version("3.0.0"),
                                true,
                                version("4.0.0"),
                                false
                        )
                );

        assertEquals(
                "[1.0.0, 2.0.0) || [3.0.0, 4.0.0)",
                constraint.toString()
        );
    }

    /**
     * 测试两个有交集的单区间约束。
     */
    @Test
    @DisplayName("两个单区间约束求交集")
    void testSingleRangeIntersection() {

        VersionConstraint first =
                VersionConstraint.of(
                        new VersionRange(
                                version("1.0.0"),
                                true,
                                version("3.0.0"),
                                false
                        )
                );

        VersionConstraint second =
                VersionConstraint.of(
                        new VersionRange(
                                version("2.0.0"),
                                true,
                                version("4.0.0"),
                                false
                        )
                );

        VersionConstraint result =
                first.intersection(second);

        assertFalse(result.isEmpty());

        assertEquals(
                "[2.0.0, 3.0.0)",
                result.toString()
        );

        assertTrue(result.contains(version("2.5.0")));
        assertFalse(result.contains(version("3.0.0")));
    }

    /**
     * 测试两个完全不相交的约束。
     */
    @Test
    @DisplayName("两个约束没有交集")
    void testNoIntersection() {

        VersionConstraint first =
                VersionConstraint.of(
                        new VersionRange(
                                version("1.0.0"),
                                true,
                                version("2.0.0"),
                                false
                        )
                );

        VersionConstraint second =
                VersionConstraint.of(
                        new VersionRange(
                                version("2.0.0"),
                                true,
                                version("3.0.0"),
                                false
                        )
                );

        VersionConstraint result =
                first.intersection(second);

        assertTrue(result.isEmpty());
        assertFalse(first.intersects(second));
    }

    /**
     * 测试 OR 约束与单区间约束求交集。
     */
    @Test
    @DisplayName("OR 约束与单区间约束求交集")
    void testOrAndSingleIntersection() {

        VersionConstraint first =
                VersionConstraint.of(
                        new VersionRange(
                                version("1.0.0"),
                                true,
                                version("2.0.0"),
                                false
                        ),
                        new VersionRange(
                                version("3.0.0"),
                                true,
                                version("5.0.0"),
                                false
                        )
                );

        VersionConstraint second =
                VersionConstraint.of(
                        new VersionRange(
                                version("1.5.0"),
                                true,
                                version("4.0.0"),
                                false
                        )
                );

        VersionConstraint result =
                first.intersection(second);

        assertEquals(2, result.getBranchCount());

        assertTrue(result.contains(version("1.8.0")));
        assertTrue(result.contains(version("3.5.0")));

        assertFalse(result.contains(version("1.2.0")));
        assertFalse(result.contains(version("4.5.0")));
    }

    /**
     * 测试两个 OR 约束进行两两交集。
     */
    @Test
    @DisplayName("两个 OR 约束进行区间两两求交")
    void testOrAndOrIntersection() {

        VersionConstraint first =
                VersionConstraint.of(
                        new VersionRange(
                                version("1.0.0"),
                                true,
                                version("3.0.0"),
                                false
                        ),
                        new VersionRange(
                                version("5.0.0"),
                                true,
                                version("7.0.0"),
                                false
                        )
                );

        VersionConstraint second =
                VersionConstraint.of(
                        new VersionRange(
                                version("2.0.0"),
                                true,
                                version("4.0.0"),
                                false
                        ),
                        new VersionRange(
                                version("6.0.0"),
                                true,
                                version("8.0.0"),
                                false
                        )
                );

        VersionConstraint result =
                first.intersection(second);

        assertEquals(2, result.getBranchCount());

        assertTrue(result.contains(version("2.5.0")));
        assertTrue(result.contains(version("6.5.0")));

        assertFalse(result.contains(version("1.5.0")));
        assertFalse(result.contains(version("5.5.0")));
        assertFalse(result.contains(version("7.5.0")));
    }

    /**
     * 测试空约束与任意约束求交集。
     */
    @Test
    @DisplayName("空约束与任意约束求交集仍为空")
    void testNoneIntersectionAny() {

        VersionConstraint result =
                VersionConstraint.none()
                        .intersection(VersionConstraint.any());

        assertTrue(result.isEmpty());
    }

    /**
     * 测试任意约束与其他约束求交集。
     */
    @Test
    @DisplayName("任意约束与其他约束求交集不改变结果")
    void testAnyIntersectionOther() {

        VersionConstraint expected =
                VersionConstraint.of(
                        new VersionRange(
                                version("1.0.0"),
                                true,
                                version("2.0.0"),
                                false
                        )
                );

        VersionConstraint result =
                VersionConstraint.any()
                        .intersection(expected);

        assertEquals(expected.toString(), result.toString());
    }

    /**
     * 测试多个约束的交集。
     */
    @Test
    @DisplayName("多个约束连续求交集")
    void testMultipleConstraintIntersection() {

        VersionConstraint first =
                VersionConstraint.of(
                        new VersionRange(
                                version("1.0.0"),
                                true,
                                version("5.0.0"),
                                false
                        )
                );

        VersionConstraint second =
                VersionConstraint.of(
                        new VersionRange(
                                version("2.0.0"),
                                true,
                                version("4.0.0"),
                                false
                        )
                );

        VersionConstraint third =
                VersionConstraint.of(
                        new VersionRange(
                                version("3.0.0"),
                                true,
                                version("6.0.0"),
                                false
                        )
                );

        VersionConstraint result =
                VersionConstraint.intersection(
                        List.of(first, second, third)
                );

        assertEquals(
                "[3.0.0, 4.0.0)",
                result.toString()
        );

        assertTrue(result.contains(version("3.5.0")));
        assertFalse(result.contains(version("2.5.0")));
        assertFalse(result.contains(version("4.0.0")));
    }

    /**
     * 测试空约束列表的交集。
     */
    @Test
    @DisplayName("空约束列表的交集为任意约束")
    void testEmptyConstraintListIntersection() {

        VersionConstraint result =
                VersionConstraint.intersection(List.of());

        assertTrue(result.isAny());
    }

    /**
     * 测试多个约束中出现空约束。
     */
    @Test
    @DisplayName("多个约束中出现空约束时结果为空")
    void testMultipleConstraintsContainingNone() {

        VersionConstraint result =
                VersionConstraint.intersection(
                        List.of(
                                VersionConstraint.any(),
                                VersionConstraint.none(),
                                VersionConstraint.any()
                        )
                );

        assertTrue(result.isEmpty());
    }

    /**
     * 测试约束的参数不可为 null。
     */
    @Test
    @DisplayName("构造约束时不能传入 null 列表")
    void testNullRangeList() {

        assertThrows(
                NullPointerException.class,
                () -> new VersionConstraint(null)
        );
    }

    /**
     * 测试约束内部不能包含 null 区间。
     */
    @Test
    @DisplayName("构造约束时不能包含 null 区间")
    void testNullRangeElement() {

        assertThrows(
                NullPointerException.class,
                () -> new VersionConstraint(
                        java.util.Arrays.asList(
                                VersionRange.unbounded(),
                                null
                        )
                )
        );
    }

    /**
     * 测试约束区间列表不可修改。
     */
    @Test
    @DisplayName("约束区间列表不可被外部修改")
    void testRangesImmutable() {

        VersionConstraint constraint =
                VersionConstraint.of(
                        VersionRange.unbounded()
                );

        assertThrows(
                UnsupportedOperationException.class,
                () -> constraint.getRanges()
                        .add(VersionRange.unbounded())
        );
    }

    /**
     * 测试 OR 分支的顺序会影响当前对象相等性。
     */
    @Test
    @DisplayName("不同顺序的 OR 分支当前视为不同对象")
    void testEqualityUsesBranchOrder() {

        VersionRange first =
                VersionRange.exact(version("1.0.0"));

        VersionRange second =
                VersionRange.exact(version("2.0.0"));

        VersionConstraint constraintA =
                VersionConstraint.of(first, second);

        VersionConstraint constraintB =
                VersionConstraint.of(second, first);

        assertNotEquals(constraintA, constraintB);

        // 但两者在数学意义上允许的版本集合相同。
        assertTrue(
                constraintA.contains(version("1.0.0"))
        );

        assertTrue(
                constraintB.contains(version("1.0.0"))
        );

        assertTrue(
                constraintA.contains(version("2.0.0"))
        );

        assertTrue(
                constraintB.contains(version("2.0.0"))
        );
    }

    /**
     * 测试约束之间的交集具有交换性。
     */
    @Test
    @DisplayName("约束交集满足交换性")
    void testIntersectionCommutativity() {

        VersionConstraint first =
                VersionConstraint.of(
                        new VersionRange(
                                version("1.0.0"),
                                true,
                                version("3.0.0"),
                                false
                        )
                );

        VersionConstraint second =
                VersionConstraint.of(
                        new VersionRange(
                                version("2.0.0"),
                                true,
                                version("4.0.0"),
                                false
                        )
                );

        VersionConstraint resultA =
                first.intersection(second);

        VersionConstraint resultB =
                second.intersection(first);

        assertEquals(
                resultA.toString(),
                resultB.toString()
        );
    }

    /**
     * 测试构建元数据不影响约束判断。
     */
    @Test
    @DisplayName("构建元数据不影响约束包含判断")
    void testBuildMetadataInConstraint() {

        VersionConstraint constraint =
                VersionConstraint.exact(
                        version("1.2.3+build.1")
                );

        assertTrue(
                constraint.contains(
                        version("1.2.3+build.2")
                )
        );
    }
}
