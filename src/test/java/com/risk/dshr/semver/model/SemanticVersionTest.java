package com.risk.dshr.semver.model;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SemanticVersion 单元测试。
 *
 * 测试范围：
 * 1. 主版本、次版本、修订版本比较。
 * 2. 预发布版本比较。
 * 3. 构建元数据比较。
 * 4. 版本对象相等性。
 * 5. 非法参数校验。
 * 6. 标识符列表不可修改。
 */
@DisplayName("语义化版本 SemanticVersion 单元测试")
class SemanticVersionTest {

    /**
     * 测试主版本号比较。
     */
    @Test
    @DisplayName("主版本号比较")
    void testMajorVersionComparison() {

        SemanticVersion v1 =
                new SemanticVersion(1, 0, 0);

        SemanticVersion v2 =
                new SemanticVersion(2, 0, 0);

        assertTrue(v1.compareTo(v2) < 0);

        assertTrue(v2.compareTo(v1) > 0);
    }

    /**
     * 测试次版本号比较。
     */
    @Test
    @DisplayName("次版本号比较")
    void testMinorVersionComparison() {

        SemanticVersion v1 =
                new SemanticVersion(1, 2, 0);

        SemanticVersion v2 =
                new SemanticVersion(1, 3, 0);

        assertTrue(v1.compareTo(v2) < 0);

        assertTrue(v2.compareTo(v1) > 0);
    }

    /**
     * 测试修订版本号比较。
     */
    @Test
    @DisplayName("修订版本号比较")
    void testPatchVersionComparison() {

        SemanticVersion v1 =
                new SemanticVersion(1, 2, 3);

        SemanticVersion v2 =
                new SemanticVersion(1, 2, 4);

        assertTrue(v1.compareTo(v2) < 0);

        assertTrue(v2.compareTo(v1) > 0);
    }

    /**
     * 测试版本号数值比较。
     *
     * 避免错误地使用字符串比较版本号。
     *
     * 例如：
     * 1.10.0 应当大于 1.2.0。
     */
    @Test
    @DisplayName("版本号应按照数值比较")
    void testNumericVersionComparison() {

        SemanticVersion v1 =
                new SemanticVersion(1, 10, 0);

        SemanticVersion v2 =
                new SemanticVersion(1, 2, 0);

        assertTrue(v1.compareTo(v2) > 0);
    }

    /**
     * 测试正式版本高于预发布版本。
     */
    @Test
    @DisplayName("正式版本优先级高于预发布版本")
    void testReleaseHigherThanPrerelease() {

        SemanticVersion release =
                new SemanticVersion(1, 0, 0);

        SemanticVersion prerelease =
                new SemanticVersion(
                        1,
                        0,
                        0,
                        List.of("alpha"),
                        List.of()
                );

        assertTrue(release.compareTo(prerelease) > 0);

        assertTrue(prerelease.compareTo(release) < 0);
    }

    /**
     * 测试预发布版本标识符比较。
     */
    @Test
    @DisplayName("预发布版本标识符比较")
    void testPrereleaseComparison() {

        SemanticVersion alpha =
                new SemanticVersion(
                        1, 0, 0,
                        List.of("alpha"),
                        List.of()
                );

        SemanticVersion beta =
                new SemanticVersion(
                        1, 0, 0,
                        List.of("beta"),
                        List.of()
                );

        SemanticVersion rc =
                new SemanticVersion(
                        1, 0, 0,
                        List.of("rc", "1"),
                        List.of()
                );

        assertTrue(alpha.compareTo(beta) < 0);

        assertTrue(beta.compareTo(rc) < 0);
    }

    /**
     * 测试预发布版本中的数字标识符比较。
     *
     * alpha.10 应当大于 alpha.2。
     */
    @Test
    @DisplayName("预发布数字标识符应按照数值比较")
    void testNumericPrereleaseComparison() {

        SemanticVersion alpha2 =
                new SemanticVersion(
                        1, 0, 0,
                        List.of("alpha", "2"),
                        List.of()
                );

        SemanticVersion alpha10 =
                new SemanticVersion(
                        1, 0, 0,
                        List.of("alpha", "10"),
                        List.of()
                );

        assertTrue(alpha10.compareTo(alpha2) > 0);
    }

    /**
     * 测试预发布标识符数量不同的情况。
     *
     * alpha < alpha.1
     */
    @Test
    @DisplayName("预发布标识符数量比较")
    void testPrereleaseIdentifierLengthComparison() {

        SemanticVersion alpha =
                new SemanticVersion(
                        1, 0, 0,
                        List.of("alpha"),
                        List.of()
                );

        SemanticVersion alpha1 =
                new SemanticVersion(
                        1, 0, 0,
                        List.of("alpha", "1"),
                        List.of()
                );

        assertTrue(alpha.compareTo(alpha1) < 0);
    }

    /**
     * 测试超长数字标识符。
     *
     * 不应该因为数字超过 long 的范围而发生溢出。
     */
    @Test
    @DisplayName("超长预发布数字标识符比较")
    void testLargeNumericPrereleaseComparison() {

        SemanticVersion v1 =
                new SemanticVersion(
                        1, 0, 0,
                        List.of("999999999999999999999999"),
                        List.of()
                );

        SemanticVersion v2 =
                new SemanticVersion(
                        1, 0, 0,
                        List.of("1000000000000000000000000"),
                        List.of()
                );

        assertTrue(v2.compareTo(v1) > 0);
    }

    /**
     * 测试构建元数据不影响版本优先级。
     */
    @Test
    @DisplayName("构建元数据不影响版本优先级")
    void testBuildMetadataDoesNotAffectComparison() {

        SemanticVersion v1 =
                new SemanticVersion(
                        1, 0, 0,
                        List.of(),
                        List.of("build", "1")
                );

        SemanticVersion v2 =
                new SemanticVersion(
                        1, 0, 0,
                        List.of(),
                        List.of("build", "2")
                );

        assertEquals(0, v1.compareTo(v2));

        // equals 包含构建元数据，因此两个对象不相等。
        assertNotEquals(v1, v2);
    }

    /**
     * 测试版本对象的字符串转换。
     */
    @Test
    @DisplayName("版本对象字符串转换")
    void testToString() {

        SemanticVersion version =
                new SemanticVersion(
                        1,
                        2,
                        3,
                        List.of("alpha", "1"),
                        List.of("build", "123")
                );

        assertEquals(
                "1.2.3-alpha.1+build.123",
                version.toString()
        );
    }

    /**
     * 测试负数版本号。
     */
    @Test
    @DisplayName("负数版本号应抛出异常")
    void testNegativeVersionNumber() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new SemanticVersion(-1, 0, 0)
        );
    }

    /**
     * 测试预发布数字标识符不能包含前导零。
     */
    @Test
    @DisplayName("预发布数字标识符不能有前导零")
    void testPrereleaseNumericLeadingZero() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new SemanticVersion(
                        1,
                        0,
                        0,
                        List.of("01"),
                        List.of()
                )
        );
    }

    /**
     * 测试构建元数据允许数字标识符前导零。
     */
    @Test
    @DisplayName("构建元数据允许数字标识符前导零")
    void testBuildMetadataAllowsLeadingZero() {

        assertDoesNotThrow(
                () -> new SemanticVersion(
                        1,
                        0,
                        0,
                        List.of(),
                        List.of("001")
                )
        );
    }

    /**
     * 测试预发布标识符非法字符。
     */
    @Test
    @DisplayName("非法预发布标识符应抛出异常")
    void testInvalidPrereleaseIdentifier() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new SemanticVersion(
                        1,
                        0,
                        0,
                        List.of("alpha_1"),
                        List.of()
                )
        );
    }

    /**
     * 测试标识符列表不可修改。
     */
    @Test
    @DisplayName("标识符列表不可被外部修改")
    void testIdentifierListIsImmutable() {

        SemanticVersion version =
                new SemanticVersion(
                        1,
                        0,
                        0,
                        List.of("alpha"),
                        List.of("build")
                );

        assertThrows(
                UnsupportedOperationException.class,
                () -> version.getPrereleaseIdentifiers()
                        .add("beta")
        );

        assertThrows(
                UnsupportedOperationException.class,
                () -> version.getBuildMetadataIdentifiers()
                        .add("123")
        );
    }
}
