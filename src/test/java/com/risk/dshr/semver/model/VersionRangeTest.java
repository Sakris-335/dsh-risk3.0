package com.risk.dshr.semver.model;

import com.risk.dshr.semver.parser.VersionParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * VersionRange 单元测试。
 *
 * 测试范围：
 * 1. 区间基本构造。
 * 2. 版本是否属于区间。
 * 3. 开区间和闭区间。
 * 4. 无界区间。
 * 5. 精确版本区间。
 * 6. 两个区间的交集。
 * 7. 空交集判断。
 * 8. 非法区间校验。
 */
@DisplayName("版本区间 VersionRange 单元测试")
class VersionRangeTest {

    /**
     * 测试辅助方法：解析版本。
     */
    private SemanticVersion version(String value) {
        return VersionParser.parse(value);
    }

    /**
     * 测试基本区间包含关系。
     */
    @Test
    @DisplayName("基本闭区间包含关系")
    void testBasicClosedRangeContains() {

        VersionRange range = new VersionRange(
                version("1.0.0"),
                true,
                version("3.0.0"),
                true
        );

        assertTrue(range.contains(version("1.0.0")));
        assertTrue(range.contains(version("2.0.0")));
        assertTrue(range.contains(version("3.0.0")));

        assertFalse(range.contains(version("0.9.9")));
        assertFalse(range.contains(version("3.0.1")));
    }

    /**
     * 测试开区间和闭区间的边界。
     */
    @Test
    @DisplayName("开区间和闭区间边界判断")
    void testOpenAndClosedBoundaries() {

        VersionRange range = new VersionRange(
                version("1.0.0"),
                true,
                version("2.0.0"),
                false
        );

        assertTrue(range.contains(version("1.0.0")));
        assertTrue(range.contains(version("1.5.0")));

        assertFalse(range.contains(version("2.0.0")));
        assertFalse(range.contains(version("0.9.9")));
    }

    /**
     * 测试无界区间。
     */
    @Test
    @DisplayName("无界区间包含任意有效版本")
    void testUnboundedRange() {

        VersionRange range = VersionRange.unbounded();

        assertTrue(range.contains(version("0.0.0")));
        assertTrue(range.contains(version("1.2.3")));
        assertTrue(range.contains(version("999.0.0")));

        assertNull(range.getLowerBound());
        assertNull(range.getUpperBound());
    }

    /**
     * 测试精确版本区间。
     */
    @Test
    @DisplayName("精确版本区间")
    void testExactRange() {

        VersionRange range =
                VersionRange.exact(version("1.2.3"));

        assertTrue(range.contains(version("1.2.3")));

        assertFalse(range.contains(version("1.2.2")));
        assertFalse(range.contains(version("1.2.4")));

        assertTrue(range.isIncludeLower());
        assertTrue(range.isIncludeUpper());
    }

    /**
     * 测试快捷工厂方法。
     */
    @Test
    @DisplayName("快捷区间工厂方法")
    void testRangeFactoryMethods() {

        SemanticVersion base = version("1.2.3");

        VersionRange atLeast =
                VersionRange.atLeast(base);

        VersionRange greaterThan =
                VersionRange.greaterThan(base);

        VersionRange atMost =
                VersionRange.atMost(base);

        VersionRange lessThan =
                VersionRange.lessThan(base);

        assertTrue(atLeast.contains(version("1.2.3")));
        assertTrue(atLeast.contains(version("2.0.0")));

        assertFalse(greaterThan.contains(version("1.2.3")));
        assertTrue(greaterThan.contains(version("1.2.4")));

        assertTrue(atMost.contains(version("1.2.3")));
        assertTrue(atMost.contains(version("1.0.0")));

        assertFalse(lessThan.contains(version("1.2.3")));
        assertTrue(lessThan.contains(version("1.2.2")));
    }

    /**
     * 测试两个区间存在交集。
     */
    @Test
    @DisplayName("两个重叠区间的交集")
    void testOverlappingIntersection() {

        VersionRange first = new VersionRange(
                version("1.0.0"),
                true,
                version("3.0.0"),
                false
        );

        VersionRange second = new VersionRange(
                version("2.0.0"),
                true,
                version("4.0.0"),
                false
        );

        Optional<VersionRange> result =
                first.intersection(second);

        assertTrue(result.isPresent());

        VersionRange intersection = result.orElseThrow();

        assertEquals(
                "[2.0.0, 3.0.0)",
                intersection.toString()
        );

        assertTrue(intersection.contains(version("2.0.0")));
        assertTrue(intersection.contains(version("2.5.0")));

        assertFalse(intersection.contains(version("3.0.0")));
    }

    /**
     * 测试两个区间完全不相交。
     */
    @Test
    @DisplayName("两个不相交区间")
    void testDisjointIntersection() {

        VersionRange first = new VersionRange(
                version("1.0.0"),
                true,
                version("2.0.0"),
                false
        );

        VersionRange second = new VersionRange(
                version("2.0.0"),
                true,
                version("3.0.0"),
                false
        );

        assertFalse(first.intersects(second));

        assertTrue(first.intersection(second).isEmpty());
    }

    /**
     * 测试两个区间在同一边界相接，且双方均包含该版本。
     *
     * [1.0.0, 2.0.0]
     * [2.0.0, 3.0.0]
     *
     * 交集为精确版本 [2.0.0, 2.0.0]。
     */
    @Test
    @DisplayName("相接区间双方包含边界时存在交集")
    void testTouchingRangesBothInclusive() {

        VersionRange first = new VersionRange(
                version("1.0.0"),
                true,
                version("2.0.0"),
                true
        );

        VersionRange second = new VersionRange(
                version("2.0.0"),
                true,
                version("3.0.0"),
                true
        );

        Optional<VersionRange> result =
                first.intersection(second);

        assertTrue(result.isPresent());

        VersionRange intersection = result.orElseThrow();

        assertEquals(
                "[2.0.0, 2.0.0]",
                intersection.toString()
        );

        assertTrue(intersection.contains(version("2.0.0")));
    }

    /**
     * 测试相接区间至少一端不包含边界时没有交集。
     */
    @Test
    @DisplayName("相接区间至少一端排除边界时没有交集")
    void testTouchingRangesWithExclusiveBoundary() {

        VersionRange first = new VersionRange(
                version("1.0.0"),
                true,
                version("2.0.0"),
                false
        );

        VersionRange second = new VersionRange(
                version("2.0.0"),
                true,
                version("3.0.0"),
                true
        );

        assertFalse(first.intersects(second));

        assertTrue(first.intersection(second).isEmpty());
    }

    /**
     * 测试相同下界时的包含关系。
     */
    @Test
    @DisplayName("相同下界取更严格的包含条件")
    void testSameLowerBound() {

        VersionRange first = new VersionRange(
                version("1.0.0"),
                true,
                version("3.0.0"),
                true
        );

        VersionRange second = new VersionRange(
                version("1.0.0"),
                false,
                version("4.0.0"),
                true
        );

        VersionRange intersection =
                first.intersection(second).orElseThrow();

        assertEquals(
                "(1.0.0, 3.0.0]",
                intersection.toString()
        );

        assertFalse(intersection.contains(version("1.0.0")));
        assertTrue(intersection.contains(version("1.0.1")));
    }

    /**
     * 测试一个区间完全包含另一个区间。
     */
    @Test
    @DisplayName("嵌套区间求交集")
    void testNestedIntersection() {

        VersionRange outer = new VersionRange(
                version("1.0.0"),
                true,
                version("5.0.0"),
                true
        );

        VersionRange inner = new VersionRange(
                version("2.0.0"),
                true,
                version("3.0.0"),
                false
        );

        VersionRange intersection =
                outer.intersection(inner).orElseThrow();

        assertEquals(
                "[2.0.0, 3.0.0)",
                intersection.toString()
        );
    }

    /**
     * 测试无界区间与有界区间的交集。
     */
    @Test
    @DisplayName("无界区间与有界区间求交集")
    void testUnboundedIntersection() {

        VersionRange unbounded =
                VersionRange.unbounded();

        VersionRange bounded = new VersionRange(
                version("1.0.0"),
                true,
                version("2.0.0"),
                false
        );

        VersionRange intersection =
                unbounded.intersection(bounded).orElseThrow();

        assertEquals(
                bounded.toString(),
                intersection.toString()
        );
    }

    /**
     * 测试两个无界区间。
     */
    @Test
    @DisplayName("两个无界区间的交集仍为无界区间")
    void testTwoUnboundedRanges() {

        VersionRange first =
                VersionRange.unbounded();

        VersionRange second =
                VersionRange.unbounded();

        VersionRange intersection =
                first.intersection(second).orElseThrow();

        assertEquals(
                "(-INF, +INF)",
                intersection.toString()
        );
    }

    /**
     * 测试 null 版本。
     */
    @Test
    @DisplayName("contains 不允许传入 null")
    void testContainsNull() {

        VersionRange range =
                VersionRange.unbounded();

        assertThrows(
                NullPointerException.class,
                () -> range.contains(null)
        );
    }

    /**
     * 测试 null 区间。
     */
    @Test
    @DisplayName("intersection 不允许传入 null")
    void testIntersectionNull() {

        VersionRange range =
                VersionRange.unbounded();

        assertThrows(
                NullPointerException.class,
                () -> range.intersection(null)
        );
    }

    /**
     * 测试下界大于上界。
     */
    @Test
    @DisplayName("下界大于上界应构造失败")
    void testLowerBoundGreaterThanUpperBound() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new VersionRange(
                        version("3.0.0"),
                        true,
                        version("2.0.0"),
                        true
                )
        );
    }

    /**
     * 测试相同上下界但存在排除端点。
     */
    @Test
    @DisplayName("相同上下界但不同时包含应构造失败")
    void testEmptyRangeWithSameBounds() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new VersionRange(
                        version("2.0.0"),
                        true,
                        version("2.0.0"),
                        false
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> new VersionRange(
                        version("2.0.0"),
                        false,
                        version("2.0.0"),
                        false
                )
        );
    }

    /**
     * 测试无界端点不能设置为包含。
     */
    @Test
    @DisplayName("无界端点不能设置包含标记")
    void testUnboundedEndpointFlags() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new VersionRange(
                        null,
                        true,
                        version("2.0.0"),
                        true
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> new VersionRange(
                        version("1.0.0"),
                        true,
                        null,
                        true
                )
        );
    }

    /**
     * 测试预发布版本按照 SemanticVersion 的优先级判断。
     */
    @Test
    @DisplayName("区间能够正确判断预发布版本")
    void testPrereleaseVersionInRange() {

        VersionRange range = new VersionRange(
                version("1.0.0-alpha"),
                true,
                version("1.0.0"),
                false
        );

        assertTrue(
                range.contains(version("1.0.0-alpha.1"))
        );

        assertFalse(
                range.contains(version("1.0.0"))
        );
    }

    /**
     * 测试构建元数据不同但版本优先级相同的边界。
     */
    @Test
    @DisplayName("构建元数据不影响区间边界比较")
    void testBuildMetadataBoundaryComparison() {

        VersionRange range = new VersionRange(
                version("1.0.0+build.1"),
                true,
                version("2.0.0"),
                false
        );

        assertTrue(
                range.contains(version("1.0.0+build.2"))
        );
    }
}
